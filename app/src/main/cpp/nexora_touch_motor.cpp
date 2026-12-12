#include <jni.h>
#include <android/log.h>

#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <linux/input.h>
#include <linux/uinput.h>
#include <poll.h>
#include <pthread.h>
#include <signal.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/time.h>
#include <unistd.h>

#include <algorithm>
#include <atomic>
#include <cmath>
#include <mutex>
#include <string>
#include <vector>

#define LOG_TAG "NexoraTouchMotor"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

constexpr int kMaxSlots = 16;
constexpr int kMaxPacketEvents = 128;
constexpr size_t kBitsPerLong = sizeof(unsigned long) * 8;
constexpr const char* kVirtualDeviceName = "Nexora Virtual Touchscreen";

// Layout compatível com EVIOCGMTSLOTS(code, values[])
struct MtSlotsRequest {
    uint32_t code;
    int32_t values[kMaxSlots];
};

inline bool test_bit(const unsigned long* arr, int bit) {
    if (bit < 0) return false;
    return (arr[bit / kBitsPerLong] >> (bit % kBitsPerLong)) & 1UL;
}

inline float clampf_val(float v, float lo, float hi) {
    if (!std::isfinite(v)) return lo;
    return (v < lo) ? lo : (v > hi ? hi : v);
}

inline int32_t clamp_i32(int32_t v, int32_t lo, int32_t hi) {
    return (v < lo) ? lo : (v > hi ? hi : v);
}

struct MotorConfig {
    int screenW = 1080;
    int screenH = 2400;
    int rotation = 0; // 0..3

    bool sensiEnabled = true;
    float sensiX = 1.25f;
    float sensiY = 1.45f;
};

struct SlotState {
    bool active = false;
    bool justStarted = false;
    bool hasSentOut = false;
    bool touchedInPacket = false;

    int32_t trackingId = -1;
    int32_t rawX = 0;
    int32_t rawY = 0;
    int32_t outRawX = 0;
    int32_t outRawY = 0;

    int32_t prevRawX = 0;
    int32_t prevRawY = 0;
    int screenW = 0;
    int screenH = 0;
    int rotation = 0;
    float outScrX = 0.0f;
    float outScrY = 0.0f;

    void resetAll() {
        active = false;
        justStarted = false;
        hasSentOut = false;
        touchedInPacket = false;
        trackingId = -1;
        // Sincroniza prev/out com raw atual para não gerar delta falso
        prevRawX = rawX;
        prevRawY = rawY;
        outRawX = rawX;
        outRawY = rawY;
        // Não zera outScrX/Y nem screenW/H/rotation: o próximo frame recalcula
    }
};

struct TouchDeviceCaps {
    std::string path;
    std::string name;
    struct input_id id{};
    int slotMin = 0;
    int slotMax = kMaxSlots - 1;
    struct input_absinfo absInfo[ABS_CNT]{};
    bool hasAbs[ABS_CNT]{};
    unsigned long evBits[(EV_CNT + kBitsPerLong - 1) / kBitsPerLong]{};
    unsigned long keyBits[(KEY_CNT + kBitsPerLong - 1) / kBitsPerLong]{};
    unsigned long absBits[(ABS_CNT + kBitsPerLong - 1) / kBitsPerLong]{};
    unsigned long mscBits[(MSC_CNT + kBitsPerLong - 1) / kBitsPerLong]{};
    unsigned long propBits[(INPUT_PROP_CNT + kBitsPerLong - 1) / kBitsPerLong]{};
};

std::mutex g_cfg_mutex;
MotorConfig g_cfg;

std::mutex g_lifecycle_mutex;
std::mutex g_status_mutex;
std::string g_status_str = "PARADO";
std::string g_device_path;
std::string g_device_name;

std::atomic<bool> g_running{false};
std::atomic<bool> g_grabbed{false};
std::atomic<int> g_evdev_fd{-1};
std::atomic<int> g_uinput_fd{-1};
std::atomic<int64_t> g_filtered_packets{0};

pthread_t g_worker_thread{};
bool g_thread_joined = true;

void set_status_str(const std::string& s) {
    std::lock_guard<std::mutex> lock(g_status_mutex);
    g_status_str = s;
}

std::string get_status_str() {
    std::lock_guard<std::mutex> lock(g_status_mutex);
    return g_status_str;
}

void release_descriptors_safe() {
    int efd = g_evdev_fd.exchange(-1, std::memory_order_acq_rel);
    if (efd >= 0) {
        if (g_grabbed.exchange(false, std::memory_order_acq_rel)) {
            ioctl(efd, EVIOCGRAB, 0);
        }
        close(efd);
    }
    int ufd = g_uinput_fd.exchange(-1, std::memory_order_acq_rel);
    if (ufd >= 0) {
        ioctl(ufd, UI_DEV_DESTROY);
        close(ufd);
    }
}

void handle_termination_signal(int sig) {
    g_running.store(false, std::memory_order_release);
    release_descriptors_safe();
    _exit(128 + sig);
}

void install_signal_safeguards() {
    static std::once_flag onceFlag;
    std::call_once(onceFlag, []() {
        struct sigaction sa{};
        sa.sa_handler = handle_termination_signal;
        sigemptyset(&sa.sa_mask);
        sa.sa_flags = 0;
        sigaction(SIGTERM, &sa, nullptr);
        sigaction(SIGINT, &sa, nullptr);
    });
}

