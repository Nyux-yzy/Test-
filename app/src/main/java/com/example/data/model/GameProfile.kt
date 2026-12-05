package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class PerformanceMode(val label: String, val description: String) {
    ECO("Economia", "Reduz consumo de bateria e aquecimento"),
    BALANCED("Equilibrado", "Estabilidade contínua para sessões longas"),
    TURBO("Turbo Pro", "Prioridade máxima de quadros e resposta tátil")
}

enum class AudioPresetType(val label: String, val bandLevels: List<Int>) {
    FOOTSTEPS("Passos (FPS)", listOf(-200, -100, 350, 750, 550)),
    DEEP_BASS("Graves", listOf(700, 450, 0, 100, 200)),
    VOICE_CLARITY("Voz / Call", listOf(-300, 150, 650, 450, 150)),
    BALANCED("Equilibrado", listOf(0, 0, 0, 0, 0)),
    CUSTOM("Personalizado", listOf(100, 200, 200, 350, 250))
}

@Entity(tableName = "game_profiles")
data class GameProfile(
    @PrimaryKey val packageName: String,
    val appName: String,
    val isDetectedGame: Boolean = false,
    val isPinned: Boolean = true,
    val performanceMode: String = PerformanceMode.BALANCED.name,
    val targetFps: Int = 60,
    val resolutionScale: Int = 100,
    val touchSensitivity: Float = 1.25f,
    val sensiX: Float = 1.25f,
    val sensiY: Float = 1.45f,
    val aimStability: Boolean = true,
    val focusModeEnabled: Boolean = true,
    val audioPreset: String = AudioPresetType.FOOTSTEPS.name,
    val lastLaunchedAt: Long = 0L,
    val totalSessions: Int = 0
) {
    val modeEnum: PerformanceMode
        get() = runCatching { PerformanceMode.valueOf(performanceMode) }
            .getOrDefault(PerformanceMode.BALANCED)

    val audioPresetEnum: AudioPresetType
        get() = runCatching { AudioPresetType.valueOf(audioPreset) }
            .getOrDefault(AudioPresetType.FOOTSTEPS)
}
