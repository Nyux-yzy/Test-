package com.example.data.model

enum class TextureDetailLevel(
    val label: String,
    val scalePct: Int,
    val scaleFactor: Float,
    val previewGridCount: Int
) {
    ORIGINAL("Original", 100, 1.00f, 1),
    LEVE("Leve", 80, 0.80f, 32),
    MASSINHA("Massinha", 70, 0.70f, 26),
    RETRO("Retrô", 65, 0.65f, 20),
    BLOCOS("Blocos", 50, 0.50f, 14),
    EXTREMO("Extremo", 35, 0.35f, 9);

    companion object {
        fun fromScalePct(pct: Int): TextureDetailLevel {
            return entries.minByOrNull { kotlin.math.abs(it.scalePct - pct) } ?: ORIGINAL
        }
    }
}

enum class TextureQuickPreset(val label: String) {
    SUAVE("Suave"),
    MASSINHA("Massinha"),
    RETRO("Retrô"),
    BLOCOS_TOTAL("Blocos Total"),
    PERSONALIZADO("Personalizado")
}

data class TexturaLeveConfig(
    val enabled: Boolean = false,
    val detailLevel: TextureDetailLevel = TextureDetailLevel.EXTREMO,
    val crispPixels: Boolean = true,
    val steppedDistance: Boolean = false,
    val preserveSensiAndHud: Boolean = true,
    val forceGpuDriver: Boolean = false
) {
    val activePreset: TextureQuickPreset
        get() = when {
            detailLevel == TextureDetailLevel.MASSINHA && !crispPixels && !steppedDistance &&
                !preserveSensiAndHud && !forceGpuDriver ->
                TextureQuickPreset.MASSINHA
            detailLevel == TextureDetailLevel.LEVE && !crispPixels && !steppedDistance ->
                TextureQuickPreset.SUAVE
            detailLevel == TextureDetailLevel.RETRO && crispPixels && !steppedDistance ->
                TextureQuickPreset.RETRO
            detailLevel == TextureDetailLevel.EXTREMO && crispPixels && steppedDistance ->
                TextureQuickPreset.BLOCOS_TOTAL
            else -> TextureQuickPreset.PERSONALIZADO
        }

    fun applyQuickPreset(preset: TextureQuickPreset): TexturaLeveConfig {
        return when (preset) {
            TextureQuickPreset.SUAVE -> copy(
                enabled = true,
                detailLevel = TextureDetailLevel.LEVE,
                crispPixels = false,
                steppedDistance = false
            )
            TextureQuickPreset.MASSINHA -> copy(
                enabled = true,
                detailLevel = TextureDetailLevel.MASSINHA,
                crispPixels = false,
                steppedDistance = false,
                preserveSensiAndHud = false,
                forceGpuDriver = false
            )
            TextureQuickPreset.RETRO -> copy(
                enabled = true,
                detailLevel = TextureDetailLevel.RETRO,
                crispPixels = true,
                steppedDistance = false
            )
            TextureQuickPreset.BLOCOS_TOTAL -> copy(
                enabled = true,
                detailLevel = TextureDetailLevel.EXTREMO,
                crispPixels = true,
                steppedDistance = true
            )
            TextureQuickPreset.PERSONALIZADO -> copy(enabled = true)
        }
    }
}
