package com.example.shizuku

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal enum class SessionTouchProfile(val label: String, val settings: Map<String, String>) {
    OFF("Desligado", emptyMap()),
    MIRA_CLEAN("Mira Clean", mapOf("long_press_timeout" to "150", "window_animation_scale" to "0.0")),
    TOUCH("Touch", mapOf(
        "long_press_timeout" to "120",
        "window_animation_scale" to "0.0",
        "transition_animation_scale" to "0.0"
    ))
}

internal object SessionTouchProfiles {
    private val lock = Mutex()

    private fun prefs(context: Context) =
        context.getSharedPreferences("session_touch_profiles", Context.MODE_PRIVATE)

    fun selected(context: Context): SessionTouchProfile {
        val name = prefs(context).getString("profile", null)
        return SessionTouchProfile.entries.firstOrNull { it.name == name } ?: SessionTouchProfile.OFF
    }

    fun select(context: Context, profile: SessionTouchProfile) {
        prefs(context).edit().putString("profile", profile.name).apply()
    }

    suspend fun prepare(context: Context): SessionTouchProfile = withContext(Dispatchers.IO) {
        lock.withLock {
            restoreLocked(context)
            val profile = selected(context)
            if (profile != SessionTouchProfile.OFF) {
                val snapshot = JSONObject()
                for (key in profile.settings.keys) {
                    snapshot.put(key, ShizukuBridge.readSessionTouchSetting(key))
                }
                check(prefs(context).edit().putString("backup", snapshot.toString()).commit())
            }
            profile
        }
    }

    suspend fun apply(context: Context, profile: SessionTouchProfile) =
        withContext(Dispatchers.IO + NonCancellable) {
            lock.withLock {
                try {
                    for ((key, value) in profile.settings) {
                        ShizukuBridge.writeSessionTouchSetting(key, value)
                    }
                } catch (error: Exception) {
                    try {
                        restoreLocked(context, clearBackup = false)
                    } catch (restoreError: Exception) {
                        error.addSuppressed(restoreError)
                    }
                    throw error
                }
            }
        }

    suspend fun restore(context: Context) = withContext(Dispatchers.IO + NonCancellable) {
        lock.withLock { restoreLocked(context) }
    }

    private suspend fun restoreLocked(context: Context, clearBackup: Boolean = true) {
        val preferences = prefs(context)
        val backup = preferences.getString("backup", null) ?: return
        val snapshot = JSONObject(backup)
        var firstError: Exception? = null
        for (key in snapshot.keys().asSequence().toList()) {
            try {
                ShizukuBridge.writeSessionTouchSetting(key, snapshot.getString(key))
                snapshot.remove(key)
            } catch (error: Exception) {
                if (firstError == null) firstError = error
            }
        }
        if (clearBackup) {
            val editor = preferences.edit()
            if (snapshot.length() == 0) editor.remove("backup") else editor.putString("backup", snapshot.toString())
            check(editor.commit())
        }
        firstError?.let { throw it }
    }
}
