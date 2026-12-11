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
    val reducedGraphicsScale: Float = 1.0f,
    val texturaCrispPixels: Boolean = true,
    val texturaSteppedDistance: Boolean = false,
    val texturaPreserveSensiAndHud: Boolean = true,
    val texturaForceGpu: Boolean = true,
    val gpuTextureQuality: String = "Equilibrada",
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

@Serializable
data class SavedResolutionState(
    val baselineWidthPx: Int = 0,
    val baselineHeightPx: Int = 0,
    val baselineDensityDpi: Int = 0,
    val previousWidthPx: Int = 0,
    val previousHeightPx: Int = 0,
    val previousDensityDpi: Int = 0,
    val currentWidthPx: Int = 0,
    val currentHeightPx: Int = 0,
    val currentDensityDpi: Int = 0,
    val useRecommendedDpi: Boolean = true,
    val presetKey: String = "NATIVA"
)

@Serializable
data class GpuOptimizationConfig(
    val textureQuality: String = "Equilibrada",
    val shaderCacheBoost: Boolean = true,
    val reduceOverdraw: Boolean = true,
    val disableMsaa: Boolean = true,
    val performanceMode: String = "Turbo Pro"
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
data class GraphicsConsoleConfig(
    val refreshRateHz: Int = 0,
    val colorSaturation: Float = 1.0f,
    val colorMode: String = "NATURAL",
    val gameScalePct: Int = 100,
    val fpsLimit: Int = 0,
    val msaa4x: Boolean = false,
    val gameMode: String = "PERFORMANCE",
    val fixedPerfMode: Boolean = false,
    val systemAnimScale: String = "NORMAL",
    val batterySaver: Boolean = false,
    val fastChargingBoost: Boolean = false,
    val graphicsPreset: String = "EQUILIBRADO",
    val textureLodBias: Float = 0.0f,
    val driverMode: String = "DEFAULT",
    val disableVsync: Boolean = false
) {
    fun applyPreset(presetKey: String): GraphicsConsoleConfig {
        return when (presetKey) {
            "ULTRA_BAIXO" -> copy(
                graphicsPreset = "ULTRA_BAIXO",
                // Use GameManager downscaling at the game's render surface while keeping
                // the phone's display resolution unchanged.
                gameScalePct = 70,
                textureLodBias = 4.0f,
                colorMode = "NATURAL",
                colorSaturation = 1.0f,
                msaa4x = false,
                disableVsync = false,
                driverMode = "ANGLE_VULKAN",
                gameMode = "PERFORMANCE",
                fpsLimit = 0,
                fixedPerfMode = true,
                systemAnimScale = "NORMAL"
            )
            "BAIXO" -> copy(
                graphicsPreset = "BAIXO",
                gameScalePct = 80,
                textureLodBias = 1.0f,
                msaa4x = false,
                disableVsync = false,
                driverMode = "DEFAULT",
                gameMode = "PERFORMANCE",
                fpsLimit = 0,
                fixedPerfMode = true,
                systemAnimScale = "NORMAL"
            )
            "ALTO" -> copy(
                graphicsPreset = "ALTO",
                gameScalePct = 100,
                textureLodBias = -1.0f,
                msaa4x = false,
                disableVsync = true,
                driverMode = "DEFAULT",
                gameMode = "PERFORMANCE",
                fpsLimit = 120,
                colorMode = "VIVID",
                colorSaturation = 1.2f
            )
            "ULTRA_MAX" -> copy(
                graphicsPreset = "ULTRA_MAX",
                gameScalePct = 100,
                textureLodBias = -2.0f,
                msaa4x = true,
                disableVsync = false,
                driverMode = "DEFAULT",
                gameMode = "PERFORMANCE",
                fpsLimit = 0,
                colorMode = "HIGH_CONTRAST",
                colorSaturation = 1.4f,
                fixedPerfMode = true
            )
            else -> copy(
                graphicsPreset = "EQUILIBRADO",
                gameScalePct = 100,
                textureLodBias = 0.0f,
                msaa4x = false,
                disableVsync = false,
                driverMode = "DEFAULT",
                gameMode = "STANDARD",
                fpsLimit = 0,
                colorMode = "NATURAL",
                colorSaturation = 1.0f,
                fixedPerfMode = false,
                systemAnimScale = "NORMAL"
            )
        }
    }
}

