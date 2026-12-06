package com.example.ui.screens.system

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.PreferencesRepository
import com.example.data.model.AppLanguageOption
import com.example.data.model.DeviceTelemetry
import com.example.engine.DeviceTelemetryEngine
import com.example.engine.GpuHardwareInfo
import com.example.engine.GpuInfoProvider
import com.example.engine.UsageAccessHelper
import com.example.overlay.FloatingOverlayBus
import com.example.overlay.ZayonDragAccessibilityService
import com.example.shizuku.ShizukuBridge
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class SystemStatusUiState(
    val telemetry: DeviceTelemetry = DeviceTelemetry(),
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val boostCount: Int = 0,
    val hasDndPermission: Boolean = false,
    val isIgnoringBatteryOptimization: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val hasUsagePermission: Boolean = false,
    val hasAccessibilityDragPermission: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val appLanguage: AppLanguageOption = AppLanguageOption.PT_BR,
    val autoGameSpaceMode: Boolean = true,
    val autoExpandOnGameOpen: Boolean = false,
    val shizukuActiveSeconds: Long = 0L,
    val visualTokenId: String = "",
    val cacheSizeBytes: Long = 0L,
    val gpuInfo: GpuHardwareInfo = GpuHardwareInfo(),
    val deviceModel: String = "${Build.MANUFACTURER} ${Build.MODEL}",
    val androidVersion: String = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
    val primaryAbi: String = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
)