bool probe_touchscreen_device(const std::string& path, TouchDeviceCaps& caps, int& bestScore) {
    int fd = open(path.c_str(), O_RDONLY | O_NONBLOCK | O_CLOEXEC);
    if (fd < 0) {
        return false;
    }

    TouchDeviceCaps candidate;
    candidate.path = path;

    char nameBuf[128] = {0};
    if (ioctl(fd, EVIOCGNAME(sizeof(nameBuf) - 1), nameBuf) >= 0) {
        candidate.name = nameBuf;
    } else {
        candidate.name = path;
    }

    if (candidate.name == kVirtualDeviceName) {
        close(fd);
        return false;
    }

    if (ioctl(fd, EVIOCGID, &candidate.id) < 0) {
        memset(&candidate.id, 0, sizeof(candidate.id));
    }

    if (ioctl(fd, EVIOCGBIT(0, sizeof(candidate.evBits)), candidate.evBits) < 0) {
        close(fd);
        return false;
    }
    if (!test_bit(candidate.evBits, EV_ABS)) {
        close(fd);
        return false;
    }

    if (ioctl(fd, EVIOCGBIT(EV_ABS, sizeof(candidate.absBits)), candidate.absBits) < 0) {
        close(fd);
        return false;
    }
    if (!test_bit(candidate.absBits, ABS_MT_POSITION_X) ||
        !test_bit(candidate.absBits, ABS_MT_POSITION_Y)) {
        close(fd);
        return false;
    }

    ioctl(fd, EVIOCGBIT(EV_KEY, sizeof(candidate.keyBits)), candidate.keyBits);
    ioctl(fd, EVIOCGBIT(EV_MSC, sizeof(candidate.mscBits)), candidate.mscBits);
    ioctl(fd, EVIOCGPROP(sizeof(candidate.propBits)), candidate.propBits);

    if (test_bit(candidate.propBits, INPUT_PROP_POINTER) &&
        !test_bit(candidate.propBits, INPUT_PROP_DIRECT)) {
        close(fd);
        return false;
    }

    for (int code = 0; code < ABS_CNT; ++code) {
        if (test_bit(candidate.absBits, code)) {
            if (ioctl(fd, EVIOCGABS(code), &candidate.absInfo[code]) == 0) {
                candidate.hasAbs[code] = true;
            }
        }
    }

    if (!candidate.hasAbs[ABS_MT_POSITION_X] || !candidate.hasAbs[ABS_MT_POSITION_Y]) {
        close(fd);
        return false;
    }

    if (candidate.hasAbs[ABS_MT_SLOT]) {
        candidate.slotMin = std::max(0, candidate.absInfo[ABS_MT_SLOT].minimum);
        candidate.slotMax = std::min(kMaxSlots - 1, candidate.absInfo[ABS_MT_SLOT].maximum);
        if (candidate.slotMax < candidate.slotMin) {
            candidate.slotMin = 0;
            candidate.slotMax = kMaxSlots - 1;
        }
    }

    int score = 10;
    if (test_bit(candidate.propBits, INPUT_PROP_DIRECT)) score += 50;
    if (test_bit(candidate.absBits, ABS_MT_SLOT)) score += 30;
    if (test_bit(candidate.absBits, ABS_MT_TRACKING_ID)) score += 20;
    if (test_bit(candidate.keyBits, BTN_TOUCH)) score += 15;
    if (candidate.name.find("touch") != std::string::npos ||
        candidate.name.find("Touch") != std::string::npos ||
        candidate.name.find("fts") != std::string::npos ||
        candidate.name.find("goodix") != std::string::npos ||
        candidate.name.find("synaptics") != std::string::npos ||
        candidate.name.find("sec_touchscreen") != std::string::npos ||
        candidate.name.find("novatek") != std::string::npos ||
        candidate.name.find("focaltech") != std::string::npos ||
        candidate.name.find("ili") != std::string::npos) {
        score += 10;
    }

    close(fd);
    if (score > bestScore) {
        bestScore = score;
        caps = candidate;
        return true;
    }
    return false;
}

int find_best_touchscreen(TouchDeviceCaps& outCaps, int& outErr) {
    DIR* dir = opendir("/dev/input");
    if (!dir) {
        outErr = errno;
        return -1;
    }

    int bestScore = -1;
    int lastDeniedErr = 0;
    bool foundAnyEventNode = false;
    struct dirent* entry = nullptr;
    while ((entry = readdir(dir)) != nullptr) {
        if (strncmp(entry->d_name, "event", 5) != 0) continue;
        std::string fullPath = std::string("/dev/input/") + entry->d_name;
        foundAnyEventNode = true;

        int testFd = open(fullPath.c_str(), O_RDONLY | O_NONBLOCK | O_CLOEXEC);
        if (testFd < 0) {
            lastDeniedErr = errno;
            continue;
        }
        close(testFd);

        probe_touchscreen_device(fullPath, outCaps, bestScore);
    }
    closedir(dir);

    if (bestScore < 0) {
        outErr = lastDeniedErr != 0 ? lastDeniedErr : (foundAnyEventNode ? ENODEV : ENOENT);
        return -1;
    }

    int fd = open(outCaps.path.c_str(), O_RDONLY | O_NONBLOCK | O_CLOEXEC);
    if (fd < 0) {
        outErr = errno;
        return -1;
    }
    outErr = 0;
    return fd;
}

