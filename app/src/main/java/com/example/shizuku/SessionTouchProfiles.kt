package com.example.shizuku

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal enum class SessionTouchSetting(
    val title: String,
    val keys: List<String>,
    val options: Map<String, String>
) {
    ANIMATION(
        "Escala de animação",
        listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale"),
        linkedMapOf("0.0" to "Desativada", "0.5" to "0,5×", "1.0" to "1×", "2.0" to "2×")
    ),
    LONG_PRESS(
        "Tempo de toque longo",
        listOf("long_press_timeout"),
        listOf(100, 120, 150, 300, 400, 500).associate { it.toString() to "$it ms" }
    ),
    POINTER(
        "Velocidade do ponteiro",
        listOf("pointer_speed"),
        (-7..7).associate { it.toString() to if (it > 0) "+$it" else it.toString() }
    )
}

internal object SessionTouchProfiles {
    private val lock = Mutex()

    private fun prefs(context: Context) =
        context.getSharedPreferences("session_touch_profiles", Context.MODE_PRIVATE)

    fun selected(context: Context, setting: SessionTouchSetting): String? {
        val preferences = prefs(context)
        if (preferences.contains(setting.name)) {
            return preferences.getString(setting.name, null)?.takeIf { it in setting.options }
        }

        // Preserve the selected adjustment for installs upgrading from the preset list.
        return when (setting) {
            SessionTouchSetting.ANIMATION -> when (preferences.getString("profile", null)) {
                "MIRA_CLEAN", "MIRA_3", "TOUCH", "TOUCH_4" -> "0.0"
                else -> null
            }
            SessionTouchSetting.LONG_PRESS -> when (preferences.getString("profile", null)) {
                "MIRA_CLEAN", "MIRA_1" -> "150"
                "TOUCH", "TOUCH_1" -> "120"
                "AIM_SUPER" -> "300"
                "TOUCH_IOS_LITE" -> "100"
                else -> null
            }
            SessionTouchSetting.POINTER -> "7".takeIf { preferences.getString("profile", null) == "AIM_SUPER" }
        }
    }

    fun select(context: Context, setting: SessionTouchSetting, value: String?) {
        require(value == null || value in setting.options)
        prefs(context).edit().putString(setting.name, value.orEmpty()).apply()
    }

    suspend fun prepare(context: Context): Map<String, String> = withContext(Dispatchers.IO) {
        lock.withLock {
            restoreLocked(context)
            val profile = buildMap {
                for (setting in SessionTouchSetting.entries) {
                    val value = selected(context, setting) ?: continue
                    for (key in setting.keys) put(key, value)
                }
            }
            if (profile.isNotEmpty()) {
                val snapshot = JSONObject()
                for (key in profile.keys) {
                    snapshot.put(key, ShizukuBridge.readSessionTouchSetting(key))
                }
                check(prefs(context).edit().putString("backup", snapshot.toString()).commit())
            }
            profile
        }
    }

    suspend fun apply(context: Context, profile: Map<String, String>) =
        withContext(Dispatchers.IO + NonCancellable) {
            lock.withLock {
                try {
                    for ((key, value) in profile) {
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