class SystemViewModel(
    private val context: Context,
    private val preferencesRepository: PreferencesRepository,
    private val telemetryEngine: DeviceTelemetryEngine
) : ViewModel() {

    private val _telemetry = MutableStateFlow(telemetryEngine.snapshot())
    private val _hasDnd = MutableStateFlow(checkDndAccess())
    private val _ignoringBattery = MutableStateFlow(checkBatteryOptimization())
    private val _hasOverlay = MutableStateFlow(Settings.canDrawOverlays(context))
    private val _hasUsage = MutableStateFlow(UsageAccessHelper.hasUsageStatsPermission(context))
    private val _hasAccessibility = MutableStateFlow(ZayonDragAccessibilityService.isReady())
    private val _hasNotifications = MutableStateFlow(checkNotificationPermission())
    private val _shizukuActiveSeconds = MutableStateFlow(0L)
    private val _cacheSizeBytes = MutableStateFlow(0L)
    private val _gpuInfo = MutableStateFlow(GpuHardwareInfo())

    private val leftFlow = combine(
        _telemetry,
        preferencesRepository.themeMode,
        preferencesRepository.dynamicColor,
        preferencesRepository.boostCount,
        _hasDnd,
        _ignoringBattery,
        _hasOverlay,
        _hasUsage,
        _hasAccessibility,
        _hasNotifications
    ) { arr -> arr }

    private val rightFlow = combine(
        preferencesRepository.notificationsEnabled,
        preferencesRepository.appLanguage,
        preferencesRepository.autoGameSpaceMode,
        preferencesRepository.autoExpandOnGameOpen,
        _shizukuActiveSeconds,
        preferencesRepository.visualTokenId,
        _cacheSizeBytes,
        _gpuInfo
    ) { arr -> arr }

    val uiState: StateFlow<SystemStatusUiState> = combine(leftFlow, rightFlow) { l, r ->
        SystemStatusUiState(
            telemetry = l[0] as DeviceTelemetry,
            themeMode = l[1] as ThemeMode,
            dynamicColor = l[2] as Boolean,
            boostCount = l[3] as Int,
            hasDndPermission = l[4] as Boolean,
            isIgnoringBatteryOptimization = l[5] as Boolean,
            hasOverlayPermission = l[6] as Boolean,
            hasUsagePermission = l[7] as Boolean,
            hasAccessibilityDragPermission = l[8] as Boolean,
            hasNotificationPermission = l[9] as Boolean,
            notificationsEnabled = r[0] as Boolean,
            appLanguage = r[1] as AppLanguageOption,
            autoGameSpaceMode = r[2] as Boolean,
            autoExpandOnGameOpen = r[3] as Boolean,
            shizukuActiveSeconds = r[4] as Long,
            visualTokenId = r[5] as String,
            cacheSizeBytes = r[6] as Long,
            gpuInfo = r[7] as GpuHardwareInfo
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SystemStatusUiState(
            telemetry = telemetryEngine.snapshot(),
            hasDndPermission = checkDndAccess(),
            isIgnoringBatteryOptimization = checkBatteryOptimization(),
            hasOverlayPermission = Settings.canDrawOverlays(context),
            hasUsagePermission = UsageAccessHelper.hasUsageStatsPermission(context),
            hasAccessibilityDragPermission = ZayonDragAccessibilityService.isReady(),
            hasNotificationPermission = checkNotificationPermission()
        )
    )

    init {
        viewModelScope.launch {
            preferencesRepository.ensureVisualTokenId(forceRotate = false)
            _shizukuActiveSeconds.value = preferencesRepository.shizukuActiveSeconds.first()
            _cacheSizeBytes.value = calculateCacheBytes()
            _gpuInfo.value = GpuInfoProvider.inspect(context)
        }

        // Count Shizuku-active time ONLY while Shizuku is active in the app, persisting cleanly
        viewModelScope.launch {
            var unsavedTicks = 0
            var wasReady = ShizukuBridge.status.value.isReady
            while (true) {
                delay(1000L)
                val ready = ShizukuBridge.status.value.isReady
                if (ready) {
                    val next = _shizukuActiveSeconds.value + 1L
                    _shizukuActiveSeconds.value = next
                    unsavedTicks++
                    if (unsavedTicks >= 5) {
                        unsavedTicks = 0
                        preferencesRepository.saveShizukuActiveSeconds(next)
                    }
                } else if (wasReady && unsavedTicks > 0) {
                    unsavedTicks = 0
                    preferencesRepository.saveShizukuActiveSeconds(_shizukuActiveSeconds.value)
                }
                wasReady = ready
            }
        }

        viewModelScope.launch {
            while (true) {
                _telemetry.value = telemetryEngine.snapshot()
                refreshPermissionsInternal()
                delay(3000L)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        val seconds = _shizukuActiveSeconds.value
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            preferencesRepository.saveShizukuActiveSeconds(seconds)
        }
    }

    fun refreshPermissions() {
        refreshPermissionsInternal()
        _telemetry.value = telemetryEngine.snapshot()
        viewModelScope.launch {
            _cacheSizeBytes.value = calculateCacheBytes()
        }
    }

    private fun refreshPermissionsInternal() {
        _hasDnd.value = checkDndAccess()
        _ignoringBattery.value = checkBatteryOptimization()
        _hasOverlay.value = Settings.canDrawOverlays(context)
        _hasUsage.value = UsageAccessHelper.hasUsageStatsPermission(context)
        _hasAccessibility.value = ZayonDragAccessibilityService.isReady()
        _hasNotifications.value = checkNotificationPermission()
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDynamicColor(enabled)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotificationsEnabled(enabled)
        }
    }

    fun setAppLanguage(option: AppLanguageOption) {
        viewModelScope.launch {
            preferencesRepository.setAppLanguage(option)
        }
    }

    fun setAutoGameSpaceConfig(autoMode: Boolean, autoExpand: Boolean) {
        FloatingOverlayBus.update {
            it.copy(
                autoGameSpaceMode = autoMode,
                autoExpandOnGameOpen = autoExpand
            )
        }
        viewModelScope.launch {
            preferencesRepository.setAutoGameSpaceConfig(autoMode, autoExpand)
        }
    }

    fun rotateVisualToken() {
        viewModelScope.launch {
            preferencesRepository.ensureVisualTokenId(forceRotate = true)
        }
    }

    fun clearAppCache(onDone: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) {
                val before = calculateCacheBytesSync()
                runCatching { context.cacheDir?.deleteRecursively() }
                runCatching { context.codeCacheDir?.deleteRecursively() }
                val after = calculateCacheBytesSync()
                (before - after).coerceAtLeast(0L)
            }
            _cacheSizeBytes.value = calculateCacheBytes()
            onDone(freed)
        }
    }

    private suspend fun calculateCacheBytes(): Long = withContext(Dispatchers.IO) {
        calculateCacheBytesSync()
    }

    private fun calculateCacheBytesSync(): Long {
        fun folderSize(dir: File?): Long {
            if (dir == null || !dir.exists()) return 0L
            return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
        return folderSize(context.cacheDir) + folderSize(context.codeCacheDir)
    }

    private fun checkDndAccess(): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return nm.isNotificationPolicyAccessGranted
    }

    private fun checkBatteryOptimization(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    private fun checkNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }
}
