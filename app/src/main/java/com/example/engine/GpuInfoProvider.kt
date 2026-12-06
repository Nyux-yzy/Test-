package com.example.engine

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.egl.EGLSurface
import javax.microedition.khronos.opengles.GL10

data class GpuHardwareInfo(
    val renderer: String = "GPU Integrada",
    val vendor: String = Build.MANUFACTURER,
    val glVersion: String = "OpenGL ES",
    val vulkanSupported: Boolean = false,
    val maxTextureSize: Int = 4096,
    val socName: String = Build.HARDWARE,
    val activeBackend: String = "Padrão"
)

object GpuInfoProvider {

    @Volatile
    private var cachedInfo: GpuHardwareInfo? = null

    suspend fun inspect(context: Context): GpuHardwareInfo {
        cachedInfo?.let { return it }
        return withContext(Dispatchers.Default) {
            val pm = context.packageManager
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val glEsStr = am?.deviceConfigurationInfo?.glEsVersion ?: "3.0"
            val vulkanSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL) ||
                    pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION)
            } else {
                false
            }
            val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN } ?: Build.HARDWARE
            } else {
                Build.HARDWARE
            }

            val eglData = queryEglInfo()
            val rendererProp = readProp("ro.hardware.egl")
                .ifBlank { readProp("ro.board.platform") }
                .ifBlank { Build.HARDWARE }

            val info = GpuHardwareInfo(
                renderer = eglData?.renderer?.ifBlank { null } ?: rendererProp,
                vendor = eglData?.vendor?.ifBlank { null } ?: Build.MANUFACTURER,
                glVersion = eglData?.version?.ifBlank { null } ?: "OpenGL ES $glEsStr",
                vulkanSupported = vulkanSupported,
                maxTextureSize = eglData?.maxTextureSize?.takeIf { it > 0 } ?: 4096,
                socName = soc,
                activeBackend = readProp("debug.hwui.renderer").ifBlank { if (vulkanSupported) "Skia / Vulkan" else "SkiaGL" }
            )
            cachedInfo = info
            info
        }
    }

    private data class EglSnapshot(
        val renderer: String,
        val vendor: String,
        val version: String,
        val maxTextureSize: Int
    )

    private fun queryEglInfo(): EglSnapshot? {
        return runCatching {
            val egl = EGLContext.getEGL() as? EGL10 ?: return null
            val display: EGLDisplay = egl.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY)
            if (display == EGL10.EGL_NO_DISPLAY) return null
            val version = IntArray(2)
            if (!egl.eglInitialize(display, version)) return null

            val configSpec = intArrayOf(
                EGL10.EGL_SURFACE_TYPE, EGL10.EGL_PBUFFER_BIT,
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_ALPHA_SIZE, 8,
                EGL10.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfig = IntArray(1)
            if (!egl.eglChooseConfig(display, configSpec, configs, 1, numConfig) || numConfig[0] <= 0) {
                egl.eglTerminate(display)
                return null
            }
            val config = configs[0] ?: run {
                egl.eglTerminate(display)
                return null
            }
            val attribList = intArrayOf(0x3098 /* EGL_CONTEXT_CLIENT_VERSION */, 2, EGL10.EGL_NONE)
            val ctx: EGLContext = egl.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT, attribList)
            if (ctx == EGL10.EGL_NO_CONTEXT) {
                egl.eglTerminate(display)
                return null
            }
            val surfaceAttr = intArrayOf(EGL10.EGL_WIDTH, 1, EGL10.EGL_HEIGHT, 1, EGL10.EGL_NONE)
            val surface: EGLSurface = egl.eglCreatePbufferSurface(display, config, surfaceAttr)
            if (surface == EGL10.EGL_NO_SURFACE) {
                egl.eglDestroyContext(display, ctx)
                egl.eglTerminate(display)
                return null
            }
            var snap: EglSnapshot? = null
            if (egl.eglMakeCurrent(display, surface, surface, ctx)) {
                val gl = ctx.gl as? GL10
                if (gl != null) {
                    val renderer = gl.glGetString(GL10.GL_RENDERER).orEmpty()
                    val vendor = gl.glGetString(GL10.GL_VENDOR).orEmpty()
                    val glVer = gl.glGetString(GL10.GL_VERSION).orEmpty()
                    val maxTex = IntArray(1)
                    gl.glGetIntegerv(GL10.GL_MAX_TEXTURE_SIZE, maxTex, 0)
                    snap = EglSnapshot(renderer, vendor, glVer, maxTex[0])
                }
                egl.eglMakeCurrent(display, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT)
            }
            egl.eglDestroySurface(display, surface)
            egl.eglDestroyContext(display, ctx)
            egl.eglTerminate(display)
            snap
        }.getOrNull()
    }

    private fun readProp(key: String): String {
        return runCatching {
            val sp = Class.forName("android.os.SystemProperties")
            val get = sp.getMethod("get", String::class.java, String::class.java)
            (get.invoke(null, key, "") as? String).orEmpty().trim()
        }.getOrDefault("")
    }
}
