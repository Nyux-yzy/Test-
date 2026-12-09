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
#include <time.h>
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

inline bool test_bit(const unsigned long* arr, int bit) {
    if (bit < 0) return false;
    return (arr[bit / kBitsPerLong] >> (bit % kBitsPerLong)) & 1UL;
}

inline int64_t timeval_to_us(const struct timeval& tv) {
    return static_cast<int64_t>(tv.tv_sec) * 1000000LL + static_cast<int64_t>(tv.tv_usec);
}

inline int64_t now_monotonic_us() {
    struct timespec ts{};
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return static_cast<int64_t>(ts.tv_sec) * 1000000LL + static_cast<int64_t>(ts.tv_nsec) / 1000LL;
}

inline float clampf_val(float v, float lo, float hi) {
    return (v < lo) ? lo : (v > hi ? hi : v);
}

inline int32_t clamp_i32(int32_t v, int32_t lo, int32_t hi) {
    return (v < lo) ? lo : (v > hi ? hi : v);
}

struct MotorConfig {
    int screenW = 1080;
    int screenH = 2400;
    int rotation = 0; // Surface.ROTATION_0..270 -> 0..3

    bool dragEnabled = false;
    int dragPercent = 0;
    float dragCxPx = 0.0f;
    float dragCyPx = 0.0f;
    float dragRadiusPx = 0.0f;

    bool stableEnabled = false;
    int stablePercent = 0;
    int stableDelayMs = 0;
    float stableCxPx = 0.0f;
    float stableCyPx = 0.0f;
    float stableRadiusPx = 0.0f;

    bool focusEnabled = false;
    float focusCxPx = 0.0f;
    float focusCyPx = 0.0f;
    float focusRadiusPx = 0.0f;

    int touchAreaMode = 2; // 0=FULL_SCREEN, 1=LEFT_SIDE, 2=RIGHT_SIDE, 3=FOCUS_CIRCLE
    bool sensiEnabled = true;
    bool sensiAccel = true;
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

    float startScrX = 0.0f;
    float startScrY = 0.0f;
    float prevRawScrX = 0.0f;
    float prevRawScrY = 0.0f;
    float prevWorkScrX = 0.0f;
    float prevWorkScrY = 0.0f;
    float emaScrX = 0.0f;
    float emaScrY = 0.0f;
    float outScrX = 0.0f;
    float outScrY = 0.0f;
    int64_t downTimeUs = 0;
    int64_t lastTimeUs = 0;

    bool inDrag = false;
    bool inStable = false;
    bool inFocus = false;
    bool inSensiZone = false;
    bool pendingAutoEmit = false;

    bool isCaptured() const {
        return inDrag || inStable || inFocus || inSensiZone;
    }

