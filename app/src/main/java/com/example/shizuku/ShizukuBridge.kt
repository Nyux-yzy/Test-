package com.example.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.IBinder
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

data class ShizukuStatus(
    val isShizukuInstalled: Boolean = false,
    val isBinderAlive: Boolean = false,
    val hasPermission: Boolean = false,
    val isServiceBound: Boolean = false,
    val uidLabel: String = "Não conectado",
    val installedPackageName: String? = null,
    val reducedGraphicsScale: Float = 1.0f,
    val isNativeMotorActive: Boolean = false,
    val nativeMotorStatus: String = "Parado",
    val isGraphicsMotorActive: Boolean = false,
    val nativeGraphicsMotorStatus: String = "Parado",
    val lastCommandResult: String? = null
) {
    val isReady: Boolean
        get() = isBinderAlive && hasPermission
}

object ShizukuBridge {
    private const val REQUEST_CODE_SHIZUKU = 2026
    private const val SHIZUKU_NEXT_PKG = "moe.shizuku.privileged.api"
    private const val SHIZUKU_LEGACY_PKG = "moe.shizuku.manager"
    private val SHIZUKU_PACKAGES = listOf(SHIZUKU_NEXT_PKG, SHIZUKU_LEGACY_PKG)
    const val SHIZUKU_NEXT_RELEASES_URL = "https://github.com/rushiranpise/Shizuku-Next/releases"

    private val _status = MutableStateFlow(ShizukuStatus())
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    @Volatile
    private var privilegedService: INexoraPrivilegedService? = null
    private var listenersRegistered = false
    private var appContext: Context? = null

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(BuildConfig.APPLICATION_ID, NexoraPrivilegedService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("nexora_shizuku")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
            .tag("nexora_priv_service")
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder != null && binder.isBinderAlive) {
                privilegedService = INexoraPrivilegedService.Stub.asInterface(binder)
                _status.update {
                    it.copy(
                        isServiceBound = true,
                        lastCommandResult = "Shizuku-Next conectado (${it.uidLabel})"
                    )
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            privilegedService = null
            _status.update {
                it.copy(
                    isServiceBound = false,
                    isNativeMotorActive = false,
                    nativeMotorStatus = "Parado",
                    isGraphicsMotorActive = false,
                    nativeGraphicsMotorStatus = "Parado"
                )
            }
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
        bindIfAuthorized()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        privilegedService = null
        _status.update {
            it.copy(
                isBinderAlive = false,
                isServiceBound = false,
                isNativeMotorActive = false,
                nativeMotorStatus = "Parado",
                isGraphicsMotorActive = false,
                nativeGraphicsMotorStatus = "Parado",
                uidLabel = "Shizuku-Next parado"
            )
        }
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                val granted = grantResult == PackageManager.PERMISSION_GRANTED
                refreshStatus()
                if (granted) {
                    bindIfAuthorized()
                }
            }
        }

    fun init(context: Context) {
        appContext = context.applicationContext
        if (!listenersRegistered) {
            listenersRegistered = true
            runCatching {
                Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
                Shizuku.addBinderDeadListener(binderDeadListener)
                Shizuku.addRequestPermissionResultListener(permissionResultListener)
            }
        }
        refreshStatus()
        bindIfAuthorized()
    }

