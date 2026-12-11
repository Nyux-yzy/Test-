#include <jni.h>
#include <android/log.h>
#include <dlfcn.h>
#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <sys/wait.h>
#include <time.h>
#include <unistd.h>

#include <EGL/egl.h>
#include <GLES2/gl2.h>

#include <algorithm>
#include <atomic>
#include <cmath>
#include <mutex>
#include <string>
#include <vector>

#define LOG_TAG "NexoraGraphicsMotor"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

// Minimal Vulkan ABI types via dlopen("libvulkan.so") so zero static link bloat is added.
typedef uint32_t VkFlags;
typedef uint32_t VkResult;
typedef struct VkInstance_T* VkInstance;
typedef struct VkPhysicalDevice_T* VkPhysicalDevice;
typedef void (*PFN_vkVoidFunction)(void);

struct VkApplicationInfo {
    uint32_t sType;
    const void* pNext;
    const char* pApplicationName;
    uint32_t applicationVersion;
    const char* pEngineName;
    uint32_t engineVersion;
    uint32_t apiVersion;
};

struct VkInstanceCreateInfo {
    uint32_t sType;
    const void* pNext;
    VkFlags flags;
    const VkApplicationInfo* pApplicationInfo;
    uint32_t enabledLayerCount;
    const char* const* ppEnabledLayerNames;
    uint32_t enabledExtensionCount;
    const char* const* ppEnabledExtensionNames;
};

struct VkPhysicalDeviceLimits {
    uint8_t pad[512];
};

struct VkPhysicalDeviceProperties {
    uint32_t apiVersion;
    uint32_t driverVersion;
    uint32_t vendorID;
    uint32_t deviceID;
    uint32_t deviceType;
    char deviceName[256];
    uint8_t pipelineCacheUUID[16];
    VkPhysicalDeviceLimits limits;
};

struct GraphicsMotorConfig {
    std::string packageName;
    std::string presetKey = "EQUILIBRADO";
    int fpsLimit = 0;
    float downscaleFactor = 1.0f;
    int gameModeCode = 2; // 1=standard, 2=performance, 3=battery
    bool msaa4x = false;
    float colorSaturation = 1.0f;
    std::string colorMode = "NATURAL";
    float textureLodBias = 0.0f;
    std::string driverMode = "DEFAULT";
    bool disableVsync = false;
    bool crispPixels = true;
    bool steppedDistance = false;
    bool forceGpu = false;
    bool preserveSensiAndHud = true;
};

using FnSystemPropGet = int (*)(const char* name, char* value);
FnSystemPropGet g_prop_get = nullptr;
std::once_flag g_prop_once;

void init_prop_getter() {
    std::call_once(g_prop_once, []() {
        void* handle = dlopen("libc.so", RTLD_NOW);
        if (handle) {
            g_prop_get = reinterpret_cast<FnSystemPropGet>(dlsym(handle, "__system_property_get"));
        }
    });
}

std::string read_sys_prop(const char* key) {
    init_prop_getter();
    if (!g_prop_get || !key) return "";
    char buf[128]{};
    int len = g_prop_get(key, buf);
    if (len <= 0) return "";
    return std::string(buf, static_cast<size_t>(std::min(len, 127)));
}

inline float clampf_val(float v, float lo, float hi) {
    return (v < lo) ? lo : (v > hi ? hi : v);
}

std::string sanitize_pkg(const std::string& raw) {
    std::string out;
    out.reserve(raw.size());
    for (char c : raw) {
        if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') ||
            (c >= '0' && c <= '9') || c == '.' || c == '_') {
            out.push_back(c);
        }
    }
    return out;
}