    void resetAll() {
        active = false;
        justStarted = false;
        hasSentOut = false;
        touchedInPacket = false;
        pendingAutoEmit = false;
        trackingId = -1;
        inDrag = false;
        inStable = false;
        inFocus = false;
        inSensiZone = false;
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
std::atomic<int64_t> g_captured_touches{0};
std::atomic<int64_t> g_passthrough_touches{0};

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

void emergency_ungrab_and_close() {
    int efd = g_evdev_fd.exchange(-1);
    if (efd >= 0) {
        if (g_grabbed.exchange(false)) {
            ioctl(efd, EVIOCGRAB, 0);
        }
        close(efd);
    }
    int ufd = g_uinput_fd.exchange(-1);
    if (ufd >= 0) {
        ioctl(ufd, UI_DEV_DESTROY);
        close(ufd);
    }
}

void handle_termination_signal(int sig) {
    g_running.store(false);
    emergency_ungrab_and_close();
    signal(sig, SIG_DFL);
    raise(sig);
}

void install_signal_safeguards() {
    static bool installed = false;
    if (!installed) {
        installed = true;
        signal(SIGTERM, handle_termination_signal);
        signal(SIGINT, handle_termination_signal);
    }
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
        // Skip trackpads/touchpads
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
    // Always guarantee BTN_TOUCH is registered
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
    if (ufd < 0 || count == 0) return;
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
    switch (cfg.rotation & 3) {
        case 1: // ROTATION_90
            sxNorm = ny;
            syNorm = 1.0f - nx;
            break;
        case 2: // ROTATION_180
            sxNorm = 1.0f - nx;
            syNorm = 1.0f - ny;
            break;
        case 3: // ROTATION_270
            sxNorm = 1.0f - ny;
            syNorm = nx;
            break;
        default: // ROTATION_0
            sxNorm = nx;
            syNorm = ny;
            break;
    }

    const float w = static_cast<float>(std::max(1, cfg.screenW));
    const float h = static_cast<float>(std::max(1, cfg.screenH));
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
    const float w = static_cast<float>(std::max(1, cfg.screenW));
    const float h = static_cast<float>(std::max(1, cfg.screenH));
    const float sxNorm = clampf_val(scrX / w, 0.0f, 1.0f);
    const float syNorm = clampf_val(scrY / h, 0.0f, 1.0f);

    float nx = sxNorm;
    float ny = syNorm;
    switch (cfg.rotation & 3) {
        case 1: // ROTATION_90
            nx = 1.0f - syNorm;
            ny = sxNorm;
            break;
        case 2: // ROTATION_180
            nx = 1.0f - sxNorm;
            ny = 1.0f - syNorm;
            break;
        case 3: // ROTATION_270
            nx = syNorm;
            ny = 1.0f - sxNorm;
            break;
        default: // ROTATION_0
            nx = sxNorm;
            ny = syNorm;
            break;
    }

    const int32_t minX = caps.absInfo[ABS_MT_POSITION_X].minimum;
    const int32_t maxX = caps.absInfo[ABS_MT_POSITION_X].maximum;
    const int32_t minY = caps.absInfo[ABS_MT_POSITION_Y].minimum;
    const int32_t maxY = caps.absInfo[ABS_MT_POSITION_Y].maximum;

    const float spanX = static_cast<float>(std::max<int32_t>(1, maxX - minX));
    const float spanY = static_cast<float>(std::max<int32_t>(1, maxY - minY));

    outRawX = clamp_i32(minX + static_cast<int32_t>(lroundf(nx * spanX)), minX, maxX);
    outRawY = clamp_i32(minY + static_cast<int32_t>(lroundf(ny * spanY)), minY, maxY);
}

inline bool is_inside_circle(float px, float py, float cx, float cy, float radius) {
    if (radius <= 1.0f) return false;
    const float dx = px - cx;
    const float dy = py - cy;
    return (dx * dx + dy * dy) <= (radius * radius);
}

float compute_auto_hold_dy(
    const SlotState& slot,
    const MotorConfig& cfg,
    int64_t nowUs,
    float dtMs,
    float manualSpeedY
) {
    const float safeDtMs = clampf_val(dtMs, 0.0f, 50.0f);
    if (safeDtMs <= 0.1f) return 0.0f;

    const int64_t elapsedMs = (nowUs - slot.downTimeUs) / 1000LL;
    const float h = static_cast<float>(std::max(100, cfg.screenH));

    // Drag Aim: holding finger inside Drag circle automatically pulls aim upward (-Y)
    if (slot.inDrag && cfg.dragEnabled && cfg.dragPercent > 0) {
        if (elapsedMs < 18LL) return 0.0f;
        // Let intentional downward swipe override auto-climb so player retains full control
        if (manualSpeedY > 0.30f) return 0.0f;

        const float dragFrac = clampf_val(static_cast<float>(cfg.dragPercent) / 100.0f, 0.0f, 1.0f);
        const float phaseFactor = (elapsedMs < 240LL) ? 1.22f : ((elapsedMs < 650LL) ? 0.78f : 0.52f);
        float stableBalance = 1.0f;
        if (slot.inStable && cfg.stableEnabled && cfg.stablePercent > 0) {
            const float stFrac = clampf_val(static_cast<float>(cfg.stablePercent) / 100.0f, 0.0f, 1.0f);
            stableBalance = 1.0f - 0.25f * stFrac;
        }
        const float sensiMul = cfg.sensiEnabled
            ? clampf_val(0.85f + 0.15f * cfg.sensiY, 0.85f, 1.45f)
            : 1.0f;

        const float upPxPerSec = h * (0.11f + 0.54f * dragFrac) * phaseFactor * stableBalance * sensiMul;
        return -(upPxPerSec * (safeDtMs / 1000.0f));
    }

    // Stable Aim: holding inside Stable circle stabilizes tremor & generates controlled downward recoil counter (+Y)
    if (slot.inStable && cfg.stableEnabled && cfg.stablePercent > 0) {
        const int64_t delayGateMs = std::max<int64_t>(20LL, static_cast<int64_t>(cfg.stableDelayMs));
        if (elapsedMs < delayGateMs) return 0.0f;
        // Let intentional fast upward flick override downward hold
        if (manualSpeedY < -0.35f) return 0.0f;

        const float stableFrac = clampf_val(static_cast<float>(cfg.stablePercent) / 100.0f, 0.0f, 1.0f);
        const float downPxPerSec = h * (0.06f + 0.34f * stableFrac);
        return downPxPerSec * (safeDtMs / 1000.0f);
    }

    return 0.0f;
}

void advance_auto_hold_slot(
    SlotState& slot,
    const TouchDeviceCaps& caps,
    const MotorConfig& cfg,
    int64_t nowUs
) {
    if (!slot.active || !slot.hasSentOut) return;
    if (!slot.inDrag && !slot.inStable) return;

    const float dtMs = clampf_val(static_cast<float>(nowUs - slot.lastTimeUs) / 1000.0f, 0.0f, 50.0f);
    slot.lastTimeUs = nowUs;

    const float autoDy = compute_auto_hold_dy(slot, cfg, nowUs, dtMs, 0.0f);
    if (fabsf(autoDy) < 0.0001f) return;

    const float maxScrY = static_cast<float>(std::max(1, cfg.screenH - 1));
    slot.outScrY = clampf_val(slot.outScrY + autoDy, 0.0f, maxScrY);

    const int32_t prevRawX = slot.outRawX;
    const int32_t prevRawY = slot.outRawY;
    screen_to_raw(slot.outScrX, slot.outScrY, caps, cfg, slot.outRawX, slot.outRawY);
    if (slot.outRawX != prevRawX || slot.outRawY != prevRawY) {
        slot.pendingAutoEmit = true;
    }
}

void compute_slot_trajectory(
    SlotState& slot,
    const TouchDeviceCaps& caps,
    const MotorConfig& cfg,
    int64_t packetTimeUs
) {
    float rawScrX = 0.0f;
    float rawScrY = 0.0f;
    raw_to_screen(slot.rawX, slot.rawY, caps, cfg, rawScrX, rawScrY);

    if (slot.justStarted) {
        slot.justStarted = false;
        slot.startScrX = rawScrX;
        slot.startScrY = rawScrY;
        slot.prevRawScrX = rawScrX;
        slot.prevRawScrY = rawScrY;
        slot.prevWorkScrX = rawScrX;
        slot.prevWorkScrY = rawScrY;
        slot.emaScrX = rawScrX;
        slot.emaScrY = rawScrY;
        slot.outScrX = rawScrX;
        slot.outScrY = rawScrY;
        slot.downTimeUs = packetTimeUs;
        slot.lastTimeUs = packetTimeUs;
        slot.hasSentOut = false;
        slot.pendingAutoEmit = false;

        slot.inDrag = cfg.dragEnabled && cfg.dragPercent > 0 &&
            is_inside_circle(rawScrX, rawScrY, cfg.dragCxPx, cfg.dragCyPx, cfg.dragRadiusPx);

        slot.inStable = cfg.stableEnabled && cfg.stablePercent > 0 &&
            is_inside_circle(rawScrX, rawScrY, cfg.stableCxPx, cfg.stableCyPx, cfg.stableRadiusPx);

        slot.inFocus = cfg.focusEnabled && cfg.sensiEnabled &&
            is_inside_circle(rawScrX, rawScrY, cfg.focusCxPx, cfg.focusCyPx, cfg.focusRadiusPx);

        const bool sensiNonNeutral = cfg.sensiEnabled &&
            (fabsf(cfg.sensiX - 1.0f) > 0.02f || fabsf(cfg.sensiY - 1.0f) > 0.02f || cfg.sensiAccel);
        slot.inSensiZone = false;
        if (sensiNonNeutral) {
            const float halfW = static_cast<float>(cfg.screenW) * 0.5f;
            switch (cfg.touchAreaMode) {
                case 0: // FULL_SCREEN
                    slot.inSensiZone = true;
                    break;
                case 1: // LEFT_SIDE
                    slot.inSensiZone = (rawScrX <= halfW);
                    break;
                case 2: // RIGHT_SIDE
                    slot.inSensiZone = (rawScrX >= halfW);
                    break;
                default: // 3=FOCUS_CIRCLE handled by slot.inFocus
                    slot.inSensiZone = false;
                    break;
            }
        }

        if (slot.isCaptured()) {
            g_captured_touches.fetch_add(1, std::memory_order_relaxed);
        } else {
            g_passthrough_touches.fetch_add(1, std::memory_order_relaxed);
        }
    }

    if (!slot.isCaptured()) {
        slot.outRawX = slot.rawX;
        slot.outRawY = slot.rawY;
        slot.prevRawScrX = rawScrX;
        slot.prevRawScrY = rawScrY;
        slot.lastTimeUs = packetTimeUs;
        return;
    }

    const float dtMs = std::max(1.0f, static_cast<float>(packetTimeUs - slot.lastTimeUs) / 1000.0f);
    const float stepDx = rawScrX - slot.prevRawScrX;
    const float stepDy = rawScrY - slot.prevRawScrY;
    const float stepDist = hypotf(stepDx, stepDy);
    const float speedPxPerMs = stepDist / dtMs;
    const float manualSpeedY = stepDy / dtMs;

    float workScrX = rawScrX;
    float workScrY = rawScrY;

    // 1. Stable Aim: velocity-adaptive low-pass + micro-tremor deadband + cross-axis damping
    if (slot.inStable) {
        const float stableFrac = clampf_val(static_cast<float>(cfg.stablePercent) / 100.0f, 0.0f, 1.0f);
        if (!slot.hasSentOut) {
            slot.emaScrX = rawScrX;
            slot.emaScrY = rawScrY;
        } else {
            const float microDeadband = 0.6f + stableFrac * 2.1f;
            float targetX = rawScrX;
            float targetY = rawScrY;
            if (stepDist < microDeadband && speedPxPerMs < 0.25f) {
                const float suppress = 1.0f - stableFrac * 0.72f;
                targetX = slot.emaScrX + (rawScrX - slot.emaScrX) * suppress;
                targetY = slot.emaScrY + (rawScrY - slot.emaScrY) * suppress;
            }
            const float minAlpha = 1.0f - 0.76f * stableFrac;
            const float speedFactor = clampf_val((speedPxPerMs - 0.15f) / 1.65f, 0.0f, 1.0f);
            const float alpha = minAlpha + (1.0f - minAlpha) * speedFactor;

            slot.emaScrX += alpha * (targetX - slot.emaScrX);
            slot.emaScrY += alpha * (targetY - slot.emaScrY);

            // Dampen unintended cross-axis oscillation when sweeping mainly in one axis
            const float totDx = fabsf(slot.emaScrX - slot.startScrX);
            const float totDy = fabsf(slot.emaScrY - slot.startScrY);
            if (totDy > totDx * 1.35f && fabsf(stepDx) > fabsf(stepDy) * 0.4f) {
                slot.emaScrX = slot.emaScrX - (stepDx * 0.32f * stableFrac);
            }
        }
        workScrX = slot.emaScrX;
        workScrY = slot.emaScrY;
    }

    // 2. Step-integrated delta from filtered coordinates (zero jump on DOWN, instant response on reversal)
    float dStepX = workScrX - slot.prevWorkScrX;
    float dStepY = workScrY - slot.prevWorkScrY;

    float scaleX = 1.0f;
    float scaleY = 1.0f;
    const bool applySensi = cfg.sensiEnabled && (slot.inFocus || slot.inSensiZone || slot.inDrag);
    if (applySensi) {
        const float sx = clampf_val(cfg.sensiX, 0.5f, 5.0f);
        const float sy = clampf_val(cfg.sensiY, 0.5f, 5.0f);
        scaleX = sx;
        const bool horizontalSwipeNoise =
            !slot.inStable && !slot.inDrag &&
            fabsf(dStepY) <= 1.5f &&
            fabsf(dStepX) >= std::max(6.0f, fabsf(dStepY) * 4.0f);
        scaleY = horizontalSwipeNoise ? std::min(1.0f, sy) : sy;
    }

    float accelMult = 1.0f;
    if (applySensi && cfg.sensiAccel && speedPxPerMs > 0.38f) {
        accelMult = 1.0f + clampf_val((speedPxPerMs - 0.38f) / 2.4f, 0.0f, 1.0f) * 0.45f;
    }

    if (slot.inDrag) {
        const float dragFrac = clampf_val(static_cast<float>(cfg.dragPercent) / 100.0f, 0.0f, 1.0f);
        if (dStepY < 0.0f) {
            // Upward swipe inside Drag circle ("subir capa"): boost upward curve + tame horizontal drift
            const float upGain = 1.0f + dragFrac * 1.35f;
            dStepY *= upGain;
            dStepX *= (1.0f - dragFrac * 0.18f);
        } else {
            dStepY *= (1.0f + dragFrac * 0.20f);
        }
    }

    const float maxScrX = static_cast<float>(std::max(1, cfg.screenW - 1));
    const float maxScrY = static_cast<float>(std::max(1, cfg.screenH - 1));
    if (!slot.hasSentOut) {
        slot.outScrX = clampf_val(slot.startScrX, 0.0f, maxScrX);
        slot.outScrY = clampf_val(slot.startScrY, 0.0f, maxScrY);
    } else if (applySensi && !slot.inStable && !slot.inDrag) {
        // Use physical displacement from finger-down so a return to the same
        // coordinate always produces the same output, even after clipping.
        const auto axisOffset = [&](float displacement, float gain) {
            const float boost = cfg.sensiAccel
                ? 1.0f + 0.45f * clampf_val(fabsf(displacement) / 80.0f, 0.0f, 1.0f)
                : 1.0f;
            return displacement * gain * boost;
        };
        slot.outScrX = clampf_val(slot.startScrX + axisOffset(rawScrX - slot.startScrX, scaleX), 0.0f, maxScrX);
        slot.outScrY = clampf_val(slot.startScrY + axisOffset(rawScrY - slot.startScrY, scaleY), 0.0f, maxScrY);
    } else {
        const float autoHoldDy = compute_auto_hold_dy(slot, cfg, packetTimeUs, dtMs, manualSpeedY);
        slot.outScrX = clampf_val(slot.outScrX + dStepX * scaleX * accelMult, 0.0f, maxScrX);
        slot.outScrY = clampf_val(slot.outScrY + dStepY * scaleY * accelMult + autoHoldDy, 0.0f, maxScrY);
    }

    screen_to_raw(slot.outScrX, slot.outScrY, caps, cfg, slot.outRawX, slot.outRawY);
    slot.prevRawScrX = rawScrX;
    slot.prevRawScrY = rawScrY;
    slot.prevWorkScrX = workScrX;
    slot.prevWorkScrY = workScrY;
    slot.lastTimeUs = packetTimeUs;
    slot.hasSentOut = true;
    slot.pendingAutoEmit = false;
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

    struct {
        uint32_t code;
        int32_t values[kMaxSlots];
    } mtReq{};

    const int numSlots = std::min(kMaxSlots, caps.slotMax + 1);
    mtReq.code = ABS_MT_POSITION_X;
    if (ioctl(evdevFd, EVIOCGMTSLOTS(sizeof(mtReq)), &mtReq) == 0) {
        for (int i = 0; i < numSlots; ++i) {
            slots[i].rawX = mtReq.values[i];
        }
    }
    mtReq.code = ABS_MT_POSITION_Y;
    if (ioctl(evdevFd, EVIOCGMTSLOTS(sizeof(mtReq)), &mtReq) == 0) {
        for (int i = 0; i < numSlots; ++i) {
            slots[i].rawY = mtReq.values[i];
        }
    }
    mtReq.code = ABS_MT_TRACKING_ID;
    if (ioctl(evdevFd, EVIOCGMTSLOTS(sizeof(mtReq)), &mtReq) == 0) {
        for (int i = 0; i < numSlots; ++i) {
            slots[i].trackingId = mtReq.values[i];
            slots[i].active = (mtReq.values[i] >= 0);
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
    const int64_t packetTimeUs = now_monotonic_us();

    // Pass 1: Update raw slot states for this packet
    const bool hasMtSlot = caps.hasAbs[ABS_MT_SLOT];
    for (const auto& ev : packet) {
        if (ev.type == EV_KEY && ev.code == BTN_TOUCH && !hasMtSlot) {
            slots[0].touchedInPacket = true;
            if (ev.value != 0) {
                if (!slots[0].active) {
                    slots[0].resetAll();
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
                        if (!slots[slotCursor].active || slots[slotCursor].trackingId != ev.value) {
                            slots[slotCursor].resetAll();
                            slots[slotCursor].active = true;
                            slots[slotCursor].justStarted = true;
                            slots[slotCursor].trackingId = ev.value;
                        }
                    } else {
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

    // Pass 2: Evaluate trajectories for touched slots AND advance stationary hold slots (multi-touch concurrent)
    for (int i = 0; i < kMaxSlots; ++i) {
        if (!slots[i].active) continue;
        if (slots[i].touchedInPacket || slots[i].justStarted) {
            compute_slot_trajectory(slots[i], caps, cfgSnapshot, packetTimeUs);
        } else if (slots[i].inDrag || slots[i].inStable) {
            advance_auto_hold_slot(slots[i], caps, cfgSnapshot, packetTimeUs);
        }
    }

    // Pass 3: Re-emit frame preserving every unmodified slot verbatim and rewriting captured slots
    outEvents.clear();
    bool emittedCapturedXY[kMaxSlots]{};
    int curSlot = emitSlot;
    bool visitedCurrentSlot = false;

    auto flushCapturedSlotXYIfNeeded = [&](int s, const struct timeval& tv) {
        if (s >= 0 && s < kMaxSlots && slots[s].active && (hasMtSlot || slots[s].isCaptured()) &&
            slots[s].touchedInPacket && !emittedCapturedXY[s]) {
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
            }
            emittedCapturedXY[s] = true;
        }
    };

    auto flushPendingAutoHoldSlots = [&](const struct timeval& tv) {
        for (int s = 0; s < kMaxSlots; ++s) {
            if (!slots[s].active || !slots[s].pendingAutoEmit) continue;
            if (hasMtSlot) {
                if (curSlot != s) {
                    struct input_event es{};
                    es.time = tv;
                    es.type = EV_ABS;
                    es.code = ABS_MT_SLOT;
                    es.value = s;
                    outEvents.push_back(es);
                    curSlot = s;
                }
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
            slots[s].pendingAutoEmit = false;
        }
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
                if (visitedCurrentSlot) flushCapturedSlotXYIfNeeded(curSlot, ev.time);
                visitedCurrentSlot = true;
                curSlot = clamp_i32(ev.value, 0, kMaxSlots - 1);
                outEvents.push_back(ev);
                continue;
            }
            visitedCurrentSlot = true;
            if (ev.code == ABS_MT_POSITION_X || ev.code == ABS_MT_POSITION_Y) {
                if (slots[curSlot].active && (hasMtSlot || slots[curSlot].isCaptured())) {
                    if (!emittedCapturedXY[curSlot]) {
                        flushCapturedSlotXYIfNeeded(curSlot, ev.time);
                    }
                    continue;
                }
            }
            if ((ev.code == ABS_X || ev.code == ABS_Y) &&
                !hasMtSlot && slots[0].active && slots[0].isCaptured()) {
                struct input_event modified = ev;
                modified.value = (ev.code == ABS_X) ? slots[0].outRawX : slots[0].outRawY;
                outEvents.push_back(modified);
                continue;
            }
        } else if (ev.type == EV_SYN && ev.code == SYN_REPORT) {
            flushCapturedSlotXYIfNeeded(curSlot, ev.time);
            flushPendingAutoHoldSlots(ev.time);
            outEvents.push_back(ev);
            continue;
        }

        outEvents.push_back(ev);
    }
    emitSlot = curSlot;

    write_events_reliable(ufd, outEvents.data(), outEvents.size());
    g_filtered_packets.fetch_add(1, std::memory_order_relaxed);
}

void emit_auto_hold_tick(
    int ufd,
    const TouchDeviceCaps& caps,
    SlotState* slots,
    int scanSlot,
    int& emitSlot,
    std::vector<struct input_event>& tickEvents
) {
    MotorConfig cfgSnapshot;
    {
        std::lock_guard<std::mutex> lock(g_cfg_mutex);
        cfgSnapshot = g_cfg;
    }

    const int64_t nowUs = now_monotonic_us();
    struct timeval tv{};
    gettimeofday(&tv, nullptr);

    const bool hasMtSlot = caps.hasAbs[ABS_MT_SLOT];
    tickEvents.clear();

    for (int s = 0; s < kMaxSlots; ++s) {
        if (!slots[s].active || !slots[s].hasSentOut) continue;
        if (!slots[s].inDrag && !slots[s].inStable) continue;

        advance_auto_hold_slot(slots[s], caps, cfgSnapshot, nowUs);
        if (!slots[s].pendingAutoEmit) continue;

        if (hasMtSlot) {
            if (emitSlot != s) {
                struct input_event es{};
                es.time = tv;
                es.type = EV_ABS;
                es.code = ABS_MT_SLOT;
                es.value = s;
                tickEvents.push_back(es);
                emitSlot = s;
            }
            struct input_event ex{};
            ex.time = tv;
            ex.type = EV_ABS;
            ex.code = ABS_MT_POSITION_X;
            ex.value = slots[s].outRawX;
            tickEvents.push_back(ex);

            struct input_event ey{};
            ey.time = tv;
            ey.type = EV_ABS;
            ey.code = ABS_MT_POSITION_Y;
            ey.value = slots[s].outRawY;
            tickEvents.push_back(ey);
        } else if (s == 0) {
            struct input_event ex{};
            ex.time = tv;
            ex.type = EV_ABS;
            ex.code = ABS_X;
            ex.value = slots[0].outRawX;
            tickEvents.push_back(ex);

            struct input_event ey{};
            ey.time = tv;
            ey.type = EV_ABS;
            ey.code = ABS_Y;
            ey.value = slots[0].outRawY;
            tickEvents.push_back(ey);
        }
        slots[s].pendingAutoEmit = false;
    }

    if (!tickEvents.empty()) {
        if (hasMtSlot && emitSlot != scanSlot) {
            struct input_event er{};
            er.time = tv;
            er.type = EV_ABS;
            er.code = ABS_MT_SLOT;
            er.value = scanSlot;
            tickEvents.push_back(er);
            emitSlot = scanSlot;
        }
        struct input_event syn{};
        syn.time = tv;
        syn.type = EV_SYN;
        syn.code = SYN_REPORT;
        syn.value = 0;
        tickEvents.push_back(syn);

        write_events_reliable(ufd, tickEvents.data(), tickEvents.size());
        g_filtered_packets.fetch_add(1, std::memory_order_relaxed);
    }
}

void* touch_worker_main(void* arg) {
    WorkerArgs* args = reinterpret_cast<WorkerArgs*>(arg);
    const int efd = args->evdevFd;
    const int ufd = args->uinputFd;
    const TouchDeviceCaps caps = args->caps;
    delete args;

    // Raise thread priority slightly for smoother input dispatch when permitted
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
    std::vector<struct input_event> tickEvents;
    tickEvents.reserve(24);

    struct input_event buf[64]{};
    struct pollfd pfd{};
    pfd.fd = efd;
    pfd.events = POLLIN;

    while (g_running.load(std::memory_order_acquire)) {
        bool anyAutoHoldActive = false;
        for (int i = 0; i < kMaxSlots; ++i) {
            if (slots[i].active && slots[i].hasSentOut && (slots[i].inDrag || slots[i].inStable)) {
                anyAutoHoldActive = true;
                break;
            }
        }
        int pr = poll(&pfd, 1, anyAutoHoldActive ? 8 : 80);
        if (pr < 0) {
            if (errno == EINTR) continue;
            LOGW("poll failed errno=%d", errno);
            break;
        }
        if (pr == 0) {
            if (anyAutoHoldActive) {
                emit_auto_hold_tick(ufd, caps, slots, scanSlot, emitSlot, tickEvents);
            }
            continue;
        }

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
                g_running.store(false);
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

    g_running.store(false);
    emergency_ungrab_and_close();
    if (get_status_str().rfind("NO_PERMISSION", 0) != 0) {
        set_status_str("PARADO");
    }
    LOGI("Touch worker exited cleanly");
    return nullptr;
}

std::string stop_motor_internal() {
    std::lock_guard<std::mutex> lock(g_lifecycle_mutex);
    g_running.store(false);

    if (!g_thread_joined) {
        pthread_join(g_worker_thread, nullptr);
        g_thread_joined = true;
    }

    emergency_ungrab_and_close();
    set_status_str("PARADO");
    return "PARADO";
}

void update_config_values(
    jint screenW,
    jint screenH,
    jint rotation,
    jboolean dragEnabled,
    jint dragPercent,
    jfloat dragCxPx,
    jfloat dragCyPx,
    jfloat dragRadiusPx,
    jboolean stableEnabled,
    jint stablePercent,
    jint stableDelayMs,
    jfloat stableCxPx,
    jfloat stableCyPx,
    jfloat stableRadiusPx,
    jboolean focusEnabled,
    jfloat focusCxPx,
    jfloat focusCyPx,
    jfloat focusRadiusPx,
    jint touchAreaMode,
    jboolean sensiEnabled,
    jboolean sensiAccel,
    jfloat sensiX,
    jfloat sensiY
) {
    std::lock_guard<std::mutex> lock(g_cfg_mutex);
    g_cfg.screenW = std::max(100, static_cast<int>(screenW));
    g_cfg.screenH = std::max(100, static_cast<int>(screenH));
    g_cfg.rotation = static_cast<int>(rotation) & 3;

    g_cfg.dragEnabled = (dragEnabled == JNI_TRUE);
    g_cfg.dragPercent = std::max(0, std::min(100, static_cast<int>(dragPercent)));
    g_cfg.dragCxPx = dragCxPx;
    g_cfg.dragCyPx = dragCyPx;
    g_cfg.dragRadiusPx = std::max(0.0f, dragRadiusPx);

    g_cfg.stableEnabled = (stableEnabled == JNI_TRUE);
    g_cfg.stablePercent = std::max(0, std::min(100, static_cast<int>(stablePercent)));
    g_cfg.stableDelayMs = std::max(0, std::min(300, static_cast<int>(stableDelayMs)));
    g_cfg.stableCxPx = stableCxPx;
    g_cfg.stableCyPx = stableCyPx;
    g_cfg.stableRadiusPx = std::max(0.0f, stableRadiusPx);

    g_cfg.focusEnabled = (focusEnabled == JNI_TRUE);
    g_cfg.focusCxPx = focusCxPx;
    g_cfg.focusCyPx = focusCyPx;
    g_cfg.focusRadiusPx = std::max(0.0f, focusRadiusPx);

    g_cfg.touchAreaMode = std::max(0, std::min(3, static_cast<int>(touchAreaMode)));
    g_cfg.sensiEnabled = (sensiEnabled == JNI_TRUE);
    g_cfg.sensiAccel = (sensiAccel == JNI_TRUE);
    g_cfg.sensiX = clampf_val(sensiX, 0.5f, 5.0f);
    g_cfg.sensiY = clampf_val(sensiY, 0.5f, 5.0f);
}

std::string start_motor_internal() {
    install_signal_safeguards();
    std::lock_guard<std::mutex> lock(g_lifecycle_mutex);

    if (g_running.load() && g_evdev_fd.load() >= 0 && g_uinput_fd.load() >= 0) {
        std::lock_guard<std::mutex> slock(g_status_mutex);
        return "ATIVO:" + g_device_path + "|" + g_device_name;
    }

    // Ensure clean state before starting
    g_running.store(false);
    if (!g_thread_joined) {
        pthread_join(g_worker_thread, nullptr);
        g_thread_joined = true;
    }
    emergency_ungrab_and_close();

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

    // Give kernel/InputReader a moment to register virtual touchscreen before grabbing real one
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

    g_evdev_fd.store(efd);
    g_uinput_fd.store(ufd);
    g_grabbed.store(true);
    g_running.store(true);

    {
        std::lock_guard<std::mutex> slock(g_status_mutex);
        g_device_path = caps.path;
        g_device_name = caps.name;
        g_status_str = "ATIVO:" + caps.path + "|" + caps.name;
    }

    WorkerArgs* wargs = new WorkerArgs{efd, ufd, caps};
    if (pthread_create(&g_worker_thread, nullptr, touch_worker_main, wargs) != 0) {
        delete wargs;
        g_running.store(false);
        emergency_ungrab_and_close();
        set_status_str("THREAD_FAIL");
        return "THREAD_FAIL";
    }
    g_thread_joined = false;

    LOGI("Nexora native evdev motor started on %s (%s)", caps.path.c_str(), caps.name.c_str());
    return "ATIVO:" + caps.path + "|" + caps.name;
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
    jboolean dragEnabled,
    jint dragPercent,
    jfloat dragCxPx,
    jfloat dragCyPx,
    jfloat dragRadiusPx,
    jboolean stableEnabled,
    jint stablePercent,
    jint stableDelayMs,
    jfloat stableCxPx,
    jfloat stableCyPx,
    jfloat stableRadiusPx,
    jboolean focusEnabled,
    jfloat focusCxPx,
    jfloat focusCyPx,
    jfloat focusRadiusPx,
    jint touchAreaMode,
    jboolean sensiEnabled,
    jboolean sensiAccel,
    jfloat sensiX,
    jfloat sensiY
) {
    update_config_values(
        screenW, screenH, rotation,
        dragEnabled, dragPercent, dragCxPx, dragCyPx, dragRadiusPx,
        stableEnabled, stablePercent, stableDelayMs, stableCxPx, stableCyPx, stableRadiusPx,
        focusEnabled, focusCxPx, focusCyPx, focusRadiusPx,
        touchAreaMode, sensiEnabled, sensiAccel, sensiX, sensiY
    );

    const bool sensiZoneActive = (sensiEnabled == JNI_TRUE) &&
        (fabsf(sensiX - 1.0f) > 0.02f || fabsf(sensiY - 1.0f) > 0.02f || sensiAccel == JNI_TRUE) &&
        (touchAreaMode != 3 || (focusEnabled == JNI_TRUE && focusRadiusPx > 1.0f));

    const bool anyModifierActive =
        (dragEnabled == JNI_TRUE && dragPercent > 0 && dragRadiusPx > 1.0f) ||
        (stableEnabled == JNI_TRUE && stablePercent > 0 && stableRadiusPx > 1.0f) ||
        (focusEnabled == JNI_TRUE && sensiEnabled == JNI_TRUE && focusRadiusPx > 1.0f) ||
        sensiZoneActive;

    if (!anyModifierActive) {
        std::string stopped = stop_motor_internal();
        return env->NewStringUTF(("STANDBY:" + stopped).c_str());
    }

    std::string status = start_motor_internal();
    return env->NewStringUTF(status.c_str());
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
    char buf[256];
    snprintf(
        buf,
        sizeof(buf),
        "%s|pkts=%lld|cap=%lld|pass=%lld",
        st.c_str(),
        static_cast<long long>(g_filtered_packets.load(std::memory_order_relaxed)),
        static_cast<long long>(g_captured_touches.load(std::memory_order_relaxed)),
        static_cast<long long>(g_passthrough_touches.load(std::memory_order_relaxed))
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