int create_virtual_uinput(const TouchDeviceCaps& caps, int& outErr) {
    int ufd = open("/dev/uinput", O_WRONLY | O_NONBLOCK | O_CLOEXEC);
    if (ufd < 0) {
        outErr = errno;
        return -1;
    }

    ioctl(ufd, UI_SET_EVBIT, EV_SYN);
    ioctl(ufd, UI_SET_EVBIT, EV_ABS);

    if (test_bit(caps.evBits, EV_KEY)) {
        ioctl(ufd, UI_SET_EVBIT, EV_KEY);
        for (int k = 0; k < KEY_CNT; ++k) {
            if (test_bit(caps.keyBits, k)) {
                ioctl(ufd, UI_SET_KEYBIT, k);
            }
        }
    }
    ioctl(ufd, UI_SET_EVBIT, EV_KEY);
    ioctl(ufd, UI_SET_KEYBIT, BTN_TOUCH);

    if (test_bit(caps.evBits, EV_MSC)) {
        ioctl(ufd, UI_SET_EVBIT, EV_MSC);
        for (int m = 0; m < MSC_CNT; ++m) {
            if (test_bit(caps.mscBits, m)) {
                ioctl(ufd, UI_SET_MSCBIT, m);
            }
        }
    }

    for (int p = 0; p < INPUT_PROP_CNT; ++p) {
        if (test_bit(caps.propBits, p)) {
            ioctl(ufd, UI_SET_PROPBIT, p);
        }
    }
    ioctl(ufd, UI_SET_PROPBIT, INPUT_PROP_DIRECT);

    for (int a = 0; a < ABS_CNT; ++a) {
        if (caps.hasAbs[a]) {
            ioctl(ufd, UI_SET_ABSBIT, a);
        }
    }

    struct uinput_setup usetup{};
    usetup.id.bustype = BUS_VIRTUAL;
    usetup.id.vendor = caps.id.vendor != 0 ? caps.id.vendor : 0x18D1;
    usetup.id.product = static_cast<uint16_t>((caps.id.product != 0 ? caps.id.product : 0x5000) + 1);
    usetup.id.version = caps.id.version != 0 ? caps.id.version : 1;
    snprintf(usetup.name, UINPUT_MAX_NAME_SIZE, "%s", kVirtualDeviceName);

    bool useModernSetup = (ioctl(ufd, UI_DEV_SETUP, &usetup) == 0);
    if (useModernSetup) {
        for (int a = 0; a < ABS_CNT; ++a) {
            if (!caps.hasAbs[a]) continue;
            struct uinput_abs_setup absSetup{};
            absSetup.code = static_cast<uint16_t>(a);
            absSetup.absinfo = caps.absInfo[a];
            if (ioctl(ufd, UI_ABS_SETUP, &absSetup) < 0) {
                LOGW("UI_ABS_SETUP failed for code=%d errno=%d", a, errno);
            }
        }
    } else {
        struct uinput_user_dev udev{};
        snprintf(udev.name, UINPUT_MAX_NAME_SIZE, "%s", kVirtualDeviceName);
        udev.id = usetup.id;
        for (int a = 0; a < ABS_CNT; ++a) {
            if (!caps.hasAbs[a]) continue;
            udev.absmin[a] = caps.absInfo[a].minimum;
            udev.absmax[a] = caps.absInfo[a].maximum;
            udev.absfuzz[a] = caps.absInfo[a].fuzz;
            udev.absflat[a] = caps.absInfo[a].flat;
        }
        if (write(ufd, &udev, sizeof(udev)) != static_cast<ssize_t>(sizeof(udev))) {
            outErr = errno;
            close(ufd);
            return -1;
        }
    }

    if (ioctl(ufd, UI_DEV_CREATE) < 0) {
        outErr = errno;
        close(ufd);
        return -1;
    }

    outErr = 0;
    return ufd;
}

void write_events_reliable(int ufd, const struct input_event* events, size_t count) {
    if (ufd < 0 || count == 0 || !events) return;
    const uint8_t* ptr = reinterpret_cast<const uint8_t*>(events);
    size_t remaining = count * sizeof(struct input_event);
    int retries = 0;
    while (remaining > 0) {
        ssize_t written = write(ufd, ptr, remaining);
        if (written > 0) {
            ptr += written;
            remaining -= static_cast<size_t>(written);
            retries = 0;
        } else if (written < 0 && (errno == EINTR || errno == EAGAIN)) {
            if (++retries > 30) break;
            usleep(200);
        } else {
            break;
        }
    }
}

// Aplica rotação em coordenadas normalizadas [0,1]
static inline void apply_rotation_forward(
    float nx, float ny, int rotation,
    float& outNx, float& outNy
) {
    switch (rotation & 3) {
        case 1:  outNx = ny;         outNy = 1.0f - nx; break;
        case 2:  outNx = 1.0f - nx;  outNy = 1.0f - ny; break;
        case 3:  outNx = 1.0f - ny;  outNy = nx;        break;
        default: outNx = nx;         outNy = ny;        break;
    }
}

// Inverso exato de apply_rotation_forward
static inline void apply_rotation_inverse(
    float sx, float sy, int rotation,
    float& outNx, float& outNy
) {
    switch (rotation & 3) {
        case 1:  outNx = 1.0f - sy;  outNy = sx;        break;
        case 2:  outNx = 1.0f - sx;  outNy = 1.0f - sy; break;
        case 3:  outNx = sy;         outNy = 1.0f - sx; break;
        default: outNx = sx;         outNy = sy;        break;
    }
}

void raw_to_screen(
    int32_t rawX,
    int32_t rawY,
    const TouchDeviceCaps& caps,
    const MotorConfig& cfg,
    float& outScrX,
    float& outScrY
) {
    const int32_t minX = caps.absInfo[ABS_MT_POSITION_X].minimum;
    const int32_t maxX = caps.absInfo[ABS_MT_POSITION_X].maximum;
    const int32_t minY = caps.absInfo[ABS_MT_POSITION_Y].minimum;
    const int32_t maxY = caps.absInfo[ABS_MT_POSITION_Y].maximum;

    const float spanX = static_cast<float>(std::max<int32_t>(1, maxX - minX));
    const float spanY = static_cast<float>(std::max<int32_t>(1, maxY - minY));

    const float nx = clampf_val(static_cast<float>(rawX - minX) / spanX, 0.0f, 1.0f);
    const float ny = clampf_val(static_cast<float>(rawY - minY) / spanY, 0.0f, 1.0f);

    float sxNorm = nx;
    float syNorm = ny;
    apply_rotation_forward(nx, ny, cfg.rotation, sxNorm, syNorm);

    const float w = static_cast<float>(std::max(1, cfg.screenW - 1));
    const float h = static_cast<float>(std::max(1, cfg.screenH - 1));
    outScrX = sxNorm * w;
    outScrY = syNorm * h;
}