    fun refreshStatus() {
        val ctx = appContext
        val detectedPkg = if (ctx != null) {
            SHIZUKU_PACKAGES.firstOrNull { pkg ->
                runCatching {
                    ctx.packageManager.getPackageInfo(pkg, 0)
                    true
                }.getOrDefault(false)
            }
        } else {
            null
        }
        val installed = detectedPkg != null

        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val granted = if (alive) {
            runCatching {
                !Shizuku.isPreV11() &&
                    Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        } else {
            false
        }
        val uidLabel = if (alive) {
            val uid = runCatching { Shizuku.getUid() }.getOrDefault(-1)
            when (uid) {
                0 -> "Root (UID 0)"
                2000 -> "ADB Shell (UID 2000)"
                else -> if (uid >= 0) "UID $uid" else "Ativo"
            }
        } else {
            "Shizuku-Next inativo"
        }

        _status.update {
            it.copy(
                isShizukuInstalled = installed,
                isBinderAlive = alive,
                hasPermission = granted,
                uidLabel = uidLabel,
                installedPackageName = detectedPkg
            )
        }
    }

    fun requestPermission() {
        refreshStatus()
        val alive = _status.value.isBinderAlive
        if (!alive) {
            _status.update {
                it.copy(lastCommandResult = "Abra o Shizuku-Next e inicie o serviço primeiro.")
            }
            return
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            bindIfAuthorized()
            return
        }
        val shouldShowRationale = runCatching { Shizuku.shouldShowRequestPermissionRationale() }.getOrDefault(false)
        if (shouldShowRationale) {
            _status.update {
                it.copy(lastCommandResult = "Autorize o acesso nas configurações do Shizuku-Next.")
            }
            appContext?.let { openShizukuApp(it) }
            return
        }
        runCatching {
            Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
        }.onFailure { err ->
            _status.update {
                it.copy(lastCommandResult = "Falha ao pedir permissão Shizuku-Next: ${err.message}")
            }
        }
    }

    fun openShizukuApp(context: Context): Boolean {
        val targetOrder = listOfNotNull(_status.value.installedPackageName) + SHIZUKU_PACKAGES
        for (pkg in targetOrder.distinct()) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val opened = runCatching {
                    context.startActivity(launchIntent)
                    true
                }.getOrDefault(false)
                if (opened) return true
            }
        }
        return false
    }

    fun openShizukuNextDownload(context: Context) {
        runCatching {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse(SHIZUKU_NEXT_RELEASES_URL)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun bindIfAuthorized() {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val granted = alive && runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        if (alive && granted && privilegedService == null) {
            runCatching {
                Shizuku.bindUserService(userServiceArgs, serviceConnection)
            }
        }
    }

    private suspend fun ensureServiceBound(): INexoraPrivilegedService? {
        privilegedService?.let { return it }
        bindIfAuthorized()
        repeat(15) {
            delay(100L)
            privilegedService?.let { return it }
        }
        return privilegedService
    }

    suspend fun applyHighSensitivity(
        sensiX: Float,
        sensiY: Float,
        touchBoost: Boolean
    ): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound()
        if (service == null) {
            val msg = "Autorize e conecte o Shizuku-Next primeiro."
            _status.update { it.copy(lastCommandResult = msg) }
            return@withContext msg
        }

        val result = runCatching {
            service.applyTouchSensitivity(sensiX, sensiY, touchBoost)
        }.getOrElse { "Erro Shizuku-Next: ${it.message}" }

        _status.update {
            it.copy(lastCommandResult = result)
        }
        result
    }

    suspend fun applyDragCurve(
        sensiX: Float,
        sensiY: Float,
        dragEnabled: Boolean,
        dragIntensity: Float,
        touchBoost: Boolean
    ): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound()
        if (service == null) {
            val msg = "Autorize e conecte o Shizuku-Next primeiro."
            _status.update { it.copy(lastCommandResult = msg) }
            return@withContext msg
        }

        val result = runCatching {
            service.applyDragCurve(sensiX, sensiY, dragEnabled, dragIntensity, touchBoost)
        }.getOrElse { "Erro Shizuku-Next: ${it.message}" }

        _status.update {
            it.copy(lastCommandResult = result)
        }
        result
    }

    suspend fun resetSensitivity(): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "Shizuku-Next não conectado."
        val result = runCatching { service.resetTouchSensitivity() }
            .getOrElse { "Erro Shizuku-Next: ${it.message}" }
        _status.update {
            it.copy(lastCommandResult = result)
        }
        result
    }

    suspend fun applyReducedGraphics(
        packageName: String,
        scaleFactor: Float,
        performanceMode: Boolean = true
    ): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound()
        if (service == null) {
            val msg = "Autorize e conecte o Shizuku-Next primeiro."
            _status.update { it.copy(lastCommandResult = msg) }
            return@withContext msg
        }

        val result = runCatching {
            service.applyReducedGraphics(packageName, scaleFactor, performanceMode)
        }.getOrElse { "Erro Shizuku-Next: ${it.message}" }

        _status.update {
            it.copy(
                reducedGraphicsScale = scaleFactor,
                lastCommandResult = result
            )
        }
        result
    }

    suspend fun resetReducedGraphics(packageName: String): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "Shizuku-Next não conectado."
        val result = runCatching { service.resetReducedGraphics(packageName) }
            .getOrElse { "Erro Shizuku-Next: ${it.message}" }
        _status.update {
            it.copy(
                reducedGraphicsScale = 1.0f,
                isGraphicsMotorActive = false,
                nativeGraphicsMotorStatus = "Parado",
                lastCommandResult = result
            )
        }
        result
    }

    suspend fun getForegroundPackage(): String? = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext null
        runCatching { service.foregroundPackage }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    suspend fun applyTexturaLeve(
        packageName: String,
        scaleFactor: Float,
        crispPixels: Boolean,
        steppedDistance: Boolean,
        performanceMode: Boolean = true,
        sensiX: Float = 1.8f,
        sensiY: Float = 2.6f,
        touchBoost: Boolean = true,
        preserveSensiAndHud: Boolean = true,
        forceGpu: Boolean = true
    ): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound()
        if (service == null) {
            val msg = "Autorize e conecte o Shizuku-Next para aplicar no sistema."
            _status.update { it.copy(lastCommandResult = msg) }
            return@withContext msg
        }

        val result = runCatching {
            service.applyTexturaLeve(
                packageName,
                scaleFactor,
                crispPixels,
                steppedDistance,
                performanceMode,
                sensiX,
                sensiY,
                touchBoost,
                preserveSensiAndHud,
                forceGpu
            )
        }.getOrElse { "Erro Shizuku-Next: ${it.message}" }

        val graphicsActive = result.contains("ATIVO:")
        _status.update {
            it.copy(
                reducedGraphicsScale = if (preserveSensiAndHud) 1.0f else scaleFactor,
                isGraphicsMotorActive = graphicsActive,
                nativeGraphicsMotorStatus = if (graphicsActive) result.substringAfter("ATIVO:").trim() else it.nativeGraphicsMotorStatus,
                lastCommandResult = result
            )
        }
        result
    }

    suspend fun forceGpuGraphics(
        packageName: String,
        lodScale: Float = 0.50f,
        forceAngleVulkan: Boolean = true,
        performanceMode: Boolean = true
    ): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound()
        if (service == null) {
            val msg = "Autorize e conecte o Shizuku-Next para forçar a GPU."
            _status.update { it.copy(lastCommandResult = msg) }
            return@withContext msg
        }

        val result = runCatching {
            service.forceGpuGraphics(packageName, lodScale, forceAngleVulkan, performanceMode)
        }.getOrElse { "Erro Shizuku-Next: ${it.message}" }

        val graphicsActive = result.contains("ATIVO:")
        _status.update {
            it.copy(
                isGraphicsMotorActive = graphicsActive,
                nativeGraphicsMotorStatus = if (graphicsActive) result.substringAfter("ATIVO:").trim() else it.nativeGraphicsMotorStatus,
                lastCommandResult = result
            )
        }
        result
    }

    private fun isInjectionResultOk(res: String): Boolean {
        if (res == "OK") return true
        if (!res.startsWith("SHELL:")) return false
        val body = res.removePrefix("SHELL:").lowercase()
        return !body.contains("exception") && !body.contains("denied") && !body.contains("erro")
    }

    suspend fun injectDragSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Int
    ): Boolean = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext false
        runCatching {
            val res = service.injectDragSwipe(startX, startY, endX, endY, durationMs)
            isInjectionResultOk(res)
        }.getOrDefault(false)
    }

    suspend fun injectDragSwipeHold(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        moveDurationMs: Int,
        holdDurationMs: Int,
        initialDelayMs: Int = 0
    ): Boolean = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext false
        runCatching {
            val res = service.injectDragSwipeHold(
                startX, startY, endX, endY,
                moveDurationMs, holdDurationMs, initialDelayMs
            )
            isInjectionResultOk(res)
        }.getOrDefault(false)
    }

    suspend fun setStableAimTuning(enabled: Boolean, stablePercent: Int): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "Shizuku-Next desconectado"
        val res = runCatching {
            service.setStableAimTuning(enabled, stablePercent)
        }.getOrElse { "Erro: ${it.message}" }
        _status.update { it.copy(lastCommandResult = res) }
        res
    }

    suspend fun getDisplayOverrideStatus(): String? = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext null
        runCatching { service.displayOverrideStatus }.getOrNull()
    }

    suspend fun applyResolutionAndDensity(
        widthPx: Int,
        heightPx: Int,
        densityDpi: Int
    ): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound()
        if (service == null) {
            val msg = "Autorize e conecte o Shizuku-Next para alterar resolução/DPI."
            _status.update { it.copy(lastCommandResult = msg) }
            return@withContext msg
        }
        val result = runCatching {
            service.applyResolutionAndDensity(widthPx, heightPx, densityDpi)
        }.getOrElse { "Erro Shizuku-Next: ${it.message}" }
        _status.update { it.copy(lastCommandResult = result) }
        result
    }

    suspend fun resetResolutionAndDensity(): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound()
        if (service == null) {
            val msg = "Autorize e conecte o Shizuku-Next para restaurar resolução/DPI."
            _status.update { it.copy(lastCommandResult = msg) }
            return@withContext msg
        }
        val result = runCatching {
            service.resetResolutionAndDensity()
        }.getOrElse { "Erro Shizuku-Next: ${it.message}" }
        _status.update { it.copy(lastCommandResult = result) }
        result
    }

    suspend fun injectTap(x: Float, y: Float): Boolean = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext false
        runCatching {
            val res = service.injectTap(x, y)
            isInjectionResultOk(res)
        }.getOrDefault(false)
    }

    suspend fun setRefreshRateHz(hz: Int): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "Conecte o Shizuku-Next para ajustar Hz."
        val res = runCatching { service.setRefreshRateHz(hz) }.getOrElse { "Erro: ${it.message}" }
        _status.update { it.copy(lastCommandResult = res) }
        res
    }

    suspend fun resetRefreshRate(): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "Shizuku-Next desconectado."
        val res = runCatching { service.resetRefreshRate() }.getOrElse { "Erro: ${it.message}" }
        _status.update { it.copy(lastCommandResult = res) }
        res
    }

    suspend fun captureScreenshot(outputPath: String): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "ERRO:Conecte o Shizuku-Next."
        runCatching { service.captureScreenshot(outputPath) }.getOrElse { "ERRO:${it.message}" }
    }

    suspend fun startScreenRecording(outputPath: String): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "ERRO:Conecte o Shizuku-Next."
        runCatching { service.startScreenRecording(outputPath) }.getOrElse { "ERRO:${it.message}" }
    }

    suspend fun stopScreenRecording(): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "PARADO"
        runCatching { service.stopScreenRecording() }.getOrElse { "ERRO:${it.message}" }
    }

    suspend fun isScreenRecordingActive(): Boolean = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext false
        runCatching { service.isScreenRecordingActive() }.getOrDefault(false)
    }

    suspend fun forceStopPackage(packageName: String): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "Conecte o Shizuku-Next para encerrar apps."
        runCatching { service.forceStopPackage(packageName) }.getOrElse { "Erro: ${it.message}" }
    }

    suspend fun setSystemAnimationScale(scale: Float): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "Shizuku-Next não conectado."
        runCatching { service.setSystemAnimationScale(scale) }.getOrElse { "Erro: ${it.message}" }
    }

    suspend fun setFixedPerformanceMode(enabled: Boolean): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "Shizuku-Next não conectado."
        runCatching { service.setFixedPerformanceMode(enabled) }.getOrElse { "Erro: ${it.message}" }
    }

    suspend fun setBatterySaverMode(enabled: Boolean): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "Shizuku-Next não conectado."
        runCatching { service.setBatterySaverMode(enabled) }.getOrElse { "Erro: ${it.message}" }
    }

    suspend fun applyGraphicsConsole(
        packageName: String,
        fpsLimit: Int,
        downscaleFactor: Float,
        gameModeCode: Int,
        msaa4x: Boolean,
        colorSaturation: Float,
        colorMode: String
    ): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "Autorize e conecte o Shizuku-Next."
        val res = runCatching {
            service.applyGraphicsConsole(packageName, fpsLimit, downscaleFactor, gameModeCode, msaa4x, colorSaturation, colorMode)
        }.getOrElse { "Erro: ${it.message}" }
        _status.update { it.copy(lastCommandResult = res) }
        res
    }

    suspend fun applyTouchProfile(
        sensiX: Float,
        sensiY: Float,
        sensiEnabled: Boolean,
        acceleration: Boolean,
        dragEnabled: Boolean,
        dragIntensity: Float,
        touchBoost: Boolean
    ): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "Autorize e conecte o Shizuku-Next."
        val res = runCatching {
            service.applyTouchProfile(sensiX, sensiY, sensiEnabled, acceleration, dragEnabled, dragIntensity, touchBoost)
        }.getOrElse { "Erro: ${it.message}" }
        _status.update { it.copy(lastCommandResult = res) }
        res
    }

    suspend fun applyFullGraphicsProfile(
        packageName: String,
        fpsLimit: Int,
        downscaleFactor: Float,
        gameModeCode: Int,
        msaa4x: Boolean,
        colorSaturation: Float,
        colorMode: String,
        textureLodBias: Float,
        driverMode: String,
        disableVsync: Boolean
    ): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "Autorize e conecte o Shizuku-Next."
        val res = runCatching {
            service.applyFullGraphicsProfile(
                packageName,
                fpsLimit,
                downscaleFactor,
                gameModeCode,
                msaa4x,
                colorSaturation,
                colorMode,
                textureLodBias,
                driverMode,
                disableVsync
            )
        }.getOrElse { "Erro: ${it.message}" }
        val graphicsActive = res.contains("ATIVO:")
        _status.update {
            it.copy(
                isGraphicsMotorActive = graphicsActive,
                nativeGraphicsMotorStatus = if (graphicsActive) res.substringAfter("ATIVO:").trim() else "Em espera",
                lastCommandResult = res
            )
        }
        res
    }

    suspend fun updateNativeTouchMotor(
        screenW: Int,
        screenH: Int,
        rotation: Int,
        dragEnabled: Boolean,
        dragPercent: Int,
        dragCxPx: Float,
        dragCyPx: Float,
        dragRadiusPx: Float,
        stableEnabled: Boolean,
        stablePercent: Int,
        stableDelayMs: Int,
        stableCxPx: Float,
        stableCyPx: Float,
        stableRadiusPx: Float,
        focusEnabled: Boolean,
        focusCxPx: Float,
        focusCyPx: Float,
        focusRadiusPx: Float,
        touchAreaMode: Int,
        sensiEnabled: Boolean,
        sensiAccel: Boolean,
        sensiX: Float,
        sensiY: Float
    ): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: run {
            _status.update {
                it.copy(isNativeMotorActive = false, nativeMotorStatus = "Aguardando Shizuku-Next")
            }
            return@withContext "SHIZUKU_OFF"
        }
        val res = runCatching {
            service.updateNativeTouchMotor(
                screenW, screenH, rotation,
                dragEnabled, dragPercent, dragCxPx, dragCyPx, dragRadiusPx,
                stableEnabled, stablePercent, stableDelayMs, stableCxPx, stableCyPx, stableRadiusPx,
                focusEnabled, focusCxPx, focusCyPx, focusRadiusPx,
                touchAreaMode, sensiEnabled, sensiAccel, sensiX, sensiY
            )
        }.getOrElse { "ERRO:${it.message}" }

        val active = res.startsWith("ATIVO:")
        val formattedStatus = when {
            active -> {
                val dev = res.removePrefix("ATIVO:").substringAfter("|", "Touchscreen")
                "Motor EVDEV ativo ($dev)"
            }
            res.startsWith("STANDBY:") -> "Em espera (toque padrão)"
            res.startsWith("NO_PERMISSION_") -> "Shizuku UID 2000 (calibração do sistema)"
            else -> res
        }
        _status.update {
            it.copy(
                isNativeMotorActive = active,
                nativeMotorStatus = formattedStatus,
                lastCommandResult = formattedStatus
            )
        }
        res
    }

    suspend fun stopNativeTouchMotor(): String = withContext(Dispatchers.IO) {
        val service = privilegedService
        val res = if (service != null) {
            runCatching { service.stopNativeTouchMotor() }.getOrElse { "PARADO" }
        } else {
            "PARADO"
        }
        _status.update {
            it.copy(isNativeMotorActive = false, nativeMotorStatus = "Parado")
        }
        res
    }

    suspend fun getNativeTouchMotorStatus(): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "PARADO"
        runCatching { service.nativeTouchMotorStatus }.getOrElse { "ERRO:${it.message}" }
    }

    suspend fun updateSensitivityCurve(
        curveMode: Int,
        midX: Float,
        midY: Float,
        smoothing: Int,
        deadzonePx: Float
    ): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "SHIZUKU_OFF"
        runCatching {
            service.updateSensitivityCurve(curveMode, midX, midY, smoothing, deadzonePx)
        }.getOrElse { "ERRO:${it.message}" }
    }

    suspend fun updateNativeGraphicsMotor(
        packageName: String,
        presetKey: String,
        fpsLimit: Int,
        downscaleFactor: Float,
        gameModeCode: Int,
        msaa4x: Boolean,
        colorSaturation: Float,
        colorMode: String,
        textureLodBias: Float,
        driverMode: String,
        disableVsync: Boolean,
        crispPixels: Boolean,
        steppedDistance: Boolean,
        forceGpu: Boolean,
        preserveSensiAndHud: Boolean
    ): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: run {
            _status.update {
                it.copy(isGraphicsMotorActive = false, nativeGraphicsMotorStatus = "Aguardando Shizuku-Next")
            }
            return@withContext "SHIZUKU_OFF"
        }
        val res = runCatching {
            service.updateNativeGraphicsMotor(
                packageName,
                presetKey,
                fpsLimit,
                downscaleFactor,
                gameModeCode,
                msaa4x,
                colorSaturation,
                colorMode,
                textureLodBias,
                driverMode,
                disableVsync,
                crispPixels,
                steppedDistance,
                forceGpu,
                preserveSensiAndHud
            )
        }.getOrElse { "ERRO:${it.message}" }

        val active = res.startsWith("ATIVO:")
        val label = when {
            active -> res.removePrefix("ATIVO:").trim()
            res.startsWith("STANDBY:") -> "Em espera (perfil padrão)"
            else -> res
        }
        _status.update {
            it.copy(
                isGraphicsMotorActive = active,
                nativeGraphicsMotorStatus = label,
                lastCommandResult = if (active) "Motor Gráfico: $label" else label
            )
        }
        res
    }

    suspend fun stopNativeGraphicsMotor(restoreSystem: Boolean = true): String = withContext(Dispatchers.IO) {
        val service = privilegedService
        val res = if (service != null) {
            runCatching { service.stopNativeGraphicsMotor(restoreSystem) }.getOrElse { "PARADO" }
        } else {
            "PARADO"
        }
        _status.update {
            it.copy(isGraphicsMotorActive = false, nativeGraphicsMotorStatus = "Parado")
        }
        res
    }

    suspend fun getNativeGraphicsMotorStatus(): String = withContext(Dispatchers.IO) {
        val service = ensureServiceBound() ?: return@withContext "PARADO"
        runCatching { service.nativeGraphicsMotorStatus }.getOrElse { "ERRO:${it.message}" }
    }

    suspend fun inspectNativeGpuHardware(): String = withContext(Dispatchers.IO) {
        val service = privilegedService
        val remote = if (service != null) runCatching { service.inspectNativeGpuHardware() }.getOrNull() else null
        remote ?: "GPU:Indisponível"
    }
}
