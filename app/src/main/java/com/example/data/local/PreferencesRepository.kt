package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppLanguageOption
import com.example.data.model.AudioPresetType
import com.example.data.model.GpuOptimizationConfig
import com.example.data.model.GraphicsConsoleConfig
import com.example.data.model.HudConfig
import com.example.data.model.SavedResolutionState
import com.example.data.model.TexturaLeveConfig
import com.example.data.model.TextureDetailLevel
import com.example.data.model.TouchMappingProfile
import com.example.data.model.NexoraSavedProfile
import com.example.overlay.SensiCurveMode
import com.example.overlay.TouchAreaMode
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.nexoraDataStore: DataStore<Preferences> by preferencesDataStore(name = "nexora_prefs")

data class InitialOverlayPrefsSnapshot(
    val autoGameSpaceMode: Boolean,
    val autoExpandOnGameOpen: Boolean,
    val sensiEnabled: Boolean,
    val sensiAcceleration: Boolean,
    val sensiX: Float,
    val sensiY: Float,
    val sensiCurveMode: SensiCurveMode,
    val sensiCurveMidX: Float,
    val sensiCurveMidY: Float,
    val sensiCurveSmoothing: Int,
    val sensiDeadzonePx: Float,
    val dragBoostEnabled: Boolean,
    val dragBoostIntensity: Float,
    val dragPercent: Int,
    val dragCircleSizeDp: Int,
    val dragCircleOpacity: Int,
    val dragCircleXPercent: Float,
    val dragCircleYPercent: Float,
    val touchAreaMode: TouchAreaMode,
    val touchZoneApiEnabled: Boolean,
    val showTouchZoneBorder: Boolean,
    val reducedGraphicsScale: Float,
    val texturaLeveConfig: TexturaLeveConfig,
    val overlayBubbleScale: Int,
    val overlayBubbleOpacity: Int,
    val overlayMenuVibration: Boolean,
    val macroEnabled: Boolean,
    val macroButtonSizeDp: Int,
    val macroButtonOpacity: Int,
    val macroTargetXPercent: Float,
    val macroTargetYPercent: Float,
    val macroTrigger1XPercent: Float,
    val macroTrigger1YPercent: Float,
    val macroTrigger2Enabled: Boolean,
    val macroTrigger2XPercent: Float,
    val macroTrigger2YPercent: Float,
    val stableAimEnabled: Boolean,
    val stableAimPercent: Int,
    val stableAimCircleSizeDp: Int,
    val stableAimOpacity: Int,
    val stableAimDelayMs: Int,
    val stableAimXPercent: Float,
    val stableAimYPercent: Float,
    val focusCircleSizeDp: Int,
    val focusCircleOpacity: Int,
    val focusCircleXPercent: Float,
    val focusCircleYPercent: Float,
    val graphicsConsoleConfig: GraphicsConsoleConfig,
    val savedResolutionState: SavedResolutionState,
    val isResolutionOverridden: Boolean
)

class PreferencesRepository(private val context: Context) {

