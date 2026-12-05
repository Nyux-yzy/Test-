package com.example.ui.screens.system

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.PreferencesRepository
import com.example.data.model.DeviceTelemetry
import com.example.engine.DeviceTelemetryEngine
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SystemStatusUiState(
    val telemetry: DeviceTelemetry = DeviceTelemetry(),
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val boostCount: Int = 0,
    val hasDndPermission: Boolean = false,
    val isIgnoringBatteryOptimization: Boolean = false,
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

    val uiState: StateFlow<SystemStatusUiState> = combine(
        _telemetry,
        preferencesRepository.themeMode,
        preferencesRepository.dynamicColor,
        preferencesRepository.boostCount,
        _hasDnd,
        _ignoringBattery
    ) { values ->
        SystemStatusUiState(
            telemetry = values[0] as DeviceTelemetry,
            themeMode = values[1] as ThemeMode,
            dynamicColor = values[2] as Boolean,
            boostCount = values[3] as Int,
            hasDndPermission = values[4] as Boolean,
            isIgnoringBatteryOptimization = values[5] as Boolean
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SystemStatusUiState(
            telemetry = telemetryEngine.snapshot(),
            hasDndPermission = checkDndAccess(),
            isIgnoringBatteryOptimization = checkBatteryOptimization()
        )
    )

    init {
        viewModelScope.launch {
            while (true) {
                _telemetry.value = telemetryEngine.snapshot()
                _hasDnd.value = checkDndAccess()
                _ignoringBattery.value = checkBatteryOptimization()
                delay(3000L)
            }
        }
    }

    fun refreshPermissions() {
        _hasDnd.value = checkDndAccess()
        _ignoringBattery.value = checkBatteryOptimization()
        _telemetry.value = telemetryEngine.snapshot()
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

    private fun checkDndAccess(): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return nm.isNotificationPolicyAccessGranted
    }

    private fun checkBatteryOptimization(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }
}
