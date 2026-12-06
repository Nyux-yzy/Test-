package com.example.overlay

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class TouchAreaMode(val label: String) {
    FULL_SCREEN("Tela inteira"),
    LEFT_SIDE("Lado esquerdo"),
    RIGHT_SIDE("Lado direito")
}

data class FloatingOverlayState(
    val isServiceRunning: Boolean = false,
    val isBubbleVisible: Boolean = false,
    val alwaysShowBubble: Boolean = false,
    val autoGameSpaceMode: Boolean = true,
    val autoExpandOnGameOpen: Boolean = false,
    val isMenuExpanded: Boolean = false,
    val isDragAdjustOpen: Boolean = false,
    val isResolutionPanelOpen: Boolean = false,
    val performanceMode: String = "Turbo Pro",
    val focusModeEnabled: Boolean = true,
    val touchBoostEnabled: Boolean = true,
    val dragBoostEnabled: Boolean = true,
    val dragBoostIntensity: Float = 2.0f,
    val dragPercent: Int = 50,
    val dragCircleSizeDp: Int = 120,
    val dragCircleOpacity: Int = 40,
    val dragCirclePosX: Int = Int.MIN_VALUE,
    val dragCirclePosY: Int = Int.MIN_VALUE,
    val touchAreaMode: TouchAreaMode = TouchAreaMode.FULL_SCREEN,
    val touchZoneApiEnabled: Boolean = false,
    val showTouchZoneBorder: Boolean = true,
    val sensiX: Float = 1.25f,
    val sensiY: Float = 1.45f,
    val reducedGraphicsScale: Float = 1.0f,
    val texturaCrispPixels: Boolean = true,
    val texturaSteppedDistance: Boolean = false,
    val texturaPreserveSensiAndHud: Boolean = true,
    val texturaForceGpu: Boolean = true,
    val activeGamePackage: String = "",
    val activeGameName: String = "",
    val crosshairEnabled: Boolean = false,
    val crosshairStyle: CrosshairStyle = CrosshairStyle.CROSS,
    val crosshairColor: CrosshairColorOption = CrosshairColorOption.CYAN,
    val crosshairSizeDp: Float = 22f,
    val audioPresetLabel: String = "Passos (FPS)"
)

object FloatingOverlayBus {
    private val _state = MutableStateFlow(FloatingOverlayState())
    val state: StateFlow<FloatingOverlayState> = _state.asStateFlow()

    fun update(transform: (FloatingOverlayState) -> FloatingOverlayState) {
        _state.update(transform)
    }
}