    companion object {
        private val sharedJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = false
        }
    }

    private val json: Json get() = sharedJson

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val AUDIO_PRESET = stringPreferencesKey("audio_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands_csv")
        val HUD_SHOW_FPS = booleanPreferencesKey("hud_show_fps")
        val HUD_SHOW_TEMP = booleanPreferencesKey("hud_show_temp")
        val HUD_SHOW_PING = booleanPreferencesKey("hud_show_ping")
        val HUD_SHOW_BATTERY = booleanPreferencesKey("hud_show_battery")
        val HUD_SHOW_RAM = booleanPreferencesKey("hud_show_ram")
        val HUD_COMPACT = booleanPreferencesKey("hud_compact")
        val LAST_BOOST_TIMESTAMP = stringPreferencesKey("last_boost_ts")
        val BOOST_COUNT = intPreferencesKey("boost_count")
        val SENSI_X = floatPreferencesKey("sensi_x")
        val SENSI_Y = floatPreferencesKey("sensi_y")
        val DRAG_BOOST_ENABLED = booleanPreferencesKey("drag_boost_enabled")
        val DRAG_BOOST_INTENSITY = floatPreferencesKey("drag_boost_intensity")
        val DRAG_PERCENT = intPreferencesKey("drag_percent")
        val DRAG_CIRCLE_SIZE_DP = intPreferencesKey("drag_circle_size_dp")
        val DRAG_CIRCLE_OPACITY = intPreferencesKey("drag_circle_opacity")
        val TOUCH_AREA_MODE = stringPreferencesKey("touch_area_mode")
        val TOUCH_ZONE_API_ENABLED = booleanPreferencesKey("touch_zone_api_enabled")
        val SHOW_TOUCH_ZONE_BORDER = booleanPreferencesKey("show_touch_zone_border")
        val REDUCED_GRAPHICS_SCALE = floatPreferencesKey("reduced_graphics_scale")
        val AUTO_GAME_SPACE_MODE = booleanPreferencesKey("auto_game_space_mode")
        val AUTO_EXPAND_ON_GAME_OPEN = booleanPreferencesKey("auto_expand_on_game_open")
        val CONSOLE_LAYOUT_MODE = booleanPreferencesKey("console_layout_mode")
        val TEXTURA_ENABLED = booleanPreferencesKey("textura_enabled")
        val TEXTURA_DETAIL = stringPreferencesKey("textura_detail")
        val TEXTURA_CRISP_PIXELS = booleanPreferencesKey("textura_crisp_pixels")
        val TEXTURA_STEPPED_DISTANCE = booleanPreferencesKey("textura_stepped_distance")
        val TEXTURA_PRESERVE_SENSI_HUD = booleanPreferencesKey("textura_preserve_sensi_hud")
        val TEXTURA_FORCE_GPU = booleanPreferencesKey("textura_force_gpu")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SHIZUKU_ACTIVE_SECONDS = longPreferencesKey("shizuku_active_seconds")
        val SAVED_PROFILES_JSON = stringPreferencesKey("saved_profiles_json")
        val ACTIVE_SAVED_PROFILE_ID = stringPreferencesKey("active_saved_profile_id")
        val VISUAL_TOKEN_ID = stringPreferencesKey("visual_token_id")
        val TOUCH_MAPPING_PROFILES_JSON = stringPreferencesKey("touch_mapping_profiles_json")
        val ACTIVE_TOUCH_MAPPING_ID = stringPreferencesKey("active_touch_mapping_id")
        val RESOLUTION_STATE_JSON = stringPreferencesKey("resolution_state_json")
        val GPU_OPT_CONFIG_JSON = stringPreferencesKey("gpu_opt_config_json")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val IS_RESOLUTION_OVERRIDDEN = booleanPreferencesKey("is_resolution_overridden")
        val OVERLAY_BUBBLE_SCALE = intPreferencesKey("overlay_bubble_scale")
        val OVERLAY_BUBBLE_OPACITY = intPreferencesKey("overlay_bubble_opacity")
        val OVERLAY_MENU_VIBRATION = booleanPreferencesKey("overlay_menu_vibration")
        val MACRO_ENABLED = booleanPreferencesKey("macro_enabled")
        val MACRO_BUTTON_SIZE_DP = intPreferencesKey("macro_button_size_dp")
        val MACRO_BUTTON_OPACITY = intPreferencesKey("macro_button_opacity")
        val MACRO_TARGET_X_PCT = floatPreferencesKey("macro_target_x_pct")
        val MACRO_TARGET_Y_PCT = floatPreferencesKey("macro_target_y_pct")
        val MACRO_TRIG1_X_PCT = floatPreferencesKey("macro_trig1_x_pct")
        val MACRO_TRIG1_Y_PCT = floatPreferencesKey("macro_trig1_y_pct")
        val MACRO_TRIG2_ENABLED = booleanPreferencesKey("macro_trig2_enabled")
        val MACRO_TRIG2_X_PCT = floatPreferencesKey("macro_trig2_x_pct")
        val MACRO_TRIG2_Y_PCT = floatPreferencesKey("macro_trig2_y_pct")
        val STABLE_AIM_ENABLED = booleanPreferencesKey("stable_aim_enabled")
        val STABLE_AIM_PERCENT = intPreferencesKey("stable_aim_percent")
        val STABLE_AIM_SIZE_DP = intPreferencesKey("stable_aim_size_dp")
        val STABLE_AIM_OPACITY = intPreferencesKey("stable_aim_opacity")
        val STABLE_AIM_DELAY_MS = intPreferencesKey("stable_aim_delay_ms")
        val GRAPHICS_CONSOLE_JSON = stringPreferencesKey("graphics_console_json")
        val GAME_LEVE_MODE_ENABLED = booleanPreferencesKey("game_leve_mode_enabled")
        val GAME_LEVE_SCALE_PCT = intPreferencesKey("game_leve_scale_pct")
        val SENSI_ENABLED = booleanPreferencesKey("sensi_enabled")
        val SENSI_ACCELERATION = booleanPreferencesKey("sensi_acceleration")
        val SENSI_CURVE_MODE = intPreferencesKey("sensi_curve_mode")
        val SENSI_CURVE_MID_X = floatPreferencesKey("sensi_curve_mid_x")
        val SENSI_CURVE_MID_Y = floatPreferencesKey("sensi_curve_mid_y")
        val SENSI_CURVE_SMOOTHING = intPreferencesKey("sensi_curve_smoothing")
        val SENSI_DEADZONE_PX = floatPreferencesKey("sensi_deadzone_px")
        val FOCUS_CIRCLE_SIZE_DP = intPreferencesKey("focus_circle_size_dp")
        val FOCUS_CIRCLE_OPACITY = intPreferencesKey("focus_circle_opacity")
        val FOCUS_CIRCLE_X_PCT = floatPreferencesKey("focus_circle_x_pct")
        val FOCUS_CIRCLE_Y_PCT = floatPreferencesKey("focus_circle_y_pct")
        val DRAG_CIRCLE_X_PCT = floatPreferencesKey("drag_circle_x_pct")
        val DRAG_CIRCLE_Y_PCT = floatPreferencesKey("drag_circle_y_pct")
        val STABLE_AIM_X_PCT = floatPreferencesKey("stable_aim_x_pct")
        val STABLE_AIM_Y_PCT = floatPreferencesKey("stable_aim_y_pct")
    }

    val themeMode: Flow<ThemeMode> = context.nexoraDataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name
        runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.DARK)
    }

    val dynamicColor: Flow<Boolean> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.DYNAMIC_COLOR] ?: false
    }

    val audioPreset: Flow<AudioPresetType> = context.nexoraDataStore.data.map { prefs ->
        val raw = prefs[Keys.AUDIO_PRESET] ?: AudioPresetType.FOOTSTEPS.name
        runCatching { AudioPresetType.valueOf(raw) }.getOrDefault(AudioPresetType.FOOTSTEPS)
    }

    val eqBands: Flow<List<Int>> = context.nexoraDataStore.data.map { prefs ->
        val csv = prefs[Keys.EQ_BANDS]
        if (csv.isNullOrBlank()) {
            AudioPresetType.FOOTSTEPS.bandLevels
        } else {
            val parsed = csv.split(",").mapNotNull { it.toIntOrNull() }
            if (parsed.size == 5) parsed else AudioPresetType.FOOTSTEPS.bandLevels
        }
    }

    val hudConfig: Flow<HudConfig> = context.nexoraDataStore.data.map { prefs ->
        HudConfig(
            showFps = prefs[Keys.HUD_SHOW_FPS] ?: true,
            showTemp = prefs[Keys.HUD_SHOW_TEMP] ?: true,
            showPing = prefs[Keys.HUD_SHOW_PING] ?: true,
            showBattery = prefs[Keys.HUD_SHOW_BATTERY] ?: true,
            showRam = prefs[Keys.HUD_SHOW_RAM] ?: false,
            compactMode = prefs[Keys.HUD_COMPACT] ?: false
        )
    }

    val boostCount: Flow<Int> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.BOOST_COUNT] ?: 0
    }

    val sensiX: Flow<Float> = context.nexoraDataStore.data.map { prefs ->
        (prefs[Keys.SENSI_X] ?: 1.25f).coerceIn(0.5f, 5.0f)
    }

    val sensiY: Flow<Float> = context.nexoraDataStore.data.map { prefs ->
        (prefs[Keys.SENSI_Y] ?: 1.45f).coerceIn(0.5f, 5.0f)
    }

    val dragBoostEnabled: Flow<Boolean> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.DRAG_BOOST_ENABLED] ?: true
    }

    val dragBoostIntensity: Flow<Float> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.DRAG_BOOST_INTENSITY] ?: 2.0f
    }

    val dragPercent: Flow<Int> = context.nexoraDataStore.data.map { prefs ->
        (prefs[Keys.DRAG_PERCENT] ?: 50).coerceIn(0, 100)
    }

    val dragCircleSizeDp: Flow<Int> = context.nexoraDataStore.data.map { prefs ->
        (prefs[Keys.DRAG_CIRCLE_SIZE_DP] ?: 120).coerceIn(60, 220)
    }

    val dragCircleOpacity: Flow<Int> = context.nexoraDataStore.data.map { prefs ->
        (prefs[Keys.DRAG_CIRCLE_OPACITY] ?: 40).coerceIn(10, 100)
    }

    val dragCircleXPct: Flow<Float> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.DRAG_CIRCLE_X_PCT] ?: -1f
    }

    val dragCircleYPct: Flow<Float> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.DRAG_CIRCLE_Y_PCT] ?: -1f
    }

    suspend fun setDragCirclePositionPct(xPct: Float, yPct: Float) {
        context.nexoraDataStore.edit {
            it[Keys.DRAG_CIRCLE_X_PCT] = xPct.coerceIn(0.05f, 0.95f)
            it[Keys.DRAG_CIRCLE_Y_PCT] = yPct.coerceIn(0.08f, 0.92f)
        }
    }

    val touchAreaMode: Flow<TouchAreaMode> = context.nexoraDataStore.data.map { prefs ->
        val raw = prefs[Keys.TOUCH_AREA_MODE] ?: TouchAreaMode.FULL_SCREEN.name
        runCatching { TouchAreaMode.valueOf(raw) }.getOrDefault(TouchAreaMode.FULL_SCREEN)
    }

    val touchZoneApiEnabled: Flow<Boolean> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.TOUCH_ZONE_API_ENABLED] ?: false
    }

    val showTouchZoneBorder: Flow<Boolean> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.SHOW_TOUCH_ZONE_BORDER] ?: false
    }

    val reducedGraphicsScale: Flow<Float> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.REDUCED_GRAPHICS_SCALE] ?: 1.0f
    }

    val autoGameSpaceMode: Flow<Boolean> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.AUTO_GAME_SPACE_MODE] ?: false
    }

    val autoExpandOnGameOpen: Flow<Boolean> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.AUTO_EXPAND_ON_GAME_OPEN] ?: false
    }

    val consoleLayoutMode: Flow<Boolean> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.CONSOLE_LAYOUT_MODE] ?: true
    }

    val onboardingCompleted: Flow<Boolean> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_COMPLETED] ?: false
    }

    val texturaLeveConfig: Flow<TexturaLeveConfig> = context.nexoraDataStore.data.map { prefs ->
        val detailName = prefs[Keys.TEXTURA_DETAIL] ?: TextureDetailLevel.ORIGINAL.name
        val detail = runCatching { TextureDetailLevel.valueOf(detailName) }
            .getOrDefault(TextureDetailLevel.ORIGINAL)
        TexturaLeveConfig(
            enabled = prefs[Keys.TEXTURA_ENABLED] ?: false,
            detailLevel = detail,
            crispPixels = prefs[Keys.TEXTURA_CRISP_PIXELS] ?: true,
            steppedDistance = prefs[Keys.TEXTURA_STEPPED_DISTANCE] ?: false,
            preserveSensiAndHud = prefs[Keys.TEXTURA_PRESERVE_SENSI_HUD] ?: true,
            forceGpuDriver = prefs[Keys.TEXTURA_FORCE_GPU] ?: false
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.nexoraDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.nexoraDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAudioPreset(preset: AudioPresetType, bands: List<Int> = preset.bandLevels) {
        context.nexoraDataStore.edit {
            it[Keys.AUDIO_PRESET] = preset.name
            it[Keys.EQ_BANDS] = bands.joinToString(",")
        }
    }

    suspend fun updateHudConfig(config: HudConfig) {
        context.nexoraDataStore.edit {
            it[Keys.HUD_SHOW_FPS] = config.showFps
            it[Keys.HUD_SHOW_TEMP] = config.showTemp
            it[Keys.HUD_SHOW_PING] = config.showPing
            it[Keys.HUD_SHOW_BATTERY] = config.showBattery
            it[Keys.HUD_SHOW_RAM] = config.showRam
            it[Keys.HUD_COMPACT] = config.compactMode
        }
    }

    suspend fun recordBoost() {
        context.nexoraDataStore.edit {
            val current = it[Keys.BOOST_COUNT] ?: 0
            it[Keys.BOOST_COUNT] = current + 1
            it[Keys.LAST_BOOST_TIMESTAMP] = System.currentTimeMillis().toString()
        }
    }

    suspend fun setSensiXY(x: Float, y: Float) {
        context.nexoraDataStore.edit {
            it[Keys.SENSI_X] = Math.max(0.5f, Math.min(5.0f, x))
            it[Keys.SENSI_Y] = Math.max(0.5f, Math.min(5.0f, y))
        }
    }

    suspend fun setDragBoostConfig(enabled: Boolean, intensity: Float) {
        val safeIntensity = Math.max(1.0f, Math.min(3.0f, intensity))
        val pct = ((safeIntensity - 1.0f) * 50f).toInt().coerceIn(0, 100)
        context.nexoraDataStore.edit {
            it[Keys.DRAG_BOOST_ENABLED] = enabled
            it[Keys.DRAG_BOOST_INTENSITY] = safeIntensity
            it[Keys.DRAG_PERCENT] = pct
        }
    }

    suspend fun setDragPanelConfig(
        enabled: Boolean,
        dragPercent: Int,
        circleSizeDp: Int,
        circleOpacity: Int
    ) {
        val safePct = dragPercent.coerceIn(0, 100)
        val safeSize = circleSizeDp.coerceIn(60, 220)
        val safeOpacity = circleOpacity.coerceIn(10, 100)
        val intensity = 1.0f + (safePct / 100f) * 2.0f
        context.nexoraDataStore.edit {
            it[Keys.DRAG_BOOST_ENABLED] = enabled
            it[Keys.DRAG_PERCENT] = safePct
            it[Keys.DRAG_BOOST_INTENSITY] = intensity
            it[Keys.DRAG_CIRCLE_SIZE_DP] = safeSize
            it[Keys.DRAG_CIRCLE_OPACITY] = safeOpacity
        }
    }

    suspend fun setTouchAreaMode(mode: TouchAreaMode) {
        context.nexoraDataStore.edit {
            it[Keys.TOUCH_AREA_MODE] = mode.name
        }
    }

    suspend fun setTouchZoneApiEnabled(enabled: Boolean) {
        context.nexoraDataStore.edit {
            it[Keys.TOUCH_ZONE_API_ENABLED] = enabled
        }
    }

    suspend fun setShowTouchZoneBorder(enabled: Boolean) {
        context.nexoraDataStore.edit {
            it[Keys.SHOW_TOUCH_ZONE_BORDER] = enabled
        }
    }

    suspend fun setReducedGraphicsScale(scaleFactor: Float) {
        context.nexoraDataStore.edit {
            it[Keys.REDUCED_GRAPHICS_SCALE] = scaleFactor.coerceIn(0.30f, 1.0f)
        }
    }

    suspend fun setAutoGameSpaceConfig(autoMode: Boolean, autoExpand: Boolean) {
        context.nexoraDataStore.edit {
            it[Keys.AUTO_GAME_SPACE_MODE] = autoMode
            it[Keys.AUTO_EXPAND_ON_GAME_OPEN] = autoExpand
        }
    }

    suspend fun setConsoleLayoutMode(enabled: Boolean) {
        context.nexoraDataStore.edit {
            it[Keys.CONSOLE_LAYOUT_MODE] = enabled
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.nexoraDataStore.edit {
            it[Keys.ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun setTexturaLeveConfig(config: TexturaLeveConfig) {
        context.nexoraDataStore.edit {
            it[Keys.TEXTURA_ENABLED] = config.enabled
            it[Keys.TEXTURA_DETAIL] = config.detailLevel.name
            it[Keys.TEXTURA_CRISP_PIXELS] = config.crispPixels
            it[Keys.TEXTURA_STEPPED_DISTANCE] = config.steppedDistance
            it[Keys.TEXTURA_PRESERVE_SENSI_HUD] = config.preserveSensiAndHud
            it[Keys.TEXTURA_FORCE_GPU] = config.forceGpuDriver
            it[Keys.REDUCED_GRAPHICS_SCALE] = if (config.enabled) config.detailLevel.scaleFactor else 1.0f
        }
    }

    val shizukuActiveSeconds: Flow<Long> = context.nexoraDataStore.data.map { prefs ->
        (prefs[Keys.SHIZUKU_ACTIVE_SECONDS] ?: 0L).coerceAtLeast(0L)
    }

    suspend fun saveShizukuActiveSeconds(totalSeconds: Long) {
        context.nexoraDataStore.edit {
            it[Keys.SHIZUKU_ACTIVE_SECONDS] = totalSeconds.coerceAtLeast(0L)
        }
    }

    val visualTokenId: Flow<String> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.VISUAL_TOKEN_ID] ?: ""
    }

    suspend fun ensureVisualTokenId(forceRotate: Boolean = false): String {
        val current = visualTokenId.first()
        if (!forceRotate && current.isNotBlank()) return current
        val generated = "ZYN-${UUID.randomUUID().toString().replace("-", "").take(8).uppercase().chunked(4).joinToString("-")}"
        context.nexoraDataStore.edit { it[Keys.VISUAL_TOKEN_ID] = generated }
        return generated
    }

    val savedProfiles: Flow<List<NexoraSavedProfile>> = context.nexoraDataStore.data.map { prefs ->
        val raw = prefs[Keys.SAVED_PROFILES_JSON].orEmpty()
        if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<NexoraSavedProfile>>(raw) }.getOrDefault(emptyList())
        }
    }

    val activeSavedProfileId: Flow<String> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_SAVED_PROFILE_ID].orEmpty()
    }

    suspend fun upsertSavedProfile(profile: NexoraSavedProfile, setActive: Boolean = true) {
        context.nexoraDataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_PROFILES_JSON]?.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { json.decodeFromString<List<NexoraSavedProfile>>(raw) }.getOrDefault(emptyList())
            } ?: emptyList()
            val updated = current.filterNot { it.id == profile.id } + profile
            prefs[Keys.SAVED_PROFILES_JSON] = json.encodeToString(updated)
            if (setActive) {
                prefs[Keys.ACTIVE_SAVED_PROFILE_ID] = profile.id
            }
        }
    }

    suspend fun mergeImportedProfiles(imported: List<NexoraSavedProfile>) {
        if (imported.isEmpty()) return
        context.nexoraDataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_PROFILES_JSON]?.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { json.decodeFromString<List<NexoraSavedProfile>>(raw) }.getOrDefault(emptyList())
            } ?: emptyList()
            val map = LinkedHashMap<String, NexoraSavedProfile>()
            current.forEach { map[it.id] = it }
            imported.forEach { map[it.id] = it }
            prefs[Keys.SAVED_PROFILES_JSON] = json.encodeToString(map.values.toList())
        }
    }

    suspend fun deleteSavedProfile(profileId: String) {
        context.nexoraDataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_PROFILES_JSON]?.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { json.decodeFromString<List<NexoraSavedProfile>>(raw) }.getOrDefault(emptyList())
            } ?: emptyList()
            val updated = current.filterNot { it.id == profileId }
            prefs[Keys.SAVED_PROFILES_JSON] = json.encodeToString(updated)
            if (prefs[Keys.ACTIVE_SAVED_PROFILE_ID] == profileId) {
                prefs[Keys.ACTIVE_SAVED_PROFILE_ID] = updated.firstOrNull()?.id.orEmpty()
            }
        }
    }

    suspend fun setActiveSavedProfileId(profileId: String) {
        context.nexoraDataStore.edit { it[Keys.ACTIVE_SAVED_PROFILE_ID] = profileId }
    }

    val touchMappingProfiles: Flow<List<TouchMappingProfile>> = context.nexoraDataStore.data.map { prefs ->
        val raw = prefs[Keys.TOUCH_MAPPING_PROFILES_JSON].orEmpty()
        val parsed = if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<TouchMappingProfile>>(raw) }.getOrDefault(emptyList())
        }
        parsed.ifEmpty { listOf(TouchMappingProfile.defaultProfile()) }
    }

    val activeTouchMappingId: Flow<String> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_TOUCH_MAPPING_ID] ?: TouchMappingProfile.defaultProfile().id
    }

    suspend fun upsertTouchMappingProfile(profile: TouchMappingProfile, setActive: Boolean = true) {
        context.nexoraDataStore.edit { prefs ->
            val current = prefs[Keys.TOUCH_MAPPING_PROFILES_JSON]?.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { json.decodeFromString<List<TouchMappingProfile>>(raw) }.getOrDefault(emptyList())
            }?.ifEmpty { listOf(TouchMappingProfile.defaultProfile()) } ?: listOf(TouchMappingProfile.defaultProfile())
            val sanitized = profile.copy(
                controls = profile.controls.map { ctrl ->
                    ctrl.copy(
                        xPercent = ctrl.xPercent.coerceIn(0.05f, 0.95f),
                        yPercent = ctrl.yPercent.coerceIn(0.06f, 0.94f),
                        sizePercent = ctrl.sizePercent.coerceIn(0.06f, 0.24f)
                    )
                }
            )
            val updated = current.filterNot { it.id == sanitized.id } + sanitized
            prefs[Keys.TOUCH_MAPPING_PROFILES_JSON] = json.encodeToString(updated)
            if (setActive) {
                prefs[Keys.ACTIVE_TOUCH_MAPPING_ID] = sanitized.id
            }
        }
    }

    suspend fun mergeImportedTouchMappings(imported: List<TouchMappingProfile>) {
        if (imported.isEmpty()) return
        context.nexoraDataStore.edit { prefs ->
            val current = prefs[Keys.TOUCH_MAPPING_PROFILES_JSON]?.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { json.decodeFromString<List<TouchMappingProfile>>(raw) }.getOrDefault(emptyList())
            }?.ifEmpty { listOf(TouchMappingProfile.defaultProfile()) } ?: listOf(TouchMappingProfile.defaultProfile())
            val map = LinkedHashMap<String, TouchMappingProfile>()
            current.forEach { map[it.id] = it }
            imported.forEach { prof ->
                map[prof.id] = prof.copy(
                    controls = prof.controls.map { c ->
                        c.copy(
                            xPercent = c.xPercent.coerceIn(0.05f, 0.95f),
                            yPercent = c.yPercent.coerceIn(0.06f, 0.94f),
                            sizePercent = c.sizePercent.coerceIn(0.06f, 0.24f)
                        )
                    }
                )
            }
            prefs[Keys.TOUCH_MAPPING_PROFILES_JSON] = json.encodeToString(map.values.toList())
        }
    }

    suspend fun deleteTouchMappingProfile(profileId: String) {
        context.nexoraDataStore.edit { prefs ->
            val current = prefs[Keys.TOUCH_MAPPING_PROFILES_JSON]?.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { json.decodeFromString<List<TouchMappingProfile>>(raw) }.getOrDefault(emptyList())
            } ?: listOf(TouchMappingProfile.defaultProfile())
            val updated = current.filterNot { it.id == profileId }.ifEmpty { listOf(TouchMappingProfile.defaultProfile()) }
            prefs[Keys.TOUCH_MAPPING_PROFILES_JSON] = json.encodeToString(updated)
            if (prefs[Keys.ACTIVE_TOUCH_MAPPING_ID] == profileId) {
                prefs[Keys.ACTIVE_TOUCH_MAPPING_ID] = updated.first().id
            }
        }
    }

    suspend fun setActiveTouchMappingId(profileId: String) {
        context.nexoraDataStore.edit { it[Keys.ACTIVE_TOUCH_MAPPING_ID] = profileId }
    }

    val savedResolutionState: Flow<SavedResolutionState> = context.nexoraDataStore.data.map { prefs ->
        val raw = prefs[Keys.RESOLUTION_STATE_JSON].orEmpty()
        if (raw.isBlank()) SavedResolutionState()
        else runCatching { json.decodeFromString<SavedResolutionState>(raw) }.getOrDefault(SavedResolutionState())
    }

    suspend fun setSavedResolutionState(state: SavedResolutionState) {
        context.nexoraDataStore.edit {
            it[Keys.RESOLUTION_STATE_JSON] = json.encodeToString(state)
        }
    }

    val gpuOptimizationConfig: Flow<GpuOptimizationConfig> = context.nexoraDataStore.data.map { prefs ->
        val raw = prefs[Keys.GPU_OPT_CONFIG_JSON].orEmpty()
        if (raw.isBlank()) GpuOptimizationConfig()
        else runCatching { json.decodeFromString<GpuOptimizationConfig>(raw) }.getOrDefault(GpuOptimizationConfig())
    }

    suspend fun setGpuOptimizationConfig(config: GpuOptimizationConfig) {
        context.nexoraDataStore.edit {
            it[Keys.GPU_OPT_CONFIG_JSON] = json.encodeToString(config)
        }
    }

    val notificationsEnabled: Flow<Boolean> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.NOTIFICATIONS_ENABLED] ?: true
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.nexoraDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    val appLanguage: Flow<AppLanguageOption> = context.nexoraDataStore.data.map { prefs ->
        AppLanguageOption.fromTag(prefs[Keys.APP_LANGUAGE] ?: AppLanguageOption.PT_BR.tag)
    }

    suspend fun setAppLanguage(option: AppLanguageOption) {
        context.nexoraDataStore.edit { it[Keys.APP_LANGUAGE] = option.tag }
    }

    val isResolutionOverridden: Flow<Boolean> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.IS_RESOLUTION_OVERRIDDEN] ?: false
    }

    suspend fun setResolutionOverridden(overridden: Boolean) {
        context.nexoraDataStore.edit { it[Keys.IS_RESOLUTION_OVERRIDDEN] = overridden }
    }

    val overlayBubbleScale: Flow<Int> = context.nexoraDataStore.data.map { prefs ->
        (prefs[Keys.OVERLAY_BUBBLE_SCALE] ?: 100).coerceIn(60, 150)
    }

    val overlayBubbleOpacity: Flow<Int> = context.nexoraDataStore.data.map { prefs ->
        (prefs[Keys.OVERLAY_BUBBLE_OPACITY] ?: 100).coerceIn(20, 100)
    }

    val overlayMenuVibration: Flow<Boolean> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.OVERLAY_MENU_VIBRATION] ?: false
    }

    suspend fun setOverlayAjustes(scalePct: Int, opacityPct: Int, vibration: Boolean) {
        context.nexoraDataStore.edit {
            it[Keys.OVERLAY_BUBBLE_SCALE] = scalePct.coerceIn(60, 150)
            it[Keys.OVERLAY_BUBBLE_OPACITY] = opacityPct.coerceIn(20, 100)
            it[Keys.OVERLAY_MENU_VIBRATION] = vibration
        }
    }

    val macroEnabled: Flow<Boolean> = context.nexoraDataStore.data.map { it[Keys.MACRO_ENABLED] ?: false }
    val macroButtonSizeDp: Flow<Int> = context.nexoraDataStore.data.map { (it[Keys.MACRO_BUTTON_SIZE_DP] ?: 56).coerceIn(40, 96) }
    val macroButtonOpacity: Flow<Int> = context.nexoraDataStore.data.map { (it[Keys.MACRO_BUTTON_OPACITY] ?: 85).coerceIn(20, 100) }
    val macroTargetXPct: Flow<Float> = context.nexoraDataStore.data.map { (it[Keys.MACRO_TARGET_X_PCT] ?: 0.78f).coerceIn(0.05f, 0.95f) }
    val macroTargetYPct: Flow<Float> = context.nexoraDataStore.data.map { (it[Keys.MACRO_TARGET_Y_PCT] ?: 0.56f).coerceIn(0.05f, 0.95f) }
    val macroTrig1XPct: Flow<Float> = context.nexoraDataStore.data.map { (it[Keys.MACRO_TRIG1_X_PCT] ?: 0.22f).coerceIn(0.05f, 0.95f) }
    val macroTrig1YPct: Flow<Float> = context.nexoraDataStore.data.map { (it[Keys.MACRO_TRIG1_Y_PCT] ?: 0.62f).coerceIn(0.05f, 0.95f) }
    val macroTrig2Enabled: Flow<Boolean> = context.nexoraDataStore.data.map { it[Keys.MACRO_TRIG2_ENABLED] ?: false }
    val macroTrig2XPct: Flow<Float> = context.nexoraDataStore.data.map { (it[Keys.MACRO_TRIG2_X_PCT] ?: 0.22f).coerceIn(0.05f, 0.95f) }
    val macroTrig2YPct: Flow<Float> = context.nexoraDataStore.data.map { (it[Keys.MACRO_TRIG2_Y_PCT] ?: 0.42f).coerceIn(0.05f, 0.95f) }

    suspend fun setMacroConfig(
        enabled: Boolean,
        buttonSizeDp: Int,
        opacityPct: Int,
        targetXPct: Float,
        targetYPct: Float,
        trig1XPct: Float,
        trig1YPct: Float,
        trig2Enabled: Boolean,
        trig2XPct: Float,
        trig2YPct: Float
    ) {
        context.nexoraDataStore.edit {
            it[Keys.MACRO_ENABLED] = enabled
            it[Keys.MACRO_BUTTON_SIZE_DP] = buttonSizeDp.coerceIn(40, 96)
            it[Keys.MACRO_BUTTON_OPACITY] = opacityPct.coerceIn(20, 100)
            it[Keys.MACRO_TARGET_X_PCT] = targetXPct.coerceIn(0.05f, 0.95f)
            it[Keys.MACRO_TARGET_Y_PCT] = targetYPct.coerceIn(0.05f, 0.95f)
            it[Keys.MACRO_TRIG1_X_PCT] = trig1XPct.coerceIn(0.05f, 0.95f)
            it[Keys.MACRO_TRIG1_Y_PCT] = trig1YPct.coerceIn(0.05f, 0.95f)
            it[Keys.MACRO_TRIG2_ENABLED] = trig2Enabled
            it[Keys.MACRO_TRIG2_X_PCT] = trig2XPct.coerceIn(0.05f, 0.95f)
            it[Keys.MACRO_TRIG2_Y_PCT] = trig2YPct.coerceIn(0.05f, 0.95f)
        }
    }

    val stableAimEnabled: Flow<Boolean> = context.nexoraDataStore.data.map { it[Keys.STABLE_AIM_ENABLED] ?: false }
    val stableAimPercent: Flow<Int> = context.nexoraDataStore.data.map { (it[Keys.STABLE_AIM_PERCENT] ?: 50).coerceIn(0, 100) }
    val stableAimSizeDp: Flow<Int> = context.nexoraDataStore.data.map { (it[Keys.STABLE_AIM_SIZE_DP] ?: 120).coerceIn(60, 220) }
    val stableAimOpacity: Flow<Int> = context.nexoraDataStore.data.map { (it[Keys.STABLE_AIM_OPACITY] ?: 40).coerceIn(10, 100) }
    val stableAimDelayMs: Flow<Int> = context.nexoraDataStore.data.map { (it[Keys.STABLE_AIM_DELAY_MS] ?: 0).coerceIn(0, 300) }
    val stableAimXPct: Flow<Float> = context.nexoraDataStore.data.map { (it[Keys.STABLE_AIM_X_PCT] ?: 0.50f).coerceIn(0.08f, 0.92f) }
    val stableAimYPct: Flow<Float> = context.nexoraDataStore.data.map { (it[Keys.STABLE_AIM_Y_PCT] ?: 0.50f).coerceIn(0.10f, 0.90f) }

    suspend fun setStableAimConfig(
        enabled: Boolean,
        percent: Int,
        circleSizeDp: Int,
        opacityPct: Int,
        delayMs: Int,
        xPct: Float? = null,
        yPct: Float? = null
    ) {
        context.nexoraDataStore.edit {
            it[Keys.STABLE_AIM_ENABLED] = enabled
            it[Keys.STABLE_AIM_PERCENT] = percent.coerceIn(0, 100)
            it[Keys.STABLE_AIM_SIZE_DP] = circleSizeDp.coerceIn(60, 220)
            it[Keys.STABLE_AIM_OPACITY] = opacityPct.coerceIn(10, 100)
            it[Keys.STABLE_AIM_DELAY_MS] = delayMs.coerceIn(0, 300)
            if (xPct != null) it[Keys.STABLE_AIM_X_PCT] = xPct.coerceIn(0.08f, 0.92f)
            if (yPct != null) it[Keys.STABLE_AIM_Y_PCT] = yPct.coerceIn(0.10f, 0.90f)
        }
    }

    val graphicsConsoleConfig: Flow<GraphicsConsoleConfig> = context.nexoraDataStore.data.map { prefs ->
        val raw = prefs[Keys.GRAPHICS_CONSOLE_JSON].orEmpty()
        if (raw.isBlank()) GraphicsConsoleConfig()
        else runCatching { json.decodeFromString<GraphicsConsoleConfig>(raw) }.getOrDefault(GraphicsConsoleConfig())
    }

    suspend fun setGraphicsConsoleConfig(config: GraphicsConsoleConfig) {
        context.nexoraDataStore.edit {
            it[Keys.GRAPHICS_CONSOLE_JSON] = json.encodeToString(config)
        }
    }

    val modoLeveEnabled: Flow<Boolean> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.GAME_LEVE_MODE_ENABLED] ?: false
    }

    val modoLeveScalePct: Flow<Int> = context.nexoraDataStore.data.map { prefs ->
        (prefs[Keys.GAME_LEVE_SCALE_PCT] ?: 70).coerceIn(30, 90)
    }

    suspend fun setModoLeveConfig(enabled: Boolean, scalePct: Int) {
        context.nexoraDataStore.edit {
            it[Keys.GAME_LEVE_MODE_ENABLED] = enabled
            it[Keys.GAME_LEVE_SCALE_PCT] = scalePct.coerceIn(30, 90)
        }
    }

    val sensiEnabled: Flow<Boolean> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.SENSI_ENABLED] ?: true
    }

    val sensiAcceleration: Flow<Boolean> = context.nexoraDataStore.data.map { prefs ->
        prefs[Keys.SENSI_ACCELERATION] ?: true
    }

    val sensiCurveMode: Flow<SensiCurveMode> = context.nexoraDataStore.data.map { prefs ->
        SensiCurveMode.fromCode(prefs[Keys.SENSI_CURVE_MODE] ?: SensiCurveMode.LINEAR.code)
    }

    val sensiCurveMidX: Flow<Float> = context.nexoraDataStore.data.map { prefs ->
        (prefs[Keys.SENSI_CURVE_MID_X] ?: 1.25f).coerceIn(0.5f, 5.0f)
    }

    val sensiCurveMidY: Flow<Float> = context.nexoraDataStore.data.map { prefs ->
        (prefs[Keys.SENSI_CURVE_MID_Y] ?: 1.45f).coerceIn(0.5f, 5.0f)
    }

    val sensiCurveSmoothing: Flow<Int> = context.nexoraDataStore.data.map { prefs ->
        (prefs[Keys.SENSI_CURVE_SMOOTHING] ?: 15).coerceIn(0, 100)
    }

    val sensiDeadzonePx: Flow<Float> = context.nexoraDataStore.data.map { prefs ->
        (prefs[Keys.SENSI_DEADZONE_PX] ?: 0.0f).coerceIn(0.0f, 4.0f)
    }

    val focusCircleSizeDp: Flow<Int> = context.nexoraDataStore.data.map { prefs ->
        (prefs[Keys.FOCUS_CIRCLE_SIZE_DP] ?: 130).coerceIn(60, 240)
    }

    val focusCircleOpacity: Flow<Int> = context.nexoraDataStore.data.map { prefs ->
        (prefs[Keys.FOCUS_CIRCLE_OPACITY] ?: 45).coerceIn(10, 100)
    }

    val focusCircleXPct: Flow<Float> = context.nexoraDataStore.data.map { prefs ->
        (prefs[Keys.FOCUS_CIRCLE_X_PCT] ?: 0.72f).coerceIn(0.10f, 0.90f)
    }

    val focusCircleYPct: Flow<Float> = context.nexoraDataStore.data.map { prefs ->
        (prefs[Keys.FOCUS_CIRCLE_Y_PCT] ?: 0.56f).coerceIn(0.12f, 0.88f)
    }

    suspend fun setSensiFlags(enabled: Boolean, acceleration: Boolean) {
        context.nexoraDataStore.edit {
            it[Keys.SENSI_ENABLED] = enabled
            it[Keys.SENSI_ACCELERATION] = acceleration
        }
    }

    suspend fun setSensiCurveConfig(
        mode: SensiCurveMode,
        midX: Float,
        midY: Float,
        smoothing: Int,
        deadzonePx: Float
    ) {
        context.nexoraDataStore.edit {
            it[Keys.SENSI_CURVE_MODE] = mode.code
            it[Keys.SENSI_CURVE_MID_X] = midX.coerceIn(0.5f, 5.0f)
            it[Keys.SENSI_CURVE_MID_Y] = midY.coerceIn(0.5f, 5.0f)
            it[Keys.SENSI_CURVE_SMOOTHING] = smoothing.coerceIn(0, 100)
            it[Keys.SENSI_DEADZONE_PX] = deadzonePx.coerceIn(0.0f, 4.0f)
        }
    }

    suspend fun setFocusCircleConfig(
        sizeDp: Int,
        opacityPct: Int,
        xPct: Float? = null,
        yPct: Float? = null
    ) {
        context.nexoraDataStore.edit {
            it[Keys.FOCUS_CIRCLE_SIZE_DP] = sizeDp.coerceIn(60, 240)
            it[Keys.FOCUS_CIRCLE_OPACITY] = opacityPct.coerceIn(10, 100)
            if (xPct != null) it[Keys.FOCUS_CIRCLE_X_PCT] = xPct.coerceIn(0.10f, 0.90f)
            if (yPct != null) it[Keys.FOCUS_CIRCLE_Y_PCT] = yPct.coerceIn(0.12f, 0.88f)
        }
    }

    suspend fun readInitialOverlayPrefs(): InitialOverlayPrefsSnapshot {
        val prefs = context.nexoraDataStore.data.first()
        val detailName = prefs[Keys.TEXTURA_DETAIL] ?: TextureDetailLevel.ORIGINAL.name
        val detail = runCatching { TextureDetailLevel.valueOf(detailName) }
            .getOrDefault(TextureDetailLevel.ORIGINAL)
        val texConfig = TexturaLeveConfig(
            enabled = prefs[Keys.TEXTURA_ENABLED] ?: false,
            detailLevel = detail,
            crispPixels = prefs[Keys.TEXTURA_CRISP_PIXELS] ?: true,
            steppedDistance = prefs[Keys.TEXTURA_STEPPED_DISTANCE] ?: false,
            preserveSensiAndHud = prefs[Keys.TEXTURA_PRESERVE_SENSI_HUD] ?: true,
            forceGpuDriver = prefs[Keys.TEXTURA_FORCE_GPU] ?: false
        )
        val gfxRaw = prefs[Keys.GRAPHICS_CONSOLE_JSON].orEmpty()
        val gfxConsole = if (gfxRaw.isBlank()) GraphicsConsoleConfig()
        else runCatching { sharedJson.decodeFromString<GraphicsConsoleConfig>(gfxRaw) }.getOrDefault(GraphicsConsoleConfig())

        val resRaw = prefs[Keys.RESOLUTION_STATE_JSON].orEmpty()
        val resState = if (resRaw.isBlank()) SavedResolutionState()
        else runCatching { sharedJson.decodeFromString<SavedResolutionState>(resRaw) }.getOrDefault(SavedResolutionState())

        val touchAreaRaw = prefs[Keys.TOUCH_AREA_MODE] ?: TouchAreaMode.FULL_SCREEN.name
        val touchArea = runCatching { TouchAreaMode.valueOf(touchAreaRaw) }.getOrDefault(TouchAreaMode.FULL_SCREEN)

        return InitialOverlayPrefsSnapshot(
            autoGameSpaceMode = prefs[Keys.AUTO_GAME_SPACE_MODE] ?: false,
            autoExpandOnGameOpen = prefs[Keys.AUTO_EXPAND_ON_GAME_OPEN] ?: false,
            sensiEnabled = prefs[Keys.SENSI_ENABLED] ?: true,
            sensiAcceleration = prefs[Keys.SENSI_ACCELERATION] ?: true,
            sensiX = (prefs[Keys.SENSI_X] ?: 1.25f).coerceIn(0.5f, 5.0f),
            sensiY = (prefs[Keys.SENSI_Y] ?: 1.45f).coerceIn(0.5f, 5.0f),
            sensiCurveMode = SensiCurveMode.fromCode(prefs[Keys.SENSI_CURVE_MODE] ?: SensiCurveMode.LINEAR.code),
            sensiCurveMidX = (prefs[Keys.SENSI_CURVE_MID_X] ?: (prefs[Keys.SENSI_X] ?: 1.25f)).coerceIn(0.5f, 5.0f),
            sensiCurveMidY = (prefs[Keys.SENSI_CURVE_MID_Y] ?: (prefs[Keys.SENSI_Y] ?: 1.45f)).coerceIn(0.5f, 5.0f),
            sensiCurveSmoothing = (prefs[Keys.SENSI_CURVE_SMOOTHING] ?: 15).coerceIn(0, 100),
            sensiDeadzonePx = (prefs[Keys.SENSI_DEADZONE_PX] ?: 0.0f).coerceIn(0.0f, 4.0f),
            dragBoostEnabled = prefs[Keys.DRAG_BOOST_ENABLED] ?: true,
            dragBoostIntensity = prefs[Keys.DRAG_BOOST_INTENSITY] ?: 2.0f,
            dragPercent = (prefs[Keys.DRAG_PERCENT] ?: 50).coerceIn(0, 100),
            dragCircleSizeDp = (prefs[Keys.DRAG_CIRCLE_SIZE_DP] ?: 120).coerceIn(60, 220),
            dragCircleOpacity = (prefs[Keys.DRAG_CIRCLE_OPACITY] ?: 40).coerceIn(10, 100),
            dragCircleXPercent = prefs[Keys.DRAG_CIRCLE_X_PCT] ?: -1f,
            dragCircleYPercent = prefs[Keys.DRAG_CIRCLE_Y_PCT] ?: -1f,
            touchAreaMode = touchArea,
            touchZoneApiEnabled = prefs[Keys.TOUCH_ZONE_API_ENABLED] ?: false,
            showTouchZoneBorder = prefs[Keys.SHOW_TOUCH_ZONE_BORDER] ?: false,
            reducedGraphicsScale = prefs[Keys.REDUCED_GRAPHICS_SCALE] ?: 1.0f,
            texturaLeveConfig = texConfig,
            overlayBubbleScale = (prefs[Keys.OVERLAY_BUBBLE_SCALE] ?: 100).coerceIn(60, 150),
            overlayBubbleOpacity = (prefs[Keys.OVERLAY_BUBBLE_OPACITY] ?: 100).coerceIn(20, 100),
            overlayMenuVibration = prefs[Keys.OVERLAY_MENU_VIBRATION] ?: false,
            macroEnabled = prefs[Keys.MACRO_ENABLED] ?: false,
            macroButtonSizeDp = (prefs[Keys.MACRO_BUTTON_SIZE_DP] ?: 56).coerceIn(40, 96),
            macroButtonOpacity = (prefs[Keys.MACRO_BUTTON_OPACITY] ?: 85).coerceIn(20, 100),
            macroTargetXPercent = (prefs[Keys.MACRO_TARGET_X_PCT] ?: 0.78f).coerceIn(0.05f, 0.95f),
            macroTargetYPercent = (prefs[Keys.MACRO_TARGET_Y_PCT] ?: 0.56f).coerceIn(0.05f, 0.95f),
            macroTrigger1XPercent = (prefs[Keys.MACRO_TRIG1_X_PCT] ?: 0.22f).coerceIn(0.05f, 0.95f),
            macroTrigger1YPercent = (prefs[Keys.MACRO_TRIG1_Y_PCT] ?: 0.62f).coerceIn(0.05f, 0.95f),
            macroTrigger2Enabled = prefs[Keys.MACRO_TRIG2_ENABLED] ?: false,
            macroTrigger2XPercent = (prefs[Keys.MACRO_TRIG2_X_PCT] ?: 0.22f).coerceIn(0.05f, 0.95f),
            macroTrigger2YPercent = (prefs[Keys.MACRO_TRIG2_Y_PCT] ?: 0.42f).coerceIn(0.05f, 0.95f),
            stableAimEnabled = prefs[Keys.STABLE_AIM_ENABLED] ?: false,
            stableAimPercent = (prefs[Keys.STABLE_AIM_PERCENT] ?: 50).coerceIn(0, 100),
            stableAimCircleSizeDp = (prefs[Keys.STABLE_AIM_SIZE_DP] ?: 120).coerceIn(60, 220),
            stableAimOpacity = (prefs[Keys.STABLE_AIM_OPACITY] ?: 40).coerceIn(10, 100),
            stableAimDelayMs = (prefs[Keys.STABLE_AIM_DELAY_MS] ?: 0).coerceIn(0, 300),
            stableAimXPercent = (prefs[Keys.STABLE_AIM_X_PCT] ?: 0.50f).coerceIn(0.08f, 0.92f),
            stableAimYPercent = (prefs[Keys.STABLE_AIM_Y_PCT] ?: 0.50f).coerceIn(0.10f, 0.90f),
            focusCircleSizeDp = (prefs[Keys.FOCUS_CIRCLE_SIZE_DP] ?: 130).coerceIn(60, 240),
            focusCircleOpacity = (prefs[Keys.FOCUS_CIRCLE_OPACITY] ?: 45).coerceIn(10, 100),
            focusCircleXPercent = (prefs[Keys.FOCUS_CIRCLE_X_PCT] ?: 0.72f).coerceIn(0.10f, 0.90f),
            focusCircleYPercent = (prefs[Keys.FOCUS_CIRCLE_Y_PCT] ?: 0.56f).coerceIn(0.12f, 0.88f),
            graphicsConsoleConfig = gfxConsole,
            savedResolutionState = resState,
            isResolutionOverridden = prefs[Keys.IS_RESOLUTION_OVERRIDDEN] ?: false
        )
    }
}
