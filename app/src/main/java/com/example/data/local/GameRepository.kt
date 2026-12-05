package com.example.data.local

import com.example.data.model.GameProfile
import com.example.data.model.InstalledAppInfo
import kotlinx.coroutines.flow.Flow

class GameRepository(private val dao: GameProfileDao) {
    val pinnedGames: Flow<List<GameProfile>> = dao.observePinnedGames()

    suspend fun syncDetectedGames(installedApps: List<InstalledAppInfo>) {
        val existing = dao.getAllProfiles().associateBy { it.packageName }
        installedApps
            .filter { it.isGameCategory }
            .forEach { app ->
                if (!existing.containsKey(app.packageName)) {
                    dao.insertIfAbsent(
                        GameProfile(
                            packageName = app.packageName,
                            appName = app.appName,
                            isDetectedGame = true,
                            isPinned = true
                        )
                    )
                }
            }
    }

    suspend fun pinApp(app: InstalledAppInfo) {
        val current = dao.getAllProfiles().firstOrNull { it.packageName == app.packageName }
        if (current != null) {
            dao.updateProfile(current.copy(isPinned = true, appName = app.appName))
        } else {
            dao.upsertProfile(
                GameProfile(
                    packageName = app.packageName,
                    appName = app.appName,
                    isDetectedGame = app.isGameCategory,
                    isPinned = true
                )
            )
        }
    }

    suspend fun unpinGame(packageName: String) {
        val current = dao.getAllProfiles().firstOrNull { it.packageName == packageName }
        if (current != null) {
            dao.updateProfile(current.copy(isPinned = false))
        }
    }

    suspend fun saveProfile(profile: GameProfile) {
        dao.upsertProfile(profile)
    }

    suspend fun recordLaunch(packageName: String) {
        val current = dao.getAllProfiles().firstOrNull { it.packageName == packageName } ?: return
        dao.updateProfile(
            current.copy(
                lastLaunchedAt = System.currentTimeMillis(),
                totalSessions = current.totalSessions + 1
            )
        )
    }
}
