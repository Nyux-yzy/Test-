package com.example.overlay

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class TouchAreaMode(val label: String) {
    FULL_SCREEN("Tela inteira"),
    LEFT_SIDE("Lado esquerdo"),
    RIGHT_SIDE("Lado direito"),
    FOCUS_CIRCLE("Área de foco")
}

enum class SensiCurveMode(
    val code: Int,
    val label: String,
    val shortLabel: String,
    val description: String
) {
    LINEAR(0, "Linear 1:1", "Linear", "Resposta proporcional direta em todo o arraste"),
    CATMULL_ROM(1, "Curva-S Suave", "Curva-S", "Spline Catmull-Rom: precisão fina + aceleração média"),
    EXPONENTIAL(2, "Capa Progressivo", "Progressivo", "Controle suave no início com subida rápida de mira"),
    NEAREST(3, "Degrau Tático", "Degrau", "Transição rápida em dois estágios de precisão e velocidade");

    companion object {
        fun fromCode(code: Int): SensiCurveMode = entries.firstOrNull { it.code == code } ?: LINEAR
    }
}

data class FloatingOverlayState(
    val isServiceRunning: Boolean = false,
    val isBubbleVisible: Boolean = false,
    val alwaysShowBubble: Boolean = false,
    val autoGameSpaceMode: Boolean = false,
    val autoExpandOnGameOpen: Boolean = false,
    val isMenuExpanded: Boolean = false,
    val isDragAdjustOpen: Boolean = false,
    val isResolutionPanelOpen: Boolean = false,
    val isOverlayAjustesOpen: Boolean = false,
    val isMacroPanelOpen: Boolean = false,
    val isHzPanelOpen: Boolean = false,
    val isStableAimPanelOpen: Boolean = false,
    val isFocusAreaPanelOpen: Boolean = false,
    val isAudioPanelOpen: Boolean = false,
    val performanceMode: String = "Turbo Pro",
    val focusModeEnabled: Boolean = true,
    val hideOverlayDuringRecording: Boolean = false,
    val touchBoostEnabled: Boolean = true,
    val dragBoostEnabled: Boolean = true,
    val dragBoostIntensity: Float = 2.0f,
    val dragPercent: Int = 50,
    val dragCircleSizeDp: Int = 120,
    val dragCircleOpacity: Int = 40,
    val dragCirclePosX: Int = Int.MIN_VALUE,
    val dragCirclePosY: Int = Int.MIN_VALUE,
    val dragCircleXPercent: Float = -1f,
    val dragCircleYPercent: Float = -1f,
    val touchAreaMode: TouchAreaMode = TouchAreaMode.FULL_SCREEN,
    val touchZoneApiEnabled: Boolean = false,
    val showTouchZoneBorder: Boolean = false,
    val sensiEnabled: Boolean = true,
    val sensiAcceleration: Boolean = true,
    val sensiX: Float = 1.25f,
    val sensiY: Float = 1.45f,
    val sensiCurveMode: SensiCurveMode = SensiCurveMode.LINEAR,
    val sensiCurveMidX: Float = 1.25f,
    val sensiCurveMidY: Float = 1.45f,
    val sensiCurveSmoothing: Int = 15,
    val sensiDeadzonePx: Float = 0.0f,
    val focusCircleSizeDp: Int = 130,
    val focusCircleOpacity: Int = 45,
    val focusCircleXPercent: Float = 0.72f,
    val focusCircleYPercent: Float = 0.56f,
    val reducedGraphicsScale: Float = 1.0f,
    val graphicsPreset: String = "EQUILIBRADO",
    val textureLodBias: Float = 0.0f,
    val gpuDriverMode: String = "DEFAULT",
    val disableVsync: Boolean = false,
    val msaa4x: Boolean = false,
    val colorMode: String = "NATURAL",
    val colorSaturation: Float = 1.0f,
    val texturaCrispPixels: Boolean = true,
    val texturaSteppedDistance: Boolean = false,
    val texturaPreserveSensiAndHud: Boolean = true,
    val texturaForceGpu: Boolean = false,
    val activeGamePackage: String = "",
    val activeGameName: String = "",
    val crosshairEnabled: Boolean = false,
    val crosshairStyle: CrosshairStyle = CrosshairStyle.CROSS,
    val crosshairColor: CrosshairColorOption = CrosshairColorOption.CYAN,
    val crosshairSizeDp: Float = 22f,
    val audioPresetLabel: String = "Passos (FPS)",
    val overlayBubbleScale: Int = 100,
    val overlayBubbleOpacity: Int = 100,
    val overlayMenuVibration: Boolean = false,
    val macroEnabled: Boolean = false,
    val macroButtonSizeDp: Int = 56,
    val macroButtonOpacity: Int = 85,
    val macroTargetXPercent: Float = 0.78f,
    val macroTargetYPercent: Float = 0.56f,
    val macroTrigger1XPercent: Float = 0.22f,
    val macroTrigger1YPercent: Float = 0.62f,
    val macroTrigger2Enabled: Boolean = false,
    val macroTrigger2XPercent: Float = 0.22f,
    val macroTrigger2YPercent: Float = 0.42f,
    val stableAimEnabled: Boolean = false,
    val stableAimPercent: Int = 50,
    val stableAimCircleSizeDp: Int = 120,
    val stableAimOpacity: Int = 40,
    val stableAimDelayMs: Int = 0,
    val stableAimXPercent: Float = 0.50f,
    val stableAimYPercent: Float = 0.50f,
    val sessionHzOverride: Int = 0,
    val isRecordingScreen: Boolean = false,
    val recordingSeconds: Int = 0
)

object FloatingOverlayBus {
    private val _state = MutableStateFlow(FloatingOverlayState())
    val state: StateFlow<FloatingOverlayState> = _state.asStateFlow()

    fun update(transform: (FloatingOverlayState) -> FloatingOverlayState) {
        _state.update(transform)
    }
}