void screen_to_raw(
    float scrX,
    float scrY,
    const TouchDeviceCaps& caps,
    const MotorConfig& cfg,
    int32_t& outRawX,
    int32_t& outRawY
) {
    const float w = static_cast<float>(std::max(1, cfg.screenW - 1));
    const float h = static_cast<float>(std::max(1, cfg.screenH - 1));
    const float sxNorm = clampf_val(scrX / w, 0.0f, 1.0f);
    const float syNorm = clampf_val(scrY / h, 0.0f, 1.0f);

    float nx = sxNorm;
    float ny = syNorm;
    apply_rotation_inverse(sxNorm, syNorm, cfg.rotation, nx, ny);

    const int32_t minX = caps.absInfo[ABS_MT_POSITION_X].minimum;
    const int32_t maxX = caps.absInfo[ABS_MT_POSITION_X].maximum;
    const int32_t minY = caps.absInfo[ABS_MT_POSITION_Y].minimum;
    const int32_t maxY = caps.absInfo[ABS_MT_POSITION_Y].maximum;

    const float spanX = static_cast<float>(std::max<int32_t>(1, maxX - minX));
    const float spanY = static_cast<float>(std::max<int32_t>(1, maxY - minY));

    outRawX = clamp_i32(minX + static_cast<int32_t>(lroundf(nx * spanX)), minX, maxX);
    outRawY = clamp_i32(minY + static_cast<int32_t>(lroundf(ny * spanY)), minY, maxY);
}

void compute_slot_trajectory(
    SlotState& slot,
    const TouchDeviceCaps& caps,
    const MotorConfig& cfg
) {
    float rawScrX = 0.0f;
    float rawScrY = 0.0f;
    raw_to_screen(slot.rawX, slot.rawY, caps, cfg, rawScrX, rawScrY);

    const float maxScrX = static_cast<float>(std::max(1, cfg.screenW - 1));
    const float maxScrY = static_cast<float>(std::max(1, cfg.screenH - 1));

    // Se a geometria mudou no meio do gesto, reinicia o slot limpo
    const bool geometryChanged =
        slot.screenW != cfg.screenW ||
        slot.screenH != cfg.screenH ||
        slot.rotation != cfg.rotation;

    if (slot.justStarted || !slot.hasSentOut || geometryChanged) {
        slot.justStarted = false;
        slot.prevRawX = slot.rawX;
        slot.prevRawY = slot.rawY;
        slot.screenW = cfg.screenW;
        slot.screenH = cfg.screenH;
        slot.rotation = cfg.rotation;
        slot.outScrX = clampf_val(rawScrX, 0.0f, maxScrX);
        slot.outScrY = clampf_val(rawScrY, 0.0f, maxScrY);
        screen_to_raw(slot.outScrX, slot.outScrY, caps, cfg, slot.outRawX, slot.outRawY);
        slot.hasSentOut = true;
        return;
    }

    // Reprojetar o frame anterior com a geometria atual
    float prevScrX = 0.0f;
    float prevScrY = 0.0f;
    raw_to_screen(slot.prevRawX, slot.prevRawY, caps, cfg, prevScrX, prevScrY);

    const float stepDx = rawScrX - prevScrX;
    const float stepDy = rawScrY - prevScrY;

    // Deadzone proporcional à resolução para matar jitter com dedo parado
    const float deadzone = std::max(0.25f, static_cast<float>(cfg.screenW) / 2160.0f);
    const float stepDxAdj = (std::fabs(stepDx) < deadzone) ? 0.0f : stepDx;
    const float stepDyAdj = (std::fabs(stepDy) < deadzone) ? 0.0f : stepDy;

    const float scaleX = cfg.sensiEnabled ? cfg.sensiX : 1.0f;
    const float scaleY = cfg.sensiEnabled ? cfg.sensiY : 1.0f;

    slot.outScrX = clampf_val(slot.outScrX + stepDxAdj * scaleX, 0.0f, maxScrX);
    slot.outScrY = clampf_val(slot.outScrY + stepDyAdj * scaleY, 0.0f, maxScrY);

    screen_to_raw(slot.outScrX, slot.outScrY, caps, cfg, slot.outRawX, slot.outRawY);
    slot.prevRawX = slot.rawX;
    slot.prevRawY = slot.rawY;
}

struct WorkerArgs {
    int evdevFd;
    int uinputFd;
    TouchDeviceCaps caps;
};

void seed_initial_slots(int evdevFd, const TouchDeviceCaps& caps, SlotState* slots, int& currentSlot) {
    if (caps.hasAbs[ABS_MT_SLOT]) {
        currentSlot = clamp_i32(caps.absInfo[ABS_MT_SLOT].value, 0, kMaxSlots - 1);
    } else {
        currentSlot = 0;
    }

    const int numSlots = clamp_i32(caps.slotMax + 1, 1, kMaxSlots);
    const size_t reqSize = sizeof(uint32_t) + static_cast<size_t>(numSlots) * sizeof(int32_t);

    MtSlotsRequest mtReq{};
    mtReq.code = ABS_MT_POSITION_X;
    if (ioctl(evdevFd, _IOC(_IOC_READ, 'E', 0x93, reqSize), &mtReq) == 0) {
        for (int i = 0; i < numSlots; ++i) {
            slots[i].rawX = mtReq.values[i];
        }
    }

    memset(&mtReq, 0, sizeof(mtReq));
    mtReq.code = ABS_MT_POSITION_Y;
    if (ioctl(evdevFd, _IOC(_IOC_READ, 'E', 0x93, reqSize), &mtReq) == 0) {
        for (int i = 0; i < numSlots; ++i) {
            slots[i].rawY = mtReq.values[i];
        }
    }

    memset(&mtReq, 0, sizeof(mtReq));
    mtReq.code = ABS_MT_TRACKING_ID;
    if (ioctl(evdevFd, _IOC(_IOC_READ, 'E', 0x93, reqSize), &mtReq) == 0) {
        for (int i = 0; i < numSlots; ++i) {
            slots[i].trackingId = mtReq.values[i];
            slots[i].active = (mtReq.values[i] >= 0);
            slots[i].justStarted = slots[i].active;
            if (slots[i].active) {
                slots[i].prevRawX = slots[i].rawX;
                slots[i].prevRawY = slots[i].rawY;
                slots[i].hasSentOut = false;
            }
        }
    }
}

