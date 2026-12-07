package com.example.data.model

data class DeviceTelemetry(
    val ramUsedMb: Long = 0L,
    val ramTotalMb: Long = 1L,
    val ramAvailableMb: Long = 0L,
    val ramUsagePercent: Int = 0,
    val cpuLoadPercent: Int = 0,
    val gpuLoadPercent: Int = 0,
    val batteryLevel: Int = 0,
    val batteryTempCelsius: Float = 0f,
    val batteryVoltageMv: Int = 0,
    val batteryCurrentMa: Int = 0,
    val batteryPluggedType: Int = 0,
    val batteryChargeTimeRemainingMs: Long = -1L,
    val isCharging: Boolean = false,
    val batteryHealthLabel: String = "Boa",
    val displayRefreshRateHz: Int = 60,
    val supportedRefreshRatesHz: List<Int> = listOf(60),
    val screenWidthPx: Int = 1080,
    val screenHeightPx: Int = 2400,
    val storageFreeGb: Float = 0f,
    val storageTotalGb: Float = 0f,
    val networkTypeLabel: String = "Verificando...",
    val lastPingMs: Int? = null
)

data class BackgroundAppMemoryItem(
    val packageName: String,
    val appName: String,
    val estimatedRamMb: Int
)

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isGameCategory: Boolean
)

data class HudConfig(
    val showFps: Boolean = true,
    val showTemp: Boolean = true,
    val showPing: Boolean = true,
    val showBattery: Boolean = true,
    val showRam: Boolean = false,
    val compactMode: Boolean = false
)
