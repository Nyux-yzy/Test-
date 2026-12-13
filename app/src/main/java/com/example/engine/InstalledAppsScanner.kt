package com.example.engine

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.example.data.model.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InstalledAppsScanner(private val context: Context) {

    suspend fun scanLaunchableApps(gamesOnly: Boolean = false): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val selfPackage = context.packageName

        resolveInfos
            .mapNotNull { info ->
                val appInfo = info.activityInfo?.applicationInfo ?: return@mapNotNull null
                val pkg = appInfo.packageName ?: return@mapNotNull null
                if (pkg == selfPackage) return@mapNotNull null

                val isGame = isApplicationGame(appInfo)
                if (gamesOnly && !isGame) return@mapNotNull null

                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                    .ifEmpty { pkg }

                InstalledAppInfo(
                    packageName = pkg,
                    appName = label,
                    isGameCategory = isGame
                )
            }
            .distinctBy { it.packageName }
            .sortedWith(
                compareByDescending<InstalledAppInfo> { it.isGameCategory }
                    .thenBy { it.appName.lowercase() }
            )
    }

    @Suppress("DEPRECATION")
    private fun isApplicationGame(appInfo: ApplicationInfo): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            appInfo.category == ApplicationInfo.CATEGORY_GAME
        ) {
            return true
        }
        return (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
    }

    fun launchPackage(packageName: String, beforeLaunch: () -> Unit = {}): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            beforeLaunch()
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