std::string sanitize_upper_ident(const std::string& raw, const char* fallback) {
    std::string out;
    for (char c : raw) {
        if ((c >= 'a' && c <= 'z')) {
            out.push_back(static_cast<char>(c - 'a' + 'A'));
        } else if ((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_') {
            out.push_back(c);
        }
    }
    return out.empty() ? std::string(fallback) : out;
}

bool read_first_line(const char* path, char* out, size_t cap) {
    int fd = open(path, O_RDONLY | O_CLOEXEC);
    if (fd < 0) return false;
    ssize_t n = read(fd, out, cap - 1);
    close(fd);
    if (n <= 0) return false;
    out[n] = '\0';
    for (ssize_t i = 0; i < n; ++i) {
        if (out[i] == '\n' || out[i] == '\r') {
            out[i] = '\0';
            break;
        }
    }
    return true;
}

bool write_sysfs_str(const char* path, const char* value) {
    int fd = open(path, O_WRONLY | O_CLOEXEC);
    if (fd < 0) return false;
    size_t len = strlen(value);
    ssize_t w = write(fd, value, len);
    close(fd);
    return w == static_cast<ssize_t>(len);
}

struct GpuTelemetrySnapshot {
    int clockMhz = 0;
    int maxClockMhz = 0;
    int busyPercent = -1;
};

GpuTelemetrySnapshot read_live_gpu_telemetry() {
    GpuTelemetrySnapshot snap;
    char buf[128]{};

    // Qualcomm Adreno KGSL nodes
    if (read_first_line("/sys/class/kgsl/kgsl-3d0/gpuclk", buf, sizeof(buf))) {
        long long hz = strtoll(buf, nullptr, 10);
        if (hz > 1000000LL) snap.clockMhz = static_cast<int>(hz / 1000000LL);
    }
    if (read_first_line("/sys/class/kgsl/kgsl-3d0/max_gpuclk", buf, sizeof(buf))) {
        long long hz = strtoll(buf, nullptr, 10);
        if (hz > 1000000LL) snap.maxClockMhz = static_cast<int>(hz / 1000000LL);
    }
    if (read_first_line("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage", buf, sizeof(buf))) {
        int pct = atoi(buf);
        if (pct >= 0 && pct <= 100) snap.busyPercent = pct;
    }

    // ARM Mali / Generic devfreq GPU nodes fallback
    if (snap.clockMhz == 0 || snap.busyPercent < 0) {
        DIR* dir = opendir("/sys/class/devfreq");
        if (dir) {
            struct dirent* ent;
            while ((ent = readdir(dir)) != nullptr) {
                if (ent->d_name[0] == '.') continue;
                std::string name(ent->d_name);
                if (name.find("gpu") == std::string::npos &&
                    name.find("kgsl") == std::string::npos &&
                    name.find("mali") == std::string::npos) {
                    continue;
                }
                std::string base = std::string("/sys/class/devfreq/") + name;
                if (snap.clockMhz == 0 && read_first_line((base + "/cur_freq").c_str(), buf, sizeof(buf))) {
                    long long hz = strtoll(buf, nullptr, 10);
                    if (hz > 1000000LL) snap.clockMhz = static_cast<int>(hz / 1000000LL);
                }
                if (snap.maxClockMhz == 0 && read_first_line((base + "/max_freq").c_str(), buf, sizeof(buf))) {
                    long long hz = strtoll(buf, nullptr, 10);
                    if (hz > 1000000LL) snap.maxClockMhz = static_cast<int>(hz / 1000000LL);
                }
                if (snap.busyPercent < 0 && read_first_line((base + "/load").c_str(), buf, sizeof(buf))) {
                    int pct = atoi(buf);
                    if (pct >= 0 && pct <= 100) snap.busyPercent = pct;
                }
                break;
            }
            closedir(dir);
        }
    }

    if (snap.busyPercent < 0 && read_first_line("/sys/class/misc/mali0/device/utilization", buf, sizeof(buf))) {
        int pct = atoi(buf);
        if (pct >= 0 && pct <= 100) snap.busyPercent = pct;
    }
    return snap;
}

std::string probe_gpu_hardware_once() {
    static std::mutex probe_mutex;
    static std::string cached;
    std::lock_guard<std::mutex> lock(probe_mutex);
    if (!cached.empty()) return cached;

    std::string glRenderer = "GPU Padrão";
    std::string glVendor = "Android";
    std::string glVersion = "OpenGL ES";
    int maxTex = 4096;

    // 1. Real EGL + GLESv2 hardware probe
    EGLDisplay display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (display != EGL_NO_DISPLAY) {
        EGLint major = 0, minor = 0;
        if (eglInitialize(display, &major, &minor)) {
            const EGLint cfgAttr[] = {
                EGL_SURFACE_TYPE, EGL_PBUFFER_BIT,
                EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                EGL_RED_SIZE, 8,
                EGL_GREEN_SIZE, 8,
                EGL_BLUE_SIZE, 8,
                EGL_ALPHA_SIZE, 8,
                EGL_NONE
            };
            EGLConfig cfg = nullptr;
            EGLint numCfg = 0;
            if (eglChooseConfig(display, cfgAttr, &cfg, 1, &numCfg) && numCfg > 0 && cfg != nullptr) {
                const EGLint ctxAttr[] = { EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE };
                EGLContext ctx = eglCreateContext(display, cfg, EGL_NO_CONTEXT, ctxAttr);
                if (ctx != EGL_NO_CONTEXT) {
                    const EGLint surfAttr[] = { EGL_WIDTH, 1, EGL_HEIGHT, 1, EGL_NONE };
                    EGLSurface surf = eglCreatePbufferSurface(display, cfg, surfAttr);
                    if (surf != EGL_NO_SURFACE) {
                        if (eglMakeCurrent(display, surf, surf, ctx)) {
                            const char* r = reinterpret_cast<const char*>(glGetString(GL_RENDERER));
                            const char* v = reinterpret_cast<const char*>(glGetString(GL_VENDOR));
                            const char* ver = reinterpret_cast<const char*>(glGetString(GL_VERSION));
                            GLint mt = 0;
                            glGetIntegerv(GL_MAX_TEXTURE_SIZE, &mt);
                            if (r && r[0]) glRenderer = r;
                            if (v && v[0]) glVendor = v;
                            if (ver && ver[0]) glVersion = ver;
                            if (mt > 0) maxTex = mt;
                            eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
                        }
                        eglDestroySurface(display, surf);
                    }
                    eglDestroyContext(display, ctx);
                }
            }
            eglTerminate(display);
        }
    }

    // 2. Dynamic Vulkan probe via libvulkan.so
    bool vulkanReady = false;
    uint32_t vkMajor = 0, vkMinor = 0;
    std::string vkDeviceName;
    void* vkLib = dlopen("libvulkan.so", RTLD_NOW | RTLD_LOCAL);
    if (vkLib) {
        using PFN_vkGetInstanceProcAddr = PFN_vkVoidFunction (*)(VkInstance, const char*);
        auto pGetProc = reinterpret_cast<PFN_vkGetInstanceProcAddr>(dlsym(vkLib, "vkGetInstanceProcAddr"));
        if (pGetProc) {
            using PFN_vkEnumVer = VkResult (*)(uint32_t*);
            using PFN_vkCreateInst = VkResult (*)(const VkInstanceCreateInfo*, const void*, VkInstance*);
            using PFN_vkDestroyInst = void (*)(VkInstance, const void*);
            using PFN_vkEnumPhys = VkResult (*)(VkInstance, uint32_t*, VkPhysicalDevice*);
            using PFN_vkGetPhysProps = void (*)(VkPhysicalDevice, VkPhysicalDeviceProperties*);

            auto pEnumVer = reinterpret_cast<PFN_vkEnumVer>(pGetProc(nullptr, "vkEnumerateInstanceVersion"));
            uint32_t instVer = (1U << 22);
            if (pEnumVer) pEnumVer(&instVer);

            auto pCreate = reinterpret_cast<PFN_vkCreateInst>(pGetProc(nullptr, "vkCreateInstance"));
            if (pCreate) {
                VkApplicationInfo appInfo{};
                appInfo.sType = 0; // VK_STRUCTURE_TYPE_APPLICATION_INFO
                appInfo.pApplicationName = "NexoraGraphicsEngine";
                appInfo.pEngineName = "NexoraGfx";
                appInfo.apiVersion = instVer;

                VkInstanceCreateInfo ci{};
                ci.sType = 1; // VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO
                ci.pApplicationInfo = &appInfo;

                VkInstance inst = nullptr;
                if (pCreate(&ci, nullptr, &inst) == 0 && inst != nullptr) {
                    auto pDestroy = reinterpret_cast<PFN_vkDestroyInst>(pGetProc(inst, "vkDestroyInstance"));
                    auto pEnumPhys = reinterpret_cast<PFN_vkEnumPhys>(pGetProc(inst, "vkEnumeratePhysicalDevices"));
                    auto pGetProps = reinterpret_cast<PFN_vkGetPhysProps>(pGetProc(inst, "vkGetPhysicalDeviceProperties"));
                    if (pEnumPhys && pGetProps) {
                        uint32_t devCount = 0;
                        if (pEnumPhys(inst, &devCount, nullptr) == 0 && devCount > 0) {
                            std::vector<VkPhysicalDevice> devs(devCount);
                            if (pEnumPhys(inst, &devCount, devs.data()) == 0 && devCount > 0) {
                                VkPhysicalDeviceProperties props{};
                                pGetProps(devs[0], &props);
                                vulkanReady = true;
                                vkMajor = (props.apiVersion >> 22) & 0x7FU;
                                vkMinor = (props.apiVersion >> 12) & 0x3FFU;
                                if (props.deviceName[0]) vkDeviceName = props.deviceName;
                            }
                        }
                    }
                    if (pDestroy) pDestroy(inst, nullptr);
                }
            }
        }
        dlclose(vkLib);
    }

    char outBuf[512];
    snprintf(
        outBuf,
        sizeof(outBuf),
        "GPU:%s|VENDOR:%s|GL:%s|MAXTEX:%d|VK:%d.%d|VKNAME:%s",
        glRenderer.c_str(),
        glVendor.c_str(),
        glVersion.c_str(),
        maxTex,
        vulkanReady ? vkMajor : 0,
        vulkanReady ? vkMinor : 0,
        vkDeviceName.empty() ? glRenderer.c_str() : vkDeviceName.c_str()
    );
    cached = outBuf;
    return cached;
}

int exec_sh_batch(const std::string& script) {
    int pipefd[2];
    if (pipe(pipefd) != 0) return -1;

    pid_t pid = fork();
    if (pid < 0) {
        close(pipefd[0]);
        close(pipefd[1]);
        return -1;
    }

    if (pid == 0) {
        close(pipefd[1]);
        dup2(pipefd[0], STDIN_FILENO);
        close(pipefd[0]);
        int devnull = open("/dev/null", O_RDWR);
        if (devnull >= 0) {
            dup2(devnull, STDOUT_FILENO);
            dup2(devnull, STDERR_FILENO);
            close(devnull);
        }
        const char* argv[] = {"/system/bin/sh", "-s", nullptr};
        execv("/system/bin/sh", const_cast<char* const*>(argv));
        _exit(127);
    }

    close(pipefd[0]);
    const char* data = script.data();
    size_t remaining = script.size();
    while (remaining > 0) {
        ssize_t written = write(pipefd[1], data, remaining);
        if (written <= 0) {
            if (errno == EINTR) continue;
            break;
        }
        data += written;
        remaining -= static_cast<size_t>(written);
    }
    close(pipefd[1]);

    int status = 0;
    while (waitpid(pid, &status, 0) < 0 && errno == EINTR) {}
    return WIFEXITED(status) ? WEXITSTATUS(status) : -1;
}

void try_sysfs_gpu_boost(bool enableBoost) {
    // Opportunistic direct kernel GPU boost when UID has sysfs access (fails gracefully on UID 2000).
    if (enableBoost) {
        write_sysfs_str("/sys/class/kgsl/kgsl-3d0/force_clk_on", "1");
        write_sysfs_str("/sys/class/kgsl/kgsl-3d0/force_bus_on", "1");
        write_sysfs_str("/sys/class/kgsl/kgsl-3d0/force_rail_on", "1");
        write_sysfs_str("/sys/class/kgsl/kgsl-3d0/thermal_pwrlevel", "0");
    } else {
        write_sysfs_str("/sys/class/kgsl/kgsl-3d0/force_clk_on", "0");
        write_sysfs_str("/sys/class/kgsl/kgsl-3d0/force_bus_on", "0");
        write_sysfs_str("/sys/class/kgsl/kgsl-3d0/force_rail_on", "0");
    }
}

// ANGLE's package, driver, and feature lists share the same indices.
std::string build_angle_script(const std::string& pkg, bool enabled, bool pixel = false) {
    if (pkg.empty()) return {};
    std::string s = "target=" + pkg + "\n";
    s += std::string("driver=") + (enabled ? "angle" : "") + "\n";
    s += std::string("filters=") + (pixel
        ? "forceNearestFiltering:forceNearestMipFiltering:forceTextureLodOffset4:disableAnisotropicFiltering"
        : "") + "\n";
    s += R"SH(
pkgs=$(settings get global angle_gl_driver_selection_pkgs)
drivers=$(settings get global angle_gl_driver_selection_values)
features=$(settings get global angle_egl_features)
[ "$pkgs" = null ] && pkgs=
[ "$drivers" = null ] && drivers=
[ "$features" = null ] && features=
out_pkgs= out_drivers= out_features= sep=
pkgs="$pkgs," drivers="$drivers," features="$features,"
while [ -n "$pkgs" ]; do
    item=${pkgs%%,*}
    value=${drivers%%,*}
    flags=${features%%,*}
    pkgs=${pkgs#*,}
    drivers=${drivers#*,}
    features=${features#*,}
    [ -z "$item" ] && continue
    [ "$item" = "$target" ] && continue
    out_pkgs="$out_pkgs$sep$item"
    out_drivers="$out_drivers$sep$value"
    out_features="$out_features$sep$flags"
    sep=,
done
if [ -n "$driver" ]; then
    out_pkgs="$out_pkgs$sep$target"
    out_drivers="$out_drivers$sep$driver"
    out_features="$out_features$sep$filters"
fi
if [ -n "$out_pkgs" ]; then
    settings put global angle_gl_driver_selection_values "$out_drivers"
    settings put global angle_egl_features "$out_features"
    settings put global angle_gl_driver_selection_pkgs "$out_pkgs"
else
    settings delete global angle_gl_driver_selection_pkgs
    settings delete global angle_gl_driver_selection_values
    settings delete global angle_egl_features
fi
)SH";
    return s;
}

std::string build_full_apply_script(const GraphicsMotorConfig& cfg) {
    std::string pkg = sanitize_pkg(cfg.packageName);
    std::string drv = sanitize_upper_ident(cfg.driverMode, "DEFAULT");
    std::string cMode = sanitize_upper_ident(cfg.colorMode, "NATURAL");

    float safeScale = clampf_val(cfg.downscaleFactor, 0.30f, 1.0f);
    if (safeScale >= 0.99f) {
        safeScale = 1.0f;
    }
    float effectiveLod = clampf_val(cfg.textureLodBias, -2.0f, 4.0f);
    if (cfg.forceGpu && fabsf(effectiveLod) < 0.05f && safeScale < 0.99f) {
        effectiveLod = (safeScale <= 0.45f) ? 4.0f
            : (safeScale <= 0.60f) ? 3.0f
            : (safeScale <= 0.75f) ? 2.0f : 1.0f;
    }
    if (cfg.steppedDistance && effectiveLod > 0.05f) {
        effectiveLod = clampf_val(effectiveLod + 0.5f, -2.0f, 4.0f);
    }

    char scaleStr[16];
    snprintf(scaleStr, sizeof(scaleStr), "%.2f", safeScale);
    char lodStr[16];
    snprintf(lodStr, sizeof(lodStr), "%.1f", effectiveLod);
    char satStr[16];
    snprintf(satStr, sizeof(satStr), "%.2f", clampf_val(cfg.colorSaturation, 0.5f, 2.0f));

    const char* modeArg = (cfg.gameModeCode == 2) ? "performance"
        : (cfg.gameModeCode == 3 ? "battery" : "standard");

    std::string s;
    s.reserve(2048);

    const bool pixelProfile = cfg.presetKey == "ULTRA_BAIXO" && drv == "ANGLE_VULKAN" &&
                              fabsf(safeScale - 0.70f) < 0.005f && effectiveLod >= 4.0f;
    if (!pkg.empty() && pixelProfile) {
        s += "cmd game set --downscale 0.7 --fps " + std::to_string(cfg.fpsLimit) + " " + pkg +
             " && cmd game mode custom " + pkg + "\n";
    } else if (!pkg.empty()) {
        s += "cmd game mode ";
        s += modeArg;
        s += " ";
        s += pkg;
        s += "\n";

        if (safeScale >= 0.99f) {
            s += "cmd game downscale disable ";
            s += pkg;
            s += "\n";
        } else {
            s += "cmd game downscale ";
            s += scaleStr;
            s += " ";
            s += pkg;
            s += "\n";
        }

        if (cfg.fpsLimit > 0 || safeScale < 0.99f) {
            char setCmd[192];
            if (cfg.fpsLimit > 0 && safeScale < 0.99f) {
                snprintf(setCmd, sizeof(setCmd), "cmd game set --mode %d --downscale %s --fps %d %s\n",
                         cfg.gameModeCode, scaleStr, cfg.fpsLimit, pkg.c_str());
            } else if (safeScale < 0.99f) {
                snprintf(setCmd, sizeof(setCmd), "cmd game set --mode %d --downscale %s %s\n",
                         cfg.gameModeCode, scaleStr, pkg.c_str());
            } else {
                snprintf(setCmd, sizeof(setCmd), "cmd game set --mode %d --downscale disable --fps %d %s\n",
                         cfg.gameModeCode, cfg.fpsLimit, pkg.c_str());
            }
            s += setCmd;
        }

        std::string overlayVal = "mode=" + std::to_string(cfg.gameModeCode);
        if (safeScale < 0.99f) {
            overlayVal += ",downscaleFactor=";
            overlayVal += scaleStr;
        }
        if (cfg.fpsLimit > 0) {
            overlayVal += ",fps=" + std::to_string(cfg.fpsLimit);
        }
        if (drv == "ANGLE_VULKAN" || cfg.forceGpu) {
            overlayVal += ",useAngle=true";
        }
        overlayVal += ",loadingBoost=5000";
        s += "cmd device_config put game_overlay ";
        s += pkg;
        s += " ";
        s += overlayVal;
        s += "\n";
    }

    // Driver & HWUI pipeline selection
    const char* hwuiRenderer = "skiagl";
    if (drv == "ANGLE_VULKAN" || (cfg.forceGpu && drv == "DEFAULT")) {
        if (!pkg.empty()) {
            s += "settings put global game_driver_opt_in_apps " + pkg + "\n";
            s += "settings put global updatable_driver_production_opt_in_apps " + pkg + "\n";
            s += build_angle_script(pkg, true, pixelProfile);
        }
        hwuiRenderer = "skiavk";
    } else if (drv == "GAME_DRIVER") {
        if (!pkg.empty()) {
            s += "settings put global game_driver_opt_in_apps " + pkg + "\n";
            s += "settings put global updatable_driver_production_opt_in_apps " + pkg + "\n";
        }
        s += build_angle_script(pkg, false);
        hwuiRenderer = "skiagl";
    } else if (drv == "SKIAVK") {
        s += build_angle_script(pkg, false);
        hwuiRenderer = "skiavk";
    } else {
        s += build_angle_script(pkg, false);
        s += "settings delete global game_driver_opt_in_apps\n";
        s += "settings delete global updatable_driver_production_opt_in_apps\n";
        hwuiRenderer = "skiagl";
    }

    s += "setprop debug.hwui.renderer ";
    s += hwuiRenderer;
    s += "\n";
    s += "setprop debug.egl.hw 1\n";
    s += "setprop debug.sf.hw 1\n";
    s += std::string("setprop debug.egl.lod_bias ") + lodStr + "\n";
    s += std::string("setprop persist.vendor.qti.debug.lod_bias ") + lodStr + "\n";
    s += std::string("setprop debug.egl.force_msaa ") + (cfg.msaa4x ? "1" : "0") + "\n";
    s += std::string("setprop debug.egl.samples ") + (cfg.msaa4x ? "4" : "0") + "\n";
    s += std::string("setprop debug.hwui.disable_vsync ") + (cfg.disableVsync ? "true" : "false") + "\n";
    s += std::string("setprop debug.egl.swapinterval ") + (cfg.disableVsync ? "0" : "1") + "\n";
    s += std::string("setprop vendor.debug.egl.swapinterval ") + (cfg.disableVsync ? "0" : "1") + "\n";
    s += std::string("setprop debug.sf.latch_unsignaled ") + (cfg.disableVsync ? "1" : "0") + "\n";
    s += std::string("setprop debug.sf.disable_backpressure ") + (cfg.disableVsync ? "1" : "0") + "\n";
    s += std::string("setprop debug.performance.tuning ") + ((cfg.gameModeCode == 2) ? "1" : "0") + "\n";
    s += std::string("setprop debug.gr.numframebuffers ") + (cfg.disableVsync ? "2" : "3") + "\n";
    s += std::string("setprop debug.hwui.use_buffer_age ") + (cfg.crispPixels ? "false" : "true") + "\n";

    s += std::string("service call SurfaceFlinger 1022 f ") + satStr + "\n";
    const char* colorCode = (cMode == "VIVID") ? "1" : ((cMode == "HIGH_CONTRAST") ? "2" : "0");
    s += std::string("settings put system display_color_mode ") + colorCode + "\n";
    return s;
}

std::string build_drift_repair_script(const GraphicsMotorConfig& cfg) {
    std::string drv = sanitize_upper_ident(cfg.driverMode, "DEFAULT");
    float effectiveLod = clampf_val(cfg.textureLodBias, -2.0f, 4.0f);
    if (cfg.forceGpu && fabsf(effectiveLod) < 0.05f && cfg.downscaleFactor < 0.99f) {
        effectiveLod = (cfg.downscaleFactor <= 0.45f) ? 4.0f
            : (cfg.downscaleFactor <= 0.60f) ? 3.0f
            : (cfg.downscaleFactor <= 0.75f) ? 2.0f : 1.0f;
    }
    char lodStr[16];
    snprintf(lodStr, sizeof(lodStr), "%.1f", effectiveLod);

    const char* expectedRenderer =
        (drv == "ANGLE_VULKAN" || drv == "SKIAVK" || (cfg.forceGpu && drv == "DEFAULT")) ? "skiavk" : "skiagl";
    const char* expectedSwap = cfg.disableVsync ? "0" : "1";
    const char* expectedVsync = cfg.disableVsync ? "true" : "false";
    const char* expectedMsaa = cfg.msaa4x ? "1" : "0";
    const char* expectedPerf = (cfg.gameModeCode == 2) ? "1" : "0";

    std::string s;
    if (read_sys_prop("debug.hwui.renderer") != expectedRenderer) {
        s += std::string("setprop debug.hwui.renderer ") + expectedRenderer + "\n";
    }
    if (read_sys_prop("debug.egl.lod_bias") != lodStr) {
        s += std::string("setprop debug.egl.lod_bias ") + lodStr + "\n";
        s += std::string("setprop persist.vendor.qti.debug.lod_bias ") + lodStr + "\n";
    }
    if (read_sys_prop("debug.egl.swapinterval") != expectedSwap) {
        s += std::string("setprop debug.egl.swapinterval ") + expectedSwap + "\n";
        s += std::string("setprop vendor.debug.egl.swapinterval ") + expectedSwap + "\n";
    }
    if (read_sys_prop("debug.hwui.disable_vsync") != expectedVsync) {
        s += std::string("setprop debug.hwui.disable_vsync ") + expectedVsync + "\n";
    }
    if (read_sys_prop("debug.egl.force_msaa") != expectedMsaa) {
        s += std::string("setprop debug.egl.force_msaa ") + expectedMsaa + "\n";
    }
    if (read_sys_prop("debug.performance.tuning") != expectedPerf) {
        s += std::string("setprop debug.performance.tuning ") + expectedPerf + "\n";
    }
    return s;
}

std::string build_restore_script(const std::string& pkgRaw) {
    std::string pkg = sanitize_pkg(pkgRaw);
    std::string s;
    if (!pkg.empty()) {
        s += "cmd game set --downscale disable --fps 0 " + pkg + "\n";
        s += "cmd game mode standard " + pkg + "\n";
        s += "cmd game downscale disable " + pkg + "\n";
        s += "cmd game set --mode 1 --downscale disable " + pkg + "\n";
        s += "cmd device_config delete game_overlay " + pkg + "\n";
    }
    s += build_angle_script(pkg, false);
    s += "settings delete global game_driver_opt_in_apps\n";
    s += "settings delete global updatable_driver_production_opt_in_apps\n";
    s += "setprop debug.hwui.renderer skiagl\n";
    s += "setprop debug.egl.lod_bias 0\n";
    s += "setprop persist.vendor.qti.debug.lod_bias 0\n";
    s += "setprop debug.egl.force_msaa 0\n";
    s += "setprop debug.egl.samples 0\n";
    s += "setprop debug.hwui.disable_vsync false\n";
    s += "setprop debug.hwui.use_buffer_age true\n";
    s += "setprop debug.gr.numframebuffers 3\n";
    s += "setprop debug.egl.swapinterval 1\n";
    s += "setprop vendor.debug.egl.swapinterval 1\n";
    s += "setprop debug.sf.latch_unsignaled 0\n";
    s += "setprop debug.sf.disable_backpressure 0\n";
    s += "setprop debug.performance.tuning 0\n";
    s += "service call SurfaceFlinger 1022 f 1.0\n";
    s += "settings put system display_color_mode 0\n";
    return s;
}

std::mutex g_cfg_mutex;
GraphicsMotorConfig g_cfg;
uint64_t g_cfg_generation = 0;

std::mutex g_lifecycle_mutex;
pthread_mutex_t g_wake_mutex = PTHREAD_MUTEX_INITIALIZER;
pthread_cond_t g_wake_cond = PTHREAD_COND_INITIALIZER;
pthread_t g_worker_thread{};
bool g_thread_active = false;
std::atomic<bool> g_running{false};
std::atomic<int> g_gpu_clock_mhz{0};
std::atomic<int> g_gpu_busy_pct{-1};
std::atomic<int64_t> g_relock_count{0};
std::atomic<int64_t> g_apply_count{0};

std::mutex g_status_mutex;
std::string g_status_text = "Parado";

void set_status_text(const std::string& txt) {
    std::lock_guard<std::mutex> lock(g_status_mutex);
    g_status_text = txt;
}

std::string get_status_text() {
    std::lock_guard<std::mutex> lock(g_status_mutex);
    return g_status_text;
}

void wake_worker() {
    pthread_mutex_lock(&g_wake_mutex);
    pthread_cond_signal(&g_wake_cond);
    pthread_mutex_unlock(&g_wake_mutex);
}

void* graphics_worker_main(void* /*arg*/) {
    LOGI("Nexora native graphics watchdog thread started");
    uint64_t appliedGen = 0;

    while (g_running.load(std::memory_order_acquire)) {
        GraphicsMotorConfig localCfg;
        uint64_t localGen = 0;
        {
            std::lock_guard<std::mutex> lock(g_cfg_mutex);
            localCfg = g_cfg;
            localGen = g_cfg_generation;
        }

        if (localGen != appliedGen) {
            std::string script = build_full_apply_script(localCfg);
            exec_sh_batch(script);
            try_sysfs_gpu_boost(localCfg.gameModeCode == 2 || localCfg.forceGpu);
            appliedGen = localGen;
            g_apply_count.fetch_add(1, std::memory_order_relaxed);
        } else {
            // Fast in-memory property verification; only calls sh if OEM/thermal reset our properties
            std::string repair = build_drift_repair_script(localCfg);
            if (!repair.empty()) {
                exec_sh_batch(repair);
                g_relock_count.fetch_add(1, std::memory_order_relaxed);
            }
        }

        GpuTelemetrySnapshot tel = read_live_gpu_telemetry();
        g_gpu_clock_mhz.store(tel.clockMhz, std::memory_order_relaxed);
        g_gpu_busy_pct.store(tel.busyPercent, std::memory_order_relaxed);

        char stBuf[256];
        int scalePct = static_cast<int>(roundf(clampf_val(localCfg.downscaleFactor, 0.30f, 1.0f) * 100.0f));
        if (tel.clockMhz > 0 && tel.busyPercent >= 0) {
            snprintf(stBuf, sizeof(stBuf),
                     "ATIVO:%s · %d%% · LOD %+.1f · %dMHz (%d%%)",
                     localCfg.driverMode.c_str(), scalePct, localCfg.textureLodBias,
                     tel.clockMhz, tel.busyPercent);
        } else {
            snprintf(stBuf, sizeof(stBuf),
                     "ATIVO:%s · %d%% · LOD %+.1f",
                     localCfg.driverMode.c_str(), scalePct, localCfg.textureLodBias);
        }
        set_status_text(stBuf);

        struct timespec ts{};
        clock_gettime(CLOCK_REALTIME, &ts);
        ts.tv_sec += 1;
        ts.tv_nsec += 800000000L; // 1.8s cycle
        if (ts.tv_nsec >= 1000000000L) {
            ts.tv_sec += 1;
            ts.tv_nsec -= 1000000000L;
        }

        pthread_mutex_lock(&g_wake_mutex);
        if (g_running.load(std::memory_order_acquire)) {
            pthread_cond_timedwait(&g_wake_cond, &g_wake_mutex, &ts);
        }
        pthread_mutex_unlock(&g_wake_mutex);
    }

    LOGI("Nexora native graphics watchdog thread exited");
    return nullptr;
}

std::string stop_graphics_motor_internal(bool restoreSystem) {
    std::string pkgCopy;
    {
        std::lock_guard<std::mutex> lock(g_cfg_mutex);
        pkgCopy = g_cfg.packageName;
    }

    {
        std::lock_guard<std::mutex> llock(g_lifecycle_mutex);
        if (g_running.exchange(false)) {
            wake_worker();
        }
        if (g_thread_active) {
            pthread_join(g_worker_thread, nullptr);
            g_thread_active = false;
        }
    }

    if (restoreSystem) {
        try_sysfs_gpu_boost(false);
        exec_sh_batch(build_restore_script(pkgCopy));
    }

    g_gpu_clock_mhz.store(0, std::memory_order_relaxed);
    g_gpu_busy_pct.store(-1, std::memory_order_relaxed);
    set_status_text("Parado");
    return restoreSystem ? "RESTAURADO" : "PARADO";
}

std::string start_or_update_graphics_motor_internal(const GraphicsMotorConfig& nextCfg) {
    {
        std::lock_guard<std::mutex> lock(g_cfg_mutex);
        g_cfg = nextCfg;
        g_cfg_generation++;
    }

    // Apply immediately on caller thread so UI gets deterministic instant result
    exec_sh_batch(build_full_apply_script(nextCfg));
    try_sysfs_gpu_boost(nextCfg.gameModeCode == 2 || nextCfg.forceGpu);
    g_apply_count.fetch_add(1, std::memory_order_relaxed);

    GpuTelemetrySnapshot tel = read_live_gpu_telemetry();
    g_gpu_clock_mhz.store(tel.clockMhz, std::memory_order_relaxed);
    g_gpu_busy_pct.store(tel.busyPercent, std::memory_order_relaxed);

    {
        std::lock_guard<std::mutex> llock(g_lifecycle_mutex);
        if (!g_running.load(std::memory_order_acquire)) {
            g_running.store(true, std::memory_order_release);
            if (pthread_create(&g_worker_thread, nullptr, graphics_worker_main, nullptr) == 0) {
                g_thread_active = true;
            } else {
                g_running.store(false, std::memory_order_release);
                g_thread_active = false;
            }
        } else {
            wake_worker();
        }
    }

    int scalePct = static_cast<int>(roundf(clampf_val(nextCfg.downscaleFactor, 0.30f, 1.0f) * 100.0f));
    char resBuf[256];
    if (tel.clockMhz > 0 && tel.busyPercent >= 0) {
        snprintf(resBuf, sizeof(resBuf),
                 "ATIVO:%s · %d%% · LOD %+.1f · %dMHz (%d%%)",
                 nextCfg.driverMode.c_str(), scalePct, nextCfg.textureLodBias,
                 tel.clockMhz, tel.busyPercent);
    } else {
        snprintf(resBuf, sizeof(resBuf),
                 "ATIVO:%s · %d%% · LOD %+.1f",
                 nextCfg.driverMode.c_str(), scalePct, nextCfg.textureLodBias);
    }
    set_status_text(resBuf);
    return std::string(resBuf);
}

std::string jstring_to_std(JNIEnv* env, jstring jstr) {
    if (!jstr) return "";
    const char* chars = env->GetStringUTFChars(jstr, nullptr);
    if (!chars) return "";
    std::string out(chars);
    env->ReleaseStringUTFChars(jstr, chars);
    return out;
}

} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_example_shizuku_NexoraGraphicsMotorBridge_nativeApplyGraphicsMotor(
    JNIEnv* env,
    jobject /* thiz */,
    jstring packageName,
    jstring presetKey,
    jint fpsLimit,
    jfloat downscaleFactor,
    jint gameModeCode,
    jboolean msaa4x,
    jfloat colorSaturation,
    jstring colorMode,
    jfloat textureLodBias,
    jstring driverMode,
    jboolean disableVsync,
    jboolean crispPixels,
    jboolean steppedDistance,
    jboolean forceGpu,
    jboolean preserveSensiAndHud
) {
    GraphicsMotorConfig cfg;
    cfg.packageName = sanitize_pkg(jstring_to_std(env, packageName));
    cfg.presetKey = sanitize_upper_ident(jstring_to_std(env, presetKey), "EQUILIBRADO");
    cfg.fpsLimit = std::max(0, static_cast<int>(fpsLimit));
    cfg.downscaleFactor = clampf_val(downscaleFactor, 0.30f, 1.0f);
    cfg.gameModeCode = std::max(1, std::min(3, static_cast<int>(gameModeCode)));
    cfg.msaa4x = (msaa4x == JNI_TRUE);
    cfg.colorSaturation = clampf_val(colorSaturation, 0.5f, 2.0f);
    cfg.colorMode = sanitize_upper_ident(jstring_to_std(env, colorMode), "NATURAL");
    cfg.textureLodBias = clampf_val(textureLodBias, -2.0f, 4.0f);
    cfg.driverMode = sanitize_upper_ident(jstring_to_std(env, driverMode), "DEFAULT");
    cfg.disableVsync = (disableVsync == JNI_TRUE);
    cfg.crispPixels = (crispPixels == JNI_TRUE);
    cfg.steppedDistance = (steppedDistance == JNI_TRUE);
    cfg.forceGpu = (forceGpu == JNI_TRUE);
    cfg.preserveSensiAndHud = (preserveSensiAndHud == JNI_TRUE);

    const bool isDefaultIdle =
        cfg.presetKey == "EQUILIBRADO" &&
        cfg.downscaleFactor >= 0.99f &&
        fabsf(cfg.textureLodBias) < 0.05f &&
        cfg.driverMode == "DEFAULT" &&
        !cfg.disableVsync &&
        !cfg.msaa4x &&
        !cfg.forceGpu &&
        cfg.fpsLimit == 0 &&
        fabsf(cfg.colorSaturation - 1.0f) < 0.05f &&
        cfg.colorMode == "NATURAL";

    if (isDefaultIdle) {
        std::string stopped = stop_graphics_motor_internal(true);
        return env->NewStringUTF(("STANDBY:" + stopped).c_str());
    }

    std::string res = start_or_update_graphics_motor_internal(cfg);
    return env->NewStringUTF(res.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_example_shizuku_NexoraGraphicsMotorBridge_nativeStopGraphicsMotor(
    JNIEnv* env,
    jobject /* thiz */,
    jboolean restoreSystem
) {
    std::string res = stop_graphics_motor_internal(restoreSystem == JNI_TRUE);
    return env->NewStringUTF(res.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_example_shizuku_NexoraGraphicsMotorBridge_nativeGetGraphicsStatus(
    JNIEnv* env,
    jobject /* thiz */
) {
    std::string st = get_status_text();
    char buf[320];
    snprintf(
        buf,
        sizeof(buf),
        "%s|applies=%lld|relocks=%lld|clk=%d|busy=%d",
        st.c_str(),
        static_cast<long long>(g_apply_count.load(std::memory_order_relaxed)),
        static_cast<long long>(g_relock_count.load(std::memory_order_relaxed)),
        g_gpu_clock_mhz.load(std::memory_order_relaxed),
        g_gpu_busy_pct.load(std::memory_order_relaxed)
    );
    return env->NewStringUTF(buf);
}

JNIEXPORT jstring JNICALL
Java_com_example_shizuku_NexoraGraphicsMotorBridge_nativeInspectGpuHardware(
    JNIEnv* env,
    jobject /* thiz */
) {
    std::string hw = probe_gpu_hardware_once();
    GpuTelemetrySnapshot tel = read_live_gpu_telemetry();
    char buf[600];
    snprintf(
        buf,
        sizeof(buf),
        "%s|CLK:%d|MAXCLK:%d|BUSY:%d",
        hw.c_str(),
        tel.clockMhz,
        tel.maxClockMhz,
        tel.busyPercent
    );
    return env->NewStringUTF(buf);
}

JNIEXPORT jboolean JNICALL
Java_com_example_shizuku_NexoraGraphicsMotorBridge_nativeIsGraphicsRunning(
    JNIEnv* /* env */,
    jobject /* thiz */
) {
    return g_running.load(std::memory_order_acquire) ? JNI_TRUE : JNI_FALSE;
}

} // extern "C"
