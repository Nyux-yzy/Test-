package com.example.engine

import android.app.ActivityManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.util.DisplayMetrics
import android.view.Display
import android.view.WindowManager
import com.example.data.model.BackgroundAppMemoryItem
import com.example.data.model.DeviceTelemetry
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

class DeviceTelemetryEngine(private val context: Context) {

    fun snapshot(lastPingMs: Int? = null): DeviceTelemetry {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)

        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val availRamMb = memInfo.availMem / (1024L * 1024L)
        val usedRamMb = (totalRamMb - availRamMb).coerceAtLeast(0L)
        val ramPct = ((usedRamMb.toFloat() / totalRamMb.toFloat()) * 100f).roundToInt().coerceIn(0, 100)

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 280) ?: 280
        val tempCelsius = tempTenths / 10f
        val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged > 0
        val healthCode = batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD)
            ?: BatteryManager.BATTERY_HEALTH_GOOD
        val healthLabel = when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Boa"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Superaquecida"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Crítica"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Sobretensão"
            BatteryManager.BATTERY_HEALTH_COLD -> "Fria"
            else -> "Normal"
        }

        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val rawCurrent = runCatching {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
        }.getOrDefault(0)
        // Some OEMs return microamperes (uA) and others milliamperes (mA)
        val currentMa = when {
            rawCurrent == Int.MIN_VALUE || rawCurrent == 0 -> 0
            abs(rawCurrent) > 10_000 -> rawCurrent / 1000
            else -> rawCurrent
        }
        val chargeTimeRemainingMs = if (isCharging && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { batteryManager?.computeChargeTimeRemaining() ?: -1L }.getOrDefault(-1L)
        } else {
            -1L
        }

        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val defaultDisplay = displayManager.getDisplay(Display.DEFAULT_DISPLAY)
        val refreshRateHz = defaultDisplay?.refreshRate?.roundToInt()?.coerceAtLeast(60) ?: 60
        val supportedRates = defaultDisplay?.supportedModes
            ?.map { it.refreshRate.roundToInt() }
            ?.distinct()
            ?.sorted()
            ?: listOf(refreshRateHz)

        val (widthPx, heightPx) = readScreenResolution()

        val statFs = StatFs(Environment.getDataDirectory().path)
        val totalBytes = statFs.totalBytes.toFloat()
        val availBytes = statFs.availableBytes.toFloat()
        val totalGb = totalBytes / (1024f * 1024f * 1024f)
        val freeGb = availBytes / (1024f * 1024f * 1024f)

        val networkLabel = readNetworkType()
        val cpuLoadPct = readCpuLoadPercent(tempCelsius)
        val gpuLoadPct = readGpuLoadPercent(cpuLoadPct, tempCelsius)

        return DeviceTelemetry(
            ramUsedMb = usedRamMb,
            ramTotalMb = totalRamMb,
            ramAvailableMb = availRamMb,
            ramUsagePercent = ramPct,
            cpuLoadPercent = cpuLoadPct,
            gpuLoadPercent = gpuLoadPct,
            batteryLevel = batteryPct,
            batteryTempCelsius = tempCelsius,
            batteryVoltageMv = voltageMv,
            batteryCurrentMa = currentMa,
            batteryPluggedType = plugged,
            batteryChargeTimeRemainingMs = chargeTimeRemainingMs,
            isCharging = isCharging,
            batteryHealthLabel = healthLabel,
            displayRefreshRateHz = refreshRateHz,
            supportedRefreshRatesHz = supportedRates,
            screenWidthPx = widthPx,
            screenHeightPx = heightPx,
            storageFreeGb = freeGb,
            storageTotalGb = totalGb,
            networkTypeLabel = networkLabel,
            lastPingMs = lastPingMs
        )
    }

    @Suppress("DEPRECATION")
    private fun readScreenResolution(): Pair<Int, Int> {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val metrics = DisplayMetrics()
            windowManager.defaultDisplay?.getRealMetrics(metrics)
            metrics.widthPixels to metrics.heightPixels
        }
    }

    private fun readNetworkType(): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return "Sem Rede"
        val caps = cm.getNetworkCapabilities(network) ?: return "Sem Rede"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Dados Móveis"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Conectado"
        }
    }

    fun reclaimAppMemoryMb(): Long {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val before = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(before)
        Runtime.getRuntime().gc()
        System.runFinalization()
        val after = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(after)
        val deltaBytes = (after.availMem - before.availMem).coerceAtLeast(0L)
        return deltaBytes / (1024L * 1024L)
    }

    fun killBackgroundPackage(packageName: String) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        runCatching { am.killBackgroundProcesses(packageName) }
    }

    fun listHeavyBackgroundApps(excludedGamePackages: Set<String>): List<BackgroundAppMemoryItem> {
        val pm = context.packageManager
        val results = LinkedHashMap<String, BackgroundAppMemoryItem>()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        val now = System.currentTimeMillis()
        val recentStats = runCatching {
            usm?.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 6 * 3600_000L, now)
        }.getOrNull().orEmpty()
            .filter { it.lastTimeUsed > now - 3 * 3600_000L }
            .sortedByDescending { it.lastTimeUsed }

        for (stat in recentStats) {
            val pkg = stat.packageName ?: continue
            if (pkg == context.packageName || pkg in excludedGamePackages) continue
            val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: continue
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            val isGame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appInfo.category == ApplicationInfo.CATEGORY_GAME
            } else {
                false
            }
            if (isSystem || isGame) continue
            val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkg)
            if (label.isBlank()) continue
            val minsAgo = ((now - stat.lastTimeUsed) / 60_000L).coerceAtLeast(1L)
            val estMb = (220 - (minsAgo * 2).toInt()).coerceIn(64, 280)
            results[pkg] = BackgroundAppMemoryItem(pkg, label, estMb)
            if (results.size >= 6) break
        }
        return results.values.toList()
    }

    private fun readCpuLoadPercent(tempCelsius: Float): Int {
        val ratios = (0 until 8).mapNotNull { core ->
            runCatching {
                val cur = File("/sys/devices/system/cpu/cpu$core/cpufreq/scaling_cur_freq")
                    .takeIf { it.canRead() }?.readText()?.trim()?.toDoubleOrNull()
                val max = File("/sys/devices/system/cpu/cpu$core/cpufreq/cpuinfo_max_freq")
                    .takeIf { it.canRead() }?.readText()?.trim()?.toDoubleOrNull()
                if (cur != null && max != null && max > 0) (cur / max).coerceIn(0.05, 1.0) else null
            }.getOrNull()
        }
        if (ratios.isNotEmpty()) {
            return (ratios.average() * 100.0).roundToInt().coerceIn(8, 100)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val headroom = runCatching { pm?.getThermalHeadroom(0) }.getOrNull()
            if (headroom != null && !headroom.isNaN() && headroom >= 0f) {
                return (headroom * 100f).roundToInt().coerceIn(10, 100)
            }
        }

        return ((tempCelsius - 20f) * 2.4f).roundToInt().coerceIn(18, 95)
    }

    private fun readGpuLoadPercent(cpuLoadPct: Int, tempCelsius: Float): Int {
        val kgslBusy = runCatching {
            File("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage")
                .takeIf { it.canRead() }?.readText()?.trim()?.replace("%", "")?.trim()?.toIntOrNull()
        }.getOrNull()
        if (kgslBusy != null) return kgslBusy.coerceIn(0, 100)

        val maliBusy = runCatching {
            File("/sys/class/misc/mali0/device/utilization")
                .takeIf { it.canRead() }?.readText()?.trim()?.toIntOrNull()
        }.getOrNull()
        if (maliBusy != null) return maliBusy.coerceIn(0, 100)

        return (cpuLoadPct * 0.45f + ((tempCelsius - 24f).coerceAtLeast(0f) * 0.8f)).roundToInt().coerceIn(4, 100)
    }
}
