package com.example.data.model

import kotlinx.serialization.Serializable

@Serializable
data class NexoraSavedProfile(
    val id: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val sensiX: Float = 1.25f,
    val sensiY: Float = 1.45f,
    val touchBoost: Boolean = true,
    val dragBoostEnabled: Boolean = true,
    val dragPercent: Int = 50,
    val dragCircleSizeDp: Int = 120,
    val dragCircleOpacity: Int = 40,
    val touchAreaMode: String = "FULL_SCREEN",
    val performanceMode: String = "Turbo Pro",
    val audioPresetLabel: String = "Passos (FPS)"
)

@Serializable
data class NexoraProfileExportBundle(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val profiles: List<NexoraSavedProfile> = emptyList()
)

@Serializable
data class TouchMappingControl(
    val id: String,
    val label: String,
    val xPercent: Float,
    val yPercent: Float,
    val sizePercent: Float = 0.11f,
    val colorHex: Long = 0xFF38BDF8L
)

@Serializable
data class TouchMappingProfile(
    val id: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val controls: List<TouchMappingControl> = defaultControls()
) {
    companion object {
        fun defaultControls(): List<TouchMappingControl> = listOf(
            TouchMappingControl("fire", "Atirar", 0.84f, 0.72f, 0.14f, 0xFF38BDF8L),
            TouchMappingControl("aim", "Mira", 0.88f, 0.42f, 0.11f, 0xFF00FF9DL),
            TouchMappingControl("jump", "Pular", 0.76f, 0.56f, 0.10f, 0xFF38BDF8L),
            TouchMappingControl("crouch", "Agachar", 0.72f, 0.78f, 0.10f, 0xFFFBBF24L),
            TouchMappingControl("gloo", "Gelo", 0.16f, 0.68f, 0.11f, 0xFF00E5FFL),
            TouchMappingControl("sprint", "Correr", 0.14f, 0.34f, 0.10f, 0xFF38BDF8L)
        )

        fun defaultProfile(): TouchMappingProfile = TouchMappingProfile(
            id = "default_ff",
            name = "HUD Padrão FPS",
            createdAt = 0L,
            controls = defaultControls()
        )
    }
}

@Serializable
data class TouchMappingExportBundle(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val profiles: List<TouchMappingProfile> = emptyList()
)

enum class AppLanguageOption(val tag: String, val label: String) {
    PT_BR("pt-BR", "Português (BR)"),
    EN("en", "English"),
    ES("es", "Español");

    companion object {
        fun fromTag(tag: String): AppLanguageOption {
            return entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: PT_BR
        }
    }
}

@Serializable
data class GameSystemConfig(
    val refreshRateHz: Int = 0,
    val fixedPerfMode: Boolean = false,
    val systemAnimScale: String = "NORMAL",
    val batterySaver: Boolean = false,
    val fastChargingBoost: Boolean = false
)
