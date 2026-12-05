package com.example.ui.screens.audio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.PreferencesRepository
import com.example.data.model.AudioPresetType
import com.example.data.model.DeviceTelemetry
import com.example.engine.AudioEqualizerEngine
import com.example.engine.DeviceTelemetryEngine
import com.example.data.model.HudConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AudioHudUiState(
    val selectedPreset: AudioPresetType = AudioPresetType.FOOTSTEPS,
    val bandLevels: List<Int> = AudioPresetType.FOOTSTEPS.bandLevels,
    val mediaVolumeRatio: Float = 0.7f,
    val isPlayingTestCue: Boolean = false,
    val hudConfig: HudConfig = HudConfig(),
    val telemetry: DeviceTelemetry = DeviceTelemetry()
)

class AudioHudViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val audioEngine: AudioEqualizerEngine,
    private val telemetryEngine: DeviceTelemetryEngine
) : ViewModel() {

    private val _mediaVolumeRatio = MutableStateFlow(audioEngine.getMediaVolumeRatio())
    private val _isPlayingCue = MutableStateFlow(false)
    private val _telemetry = MutableStateFlow(telemetryEngine.snapshot())

    val uiState: StateFlow<AudioHudUiState> = combine(
        preferencesRepository.audioPreset,
        preferencesRepository.eqBands,
        _mediaVolumeRatio,
        _isPlayingCue,
        preferencesRepository.hudConfig,
        _telemetry
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        AudioHudUiState(
            selectedPreset = values[0] as AudioPresetType,
            bandLevels = values[1] as List<Int>,
            mediaVolumeRatio = values[2] as Float,
            isPlayingTestCue = values[3] as Boolean,
            hudConfig = values[4] as HudConfig,
            telemetry = values[5] as DeviceTelemetry
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AudioHudUiState(mediaVolumeRatio = audioEngine.getMediaVolumeRatio())
    )

    init {
        viewModelScope.launch {
            while (true) {
                _telemetry.value = telemetryEngine.snapshot()
                _mediaVolumeRatio.value = audioEngine.getMediaVolumeRatio()
                delay(2500L)
            }
        }
    }

    fun selectPreset(preset: AudioPresetType) {
        viewModelScope.launch {
            preferencesRepository.setAudioPreset(preset, preset.bandLevels)
        }
    }

    fun updateBand(index: Int, valueMillibels: Int) {
        viewModelScope.launch {
            val current = uiState.value.bandLevels.toMutableList()
            if (index in current.indices) {
                current[index] = valueMillibels.coerceIn(-900, 900)
                preferencesRepository.setAudioPreset(AudioPresetType.CUSTOM, current)
            }
        }
    }

    fun setVolumeRatio(ratio: Float) {
        _mediaVolumeRatio.value = ratio
        audioEngine.setMediaVolumeRatio(ratio)
    }

    fun playTestAudioCue() {
        if (_isPlayingCue.value) return
        viewModelScope.launch {
            _isPlayingCue.value = true
            audioEngine.playTestFootstepCue(uiState.value.bandLevels)
            _isPlayingCue.value = false
        }
    }

    fun updateHudConfig(config: HudConfig) {
        viewModelScope.launch {
            preferencesRepository.updateHudConfig(config)
        }
    }
}