void process_packet(
    const std::vector<struct input_event>& packet,
    int ufd,
    const TouchDeviceCaps& caps,
    SlotState* slots,
    int& scanSlot,
    int& emitSlot,
    std::vector<struct input_event>& outEvents
) {
    if (packet.empty()) return;

    MotorConfig cfgSnapshot;
    {
        std::lock_guard<std::mutex> lock(g_cfg_mute
void compute_slot_trajectory(
    SlotState& slot,
    const TouchDeviceCaps& caps,
    const MotorConfig& cfg
) {
    float rawScrX = 0.0f;
    float rawScrY = 0.0f;
    raw_to_screen(slot.rawX, slot.rawY, caps, cfg, rawScrX, rawScrY);

    const float maxScrX = static_cast<float>(std::max(1, cfg.screenW - 1));
    const float maxScrY = static_cast<float>(std::max(1, cfg.screenH - 1));

    const bool geometryChanged =
        slot.screenW != cfg.screenW ||
        slot.screenH != cfg.screenH ||
        slot.rotation != cfg.rotation;

    if (slot.justStarted || !slot.hasSentOut || geometryChanged) {
        slot.justStarted = false;
        slot.prevRawX = slot.rawX;
        slot.prevRawY = slot.rawY;
        slot.screenW = cfg.screenW;
        slot.screenH = cfg.screenH;
        slot.rotation = cfg.rotation;
        slot.outScrX = clampf_val(rawScrX, 0.0f, maxScrX);
        slot.outScrY = clampf_val(rawScrY, 0.0f, maxScrY);
        screen_to_raw(slot.outScrX, slot.outScrY, caps, cfg, slot.outRawX, slot.outRawY);
        slot.hasSentOut = true;
        return;
    }

    float prevScrX = 0.0f;
    float prevScrY = 0.0f;
    raw_to_screen(slot.prevRawX, slot.prevRawY, caps, cfg, prevScrX, prevScrY);

    const float stepDx = rawScrX - prevScrX;
    const float stepDy = rawScrY - prevScrY;

    const float deadzone = std::max(0.25f, static_cast<float>(cfg.screenW) / 2160.0f);
    const float stepDxAdj = (std::fabs(stepDx) < deadzone) ? 0.0f : stepDx;
    const float stepDyAdj = (std::fabs(stepDy) < deadzone) ? 0.0f : stepDy;

    const float scaleX = cfg.sensiEnabled ? cfg.sensiX : 1.0f;
    const float scaleY = cfg.sensiEnabled ? cfg.sensiY : 1.0f;

    slot.outScrX = clampf_val(slot.outScrX + stepDxAdj * scaleX, 0.0f, maxScrX);
    slot.outScrY = clampf_val(slot.outScrY + stepDyAdj * scaleY, 0.0f, maxScrY);

    screen_to_raw(slot.outScrX, slot.outScrY, caps, cfg, slot.outRawX, slot.outRawY);
    slot.prevRawX = slot.rawX;
    slot.prevRawY = slot.rawY;
}

struct WorkerArgs {
    int evdevFd;
    int uinputFd;
    TouchDeviceCaps caps;
};

void seed_initial_slots(int evdevFd, const TouchDeviceCaps& caps, SlotState* slots, int& currentSlot) {
    if (caps.hasAbs[ABS_MT_SLOT]) {
        currentSlot = clamp_i32(caps.absInfo[ABS_MT_SLOT].value, 0, kMaxSlots - 1);
    } else {
        currentSlot = 0;
    }

    const int numSlots = clamp_i32(caps.slotMax + 1, 1, kMaxSlots);
    const size_t reqSize = sizeof(uint32_t) + static_cast<size_t>(numSlots) * sizeof(int32_t);

    MtSlotsRequest mtReq{};
    mtReq.code = ABS_MT_POSITION_X;
    if (ioctl(evdevFd, _IOC(_IOC_READ, 'E', 0x93, reqSize), &mtReq) == 0) {
        for (int i = 0; i < numSlots; ++i) {
            slots[i].rawX = mtReq.values[i];
        }
    }

    memset(&mtReq, 0, sizeof(mtReq));
    mtReq.code = ABS_MT_POSITION_Y;
    if (ioctl(evdevFd, _IOC(_IOC_READ, 'E', 0x93, reqSize), &mtReq) == 0) {
        for (int i = 0; i < numSlots; ++i) {
            slots[i].rawY = mtReq.values[i];
        }
    }

    memset(&mtReq, 0, sizeof(mtReq));
    mtReq.code = ABS_MT_TRACKING_ID;
    if (ioctl(evdevFd, _IOC(_IOC_READ, 'E', 0x93, reqSize), &mtReq) == 0) {
        for (int i = 0; i < numSlots; ++i) {
            slots[i].trackingId = mtReq.values[i];
            slots[i].active = (mtReq.values[i] >= 0);
            slots[i].justStarted = slots[i].active;
            if (slots[i].active) {
                slots[i].prevRawX = slots[i].rawX;
                slots[i].prevRawY = slots[i].rawY;
                slots[i].hasSentOut = false;
            }
        }
    }
}

void process_packet(
    const std::vector<struct input_event>& packet,
    int ufd,
    const TouchDeviceCaps& caps,
    SlotState* slots,
    int& scanSlot,
    int& emitSlot,
    std::vector<struct input_event>& outEvents
) {
    if (packet.empty()) return;

    MotorConfig cfgSnapshot;
    {
        std::lock_guard<std::mutex> lock(g_cfg_mutex);
        cfgSnapshot = g_cfg;
    }

    for (int i = 0; i < kMaxSlots; ++i) {
        slots[i].touchedInPacket = false;
    }

    int slotCursor = scanSlot;
    const bool hasMtSlot = caps.hasAbs[ABS_MT_SLOT];

    bool packetSetsTrackingId[kMaxSlots]{};

    for (const auto& ev : packet) {
        if (ev.type == EV_KEY && ev.code == BTN_TOUCH && !hasMtSlot) {
            slots[0].touchedInPacket = true;
            if (ev.value != 0) {
                if (!slots[0].active) {
                    slots[0].resetAll();
                    slots[0].touchedInPacket = true;
                    slots[0].active = true;
                    slots[0].justStarted = true;
                    slots[0].trackingId = 1;
                }
            } else {
                slots[0].resetAll();
            }
        } else if (ev.type == EV_ABS) {
            switch (ev.code) {
                case ABS_MT_SLOT:
                    slotCursor = clamp_i32(ev.value, 0, kMaxSlots - 1);
                    slots[slotCursor].touchedInPacket = true;
                    break;
                case ABS_MT_TRACKING_ID:
                    slots[slotCursor].touchedInPacket = true;
                    if (ev.value >= 0) {
                        packetSetsTrackingId[slotCursor] = true;
                        if (!slots[slotCursor].active || slots[slotCursor].trackingId != ev.value) {
                            slots[slotCursor].resetAll();
                            slots[slotCursor].touchedInPacket = true;
                            slots[slotCursor].active = true;
                            slots[slotCursor].justStarted = true;
                            slots[slotCursor].trackingId = ev.value;
                        }
                    } else {
                        packetSetsTrackingId[slotCursor] = false;
                        slots[slotCursor].resetAll();
                    }
                    break;
                case ABS_MT_POSITION_X:
                case ABS_X:
                    if (ev.code == ABS_MT_POSITION_X || !hasMtSlot) {
                        slots[slotCursor].touchedInPacket = true;
                        slots[slotCursor].rawX = ev.value;
                    }
                    break;
                case ABS_MT_POSITION_Y:
                case ABS_Y:
                    if (ev.code == ABS_MT_POSITION_Y || !hasMtSlot) {
                        slots[slotCursor].touchedInPacket = true;
                        slots[slotCursor].rawY = ev.value;
                    }
                    break;
                default:
                    break;
            }
        }
    }
    scanSlot = slotCursor;

    for (int i = 0; i < kMaxSlots; ++i) {
        if (!slots[i].active) continue;
        if (slots[i].touchedInPacket || slots[i].justStarted) {
            compute_slot_trajectory(slots[i], caps, cfgSnapshot);
        }
    }

    outEvents.clear();
    bool emittedSlotXY[kMaxSlots]{};
    bool emittedTrackingId[kMaxSlots]{};
    int curSlot = emitSlot;

    auto flushSlotXYIfNeeded = [&](int s, const struct timeval& tv, bool allowSlotSwitch) {
        if (s < 0 || s >= kMaxSlots || !slots[s].active ||
            !slots[s].touchedInPacket || emittedSlotXY[s]) {
            return;
        }
        if (packetSetsTrackingId[s] && !emittedTrackingId[s]) {
            return;
        }
        if (hasMtSlot && curSlot != s) {
            if (!allowSlotSwitch) return;
            struct input_event es{};
            es.time = tv;
            es.type = EV_ABS;
            es.code = ABS_MT_SLOT;
            es.value = s;
            outEvents.push_back(es);
            curSlot = s;
        }
        if (hasMtSlot || caps.hasAbs[ABS_MT_POSITION_X]) {
            struct input_event ex{};
            ex.time = tv;
            ex.type = EV_ABS;
            ex.code = ABS_MT_POSITION_X;
            ex.value = slots[s].outRawX;
            outEvents.push_back(ex);

            struct input_event ey{};
            ey.time = tv;
            ey.type = EV_ABS;
            ey.code = ABS_MT_POSITION_Y;
            ey.value = slots[s].outRawY;
            outEvents.push_back(ey);
        } else if (s == 0) {
            struct input_event ex{};
            ex.time = tv;
            ex.type = EV_ABS;
            ex.code = ABS_X;
            ex.value = slots[0].outRawX;
            outEvents.push_back(ex);

            struct input_event ey{};
            ey.time = tv;
            ey.type = EV_ABS;
            ey.code = ABS_Y;
            ey.value = slots[0].outRawY;
            outEvents.push_back(ey);
        }
        emittedSlotXY[s] = true;
    };

    auto restoreScanSlot = [&](const struct timeval& tv) {
        if (hasMtSlot && curSlot != scanSlot) {
            struct input_event er{};
            er.time = tv;
            er.type = EV_ABS;
            er.code = ABS_MT_SLOT;
            er.value = scanSlot;
            outEvents.push_back(er);
            curSlot = scanSlot;
        }
    };

    for (const auto& ev : packet) {
        if (ev.type == EV_ABS) {
            if (ev.code == ABS_MT_SLOT) {
                const int nextSlot = clamp_i32(ev.value, 0, kMaxSlots - 1);
                if (nextSlot != curSlot) {
                    flushSlotXYIfNeeded(curSlot, ev.time, false);
                }
                curSlot = nextSlot;
                outEvents.push_back(ev);
                continue;
            }
            if (ev.code == ABS_MT_TRACKING_ID) {
                outEvents.push_back(ev);
                if (ev.value >= 0) {
                    emittedTrackingId[curSlot] = true;
                } else {
                    emittedTrackingId[curSlot] = false;
                }
                continue;
            }
            if (ev.code == ABS_MT_POSITION_X || ev.code == ABS_MT_POSITION_Y) {
                if (slots[curSlot].active) {
                    if (!emittedSlotXY[curSlot] &&
                        (!packetSetsTrackingId[curSlot] || emittedTrackingId[curSlot])) {
                        flushSlotXYIfNeeded(curSlot, ev.time, false);
                    }
                    continue;
                }
            }
            if ((ev.code == ABS_X || ev.code == ABS_Y) && !hasMtSlot && slots[0].active) {
                if (!emittedSlotXY[0]) {
                    flushSlotXYIfNeeded(0, ev.time, false);
                }
                continue;
            }
        } else if (ev.type == EV_SYN && ev.code == SYN_REPORT) {
            flushSlotXYIfNeeded(curSlot, ev.time, false);
            for (int s = 0; s < kMaxSlots; ++s) {
                if (!emittedSlotXY[s] && slots[s].active && slots[s].touchedInPacket) {
                    flushSlotXYIfNeeded(s, ev.time, true);
                }
            }
            restoreScanSlot(ev.time);
            outEvents.push_back(ev);
            continue;
        }

        outEvents.push_back(ev);
    }
    emitSlot = curSlot;

    write_events_reliable(ufd, outEvents.data(), outEvents.size());
    g_filtered_packets.fetch_add(1, std::memory_order_relaxed);
}
void* touch_worker_main(void* arg) {
    WorkerArgs* args = reinterpret_cast<WorkerArgs*>(arg);
    const int efd = args->evdevFd;
    const int ufd = args->uinputFd;
    const TouchDeviceCaps caps = args->caps;
    delete args;

    nice(-8);

    SlotState slots[kMaxSlots]{};
    int scanSlot = 0;
    int emitSlot = 0;
    seed_initial_slots(efd, caps, slots, scanSlot);
    emitSlot = scanSlot;

    std::vector<struct input_event> packet;
    packet.reserve(32);
    std::vector<struct input_event> outEvents;
    outEvents.reserve(64);

    struct input_event buf[64]{};
    struct pollfd pfd{};
    pfd.fd = efd;
    pfd.events = POLLIN;

    while (g_running.load(std::memory_order_acquire)) {
        const int pr = poll(&pfd, 1, 80);
        if (pr < 0) {
            if (errno == EINTR) continue;
            LOGW("poll failed errno=%d", errno);
            break;
        }
        if (pr == 0) continue;

        if (pfd.revents & (POLLERR | POLLHUP | POLLNVAL)) {
            LOGW("poll hangup/error revents=%d", pfd.revents);
            break;
        }

        if (!(pfd.revents & POLLIN)) continue;

        while (g_running.load(std::memory_order_acquire)) {
            ssize_t n = read(efd, buf, sizeof(buf));
            if (n < 0) {
                if (errno == EAGAIN || errno == EWOULDBLOCK) break;
                if (errno == EINTR) continue;
                LOGW("read evdev failed errno=%d", errno);
                g_running.store(false, std::memory_order_release);
                break;
            }
            if (n == 0) break;

            const size_t count = static_cast<size_t>(n) / sizeof(struct input_event);
            for (size_t i = 0; i < count; ++i) {
                const struct input_event& ev = buf[i];
                if (ev.type == EV_SYN && ev.code == SYN_DROPPED) {
                    packet.clear();
                    for (int s = 0; s < kMaxSlots; ++s) {
                        slots[s].resetAll();
                    }
                    seed_initial_slots(efd, caps, slots, scanSlot);
                    emitSlot = scanSlot;
                    write_events_reliable(ufd, &ev, 1);
                    continue;
                }

                packet.push_back(ev);
                if ((ev.type == EV_SYN && ev.code == SYN_REPORT) ||
                    packet.size() >= kMaxPacketEvents) {
                    process_packet(packet, ufd, caps, slots, scanSlot, emitSlot, outEvents);
                    packet.clear();
                }
            }
        }
    }

    g_running.store(false, std::memory_order_release);
    LOGI("Touch worker exited");
    return nullptr;
}

std::string stop_motor_internal() {
    std::lock_guard<std::mutex> lock(g_lifecycle_mutex);
    g_running.store(false, std::memory_order_release);

    if (!g_thread_joined) {
        pthread_join(g_worker_thread, nullptr);
        g_thread_joined = true;
    }

    release_descriptors_safe();
    set_status_str("PARADO");
    return "PARADO";
}

void update_config_values(
    jint screenW,
    jint screenH,
    jint rotation,
    jboolean sensiEnabled,
    jfloat sensiX,
    jfloat sensiY
) {
    std::lock_guard<std::mutex> lock(g_cfg_mutex);
    g_cfg.screenW = std::max(100, static_cast<int>(screenW));
    g_cfg.screenH = std::max(100, static_cast<int>(screenH));
    g_cfg.rotation = static_cast<int>(rotation) & 3;

    g_cfg.sensiEnabled = (sensiEnabled == JNI_TRUE);
    g_cfg.sensiX = clampf_val(sensiX, 0.5f, 5.0f);
    g_cfg.sensiY = clampf_val(sensiY, 0.5f, 5.0f);
}

std::string start_motor_internal() {
    install_signal_safeguards();
    std::lock_guard<std::mutex> lock(g_lifecycle_mutex);

    if (g_running.load(std::memory_order_acquire) &&
        g_evdev_fd.load(std::memory_order_acquire) >= 0 &&
        g_uinput_fd.load(std::memory_order_acquire) >= 0) {
        std::lock_guard<std::mutex> slock(g_status_mutex);
        return "ATIVO:" + g_device_path + "|" + g_device_name;
    }

    g_running.store(false, std::memory_order_release);
    if (!g_thread_joined) {
        pthread_join(g_worker_thread, nullptr);
        g_thread_joined = true;
    }
    release_descriptors_safe();

    TouchDeviceCaps caps;
    int findErr = 0;
    int efd = find_best_touchscreen(caps, findErr);
    if (efd < 0) {
        std::string code = (findErr == EACCES || findErr == EPERM)
            ? ("NO_PERMISSION_EVDEV:" + std::string(strerror(findErr)))
            : ("NO_TOUCHSCREEN:" + std::string(strerror(findErr)));
        set_status_str(code);
        LOGW("Touchscreen discovery failed: %s", code.c_str());
        return code;
    }

    int uinputErr = 0;
    int ufd = create_virtual_uinput(caps, uinputErr);
    if (ufd < 0) {
        close(efd);
        std::string code = (uinputErr == EACCES || uinputErr == EPERM)
            ? ("NO_PERMISSION_UINPUT:" + std::string(strerror(uinputErr)))
            : ("UINPUT_FAIL:" + std::string(strerror(uinputErr)));
        set_status_str(code);
        LOGW("uinput creation failed: %s", code.c_str());
        return code;
    }

    usleep(35000);

    if (ioctl(efd, EVIOCGRAB, 1) < 0) {
        int grabErr = errno;
        ioctl(ufd, UI_DEV_DESTROY);
        close(ufd);
        close(efd);
        std::string code = "GRAB_FAIL:" + std::string(strerror(grabErr));
        set_status_str(code);
        LOGW("EVIOCGRAB failed: %s", code.c_str());
        return code;
    }

    g_evdev_fd.store(efd, std::memory_order_release);
    g_uinput_fd.store(ufd, std::memory_order_release);
    g_grabbed.store(true, std::memory_order_release);
    g_running.store(true, std::memory_order_release);

    WorkerArgs* wargs = new WorkerArgs{efd, ufd, caps};
    if (pthread_create(&g_worker_thread, nullptr, touch_worker_main, wargs) != 0) {
        delete wargs;
        g_running.store(false, std::memory_order_release);
        release_descriptors_safe();
        set_status_str("THREAD_FAIL");
        return "THREAD_FAIL";
    }
    g_thread_joined = false;

    std::string activeStatus = "ATIVO:" + caps.path + "|" + caps.name;
    {
        std::lock_guard<std::mutex> slock(g_status_mutex);
        g_device_path = caps.path;
        g_device_name = caps.name;
        g_status_str = activeStatus;
    }

    LOGI("Nexora native evdev motor started on %s (%s)", caps.path.c_str(), caps.name.c_str());
    return activeStatus;
}

} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_example_shizuku_NexoraTouchMotorBridge_nativeStartOrUpdateMotor(
    JNIEnv* env,
    jobject /* thiz */,
    jint screenW,
    jint screenH,
    jint rotation,
    jboolean /* dragEnabled */,
    jint /* dragPercent */,
    jfloat /* dragCxPx */,
    jfloat /* dragCyPx */,
    jfloat /* dragRadiusPx */,
    jboolean /* stableEnabled */,
    jint /* stablePercent */,
    jint /* stableDelayMs */,
    jfloat /* stableCxPx */,
    jfloat /* stableCyPx */,
    jfloat /* stableRadiusPx */,
    jboolean /* focusEnabled */,
    jfloat /* focusCxPx */,
    jfloat /* focusCyPx */,
    jfloat /* focusRadiusPx */,
    jint /* touchAreaMode */,
    jboolean sensiEnabled,
    jboolean /* sensiAccel */,
    jfloat sensiX,
    jfloat sensiY
) {
    update_config_values(screenW, screenH, rotation, sensiEnabled, sensiX, sensiY);

    MotorConfig cfgSnapshot;
    {
        std::lock_guard<std::mutex> lock(g_cfg_mutex);
        cfgSnapshot = g_cfg;
    }

    const bool sensiActive = cfgSnapshot.sensiEnabled &&
        (cfgSnapshot.sensiX != 1.0f || cfgSnapshot.sensiY != 1.0f);

    if (!sensiActive) {
        std::string stopped = stop_motor_internal();
        return env->NewStringUTF(("STANDBY:" + stopped).c_str());
    }

    std::string status = start_motor_internal();
    return env->NewStringUTF(status.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_example_shizuku_NexoraTouchMotorBridge_nativeUpdateSensitivityCurve(
    JNIEnv* env,
    jobject /* thiz */,
    jint /* curveMode */,
    jfloat /* midX */,
    jfloat /* midY */,
    jint /* smoothing */,
    jfloat /* deadzonePx */
) {
    return env->NewStringUTF("CURVA_DESATIVADA");
}

JNIEXPORT jstring JNICALL
Java_com_example_shizuku_NexoraTouchMotorBridge_nativeStopMotor(
    JNIEnv* env,
    jobject /* thiz */
) {
    std::string res = stop_motor_internal();
    return env->NewStringUTF(res.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_example_shizuku_NexoraTouchMotorBridge_nativeGetStatus(
    JNIEnv* env,
    jobject /* thiz */
) {
    std::string st = get_status_str();
    MotorConfig snap;
    {
        std::lock_guard<std::mutex> lock(g_cfg_mutex);
        snap = g_cfg;
    }
    char buf[256];
    snprintf(
        buf,
        sizeof(buf),
        "%s|pkts=%lld|sensi=%.2fx%.2f",
        st.c_str(),
        static_cast<long long>(g_filtered_packets.load(std::memory_order_relaxed)),
        snap.sensiX,
        snap.sensiY
    );
    return env->NewStringUTF(buf);
}

JNIEXPORT jboolean JNICALL
Java_com_example_shizuku_NexoraTouchMotorBridge_nativeIsRunning(
    JNIEnv* /* env */,
    jobject /* thiz */
) {
    return g_running.load(std::memory_order_acquire) ? JNI_TRUE : JNI_FALSE;
}

} // extern "C"