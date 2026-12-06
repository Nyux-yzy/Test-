package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AudioPresetType
import com.example.data.model.HudConfig
import com.example.data.model.TexturaLeveConfig
import com.example.data.model.TextureDetailLevel
import com.example.overlay.TouchAreaMode
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.zayonDataStore: DataStore<Preferences> by preferencesDataStore(name = "zayon_prefs")

class PreferencesRepository(private val context: Context) {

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
    }

    val themeMode: Flow<ThemeMode> = context.zayonDataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name
        runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.DARK)
    }

    val dynamicColor: Flow<Boolean> = context.zayonDataStore.data.map { prefs ->
        prefs[Keys.DYNAMIC_COLOR] ?: false
    }

    val audioPreset: Flow<AudioPresetType> = context.zayonDataStore.data.map { prefs ->
        val raw = prefs[Keys.AUDIO_PRESET] ?: AudioPresetType.FOOTSTEPS.name
        runCatching { AudioPresetType.valueOf(raw) }.getOrDefault(AudioPresetType.FOOTSTEPS)
    }

    val eqBands: Flow<List<Int>> = context.zayonDataStore.data.map { prefs ->
        val csv = prefs[Keys.EQ_BANDS]
        if (csv.isNullOrBlank()) {
            AudioPresetType.FOOTSTEPS.bandLevels
        } else {
            val parsed = csv.split(",").mapNotNull { it.toIntOrNull() }
            if (parsed.size == 5) parsed else AudioPresetType.FOOTSTEPS.bandLevels
        }
    }

    val hudConfig: Flow<HudConfig> = context.zayonDataStore.data.map { prefs ->
        HudConfig(
            showFps = prefs[Keys.HUD_SHOW_FPS] ?: true,
            showTemp = prefs[Keys.HUD_SHOW_TEMP] ?: true,
            showPing = prefs[Keys.HUD_SHOW_PING] ?: true,
            showBattery = prefs[Keys.HUD_SHOW_BATTERY] ?: true,
            showRam = prefs[Keys.HUD_SHOW_RAM] ?: false,
            compactMode = prefs[Keys.HUD_COMPACT] ?: false
        )
    }

    val boostCount: Flow<Int> = context.zayonDataStore.data.map { prefs ->
        prefs[Keys.BOOST_COUNT] ?: 0
    }

    val sensiX: Flow<Float> = context.zayonDataStore.data.map { prefs ->
        prefs[Keys.SENSI_X] ?: 1.25f
    }

    val sensiY: Flow<Float> = context.zayonDataStore.data.map { prefs ->
        prefs[Keys.SENSI_Y] ?: 1.45f
    }

    val dragBoostEnabled: Flow<Boolean> = context.zayonDataStore.data.map { prefs ->
        prefs[Keys.DRAG_BOOST_ENABLED] ?: true
    }

    val dragBoostIntensity: Flow<Float> = context.zayonDataStore.data.map { prefs ->
        prefs[Keys.DRAG_BOOST_INTENSITY] ?: 2.0f
    }

    val dragPercent: Flow<Int> = context.zayonDataStore.data.map { prefs ->
        (prefs[Keys.DRAG_PERCENT] ?: 50).coerceIn(0, 100)
    }

    val dragCircleSizeDp: Flow<Int> = context.zayonDataStore.data.map { prefs ->
        (prefs[Keys.DRAG_CIRCLE_SIZE_DP] ?: 120).coerceIn(60, 220)
    }

    val dragCircleOpacity: Flow<Int> = context.zayonDataStore.data.map { prefs ->
        (prefs[Keys.DRAG_CIRCLE_OPACITY] ?: 40).coerceIn(10, 100)
    }

    val touchAreaMode: Flow<TouchAreaMode> = context.zayonDataStore.data.map { prefs ->
        val raw = prefs[Keys.TOUCH_AREA_MODE] ?: TouchAreaMode.FULL_SCREEN.name
        runCatching { TouchAreaMode.valueOf(raw) }.getOrDefault(TouchAreaMode.FULL_SCREEN)
    }

    val touchZoneApiEnabled: Flow<Boolean> = context.zayonDataStore.data.map { prefs ->
        prefs[Keys.TOUCH_ZONE_API_ENABLED] ?: false
    }

    val reducedGraphicsScale: Flow<Float> = context.zayonDataStore.data.map { prefs ->
        prefs[Keys.REDUCED_GRAPHICS_SCALE] ?: 1.0f
    }

    val autoGameSpaceMode: Flow<Boolean> = context.zayonDataStore.data.map { prefs ->
        prefs[Keys.AUTO_GAME_SPACE_MODE] ?: true
    }

    val autoExpandOnGameOpen: Flow<Boolean> = context.zayonDataStore.data.map { prefs ->
        prefs[Keys.AUTO_EXPAND_ON_GAME_OPEN] ?: false
    }

    val consoleLayoutMode: Flow<Boolean> = context.zayonDataStore.data.map { prefs ->
        prefs[Keys.CONSOLE_LAYOUT_MODE] ?: true
    }

    val onboardingCompleted: Flow<Boolean> = context.zayonDataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_COMPLETED] ?: false
    }

    val texturaLeveConfig: Flow<TexturaLeveConfig> = context.zayonDataStore.data.map { prefs ->
        val detailName = prefs[Keys.TEXTURA_DETAIL] ?: TextureDetailLevel.ORIGINAL.name
        val detail = runCatching { TextureDetailLevel.valueOf(detailName) }
            .getOrDefault(TextureDetailLevel.ORIGINAL)
        TexturaLeveConfig(
            enabled = prefs[Keys.TEXTURA_ENABLED] ?: false,
            detailLevel = detail,
            crispPixels = prefs[Keys.TEXTURA_CRISP_PIXELS] ?: true,
            steppedDistance = prefs[Keys.TEXTURA_STEPPED_DISTANCE] ?: false,
            preserveSensiAndHud = prefs[Keys.TEXTURA_PRESERVE_SENSI_HUD] ?: true,
            forceGpuDriver = prefs[Keys.TEXTURA_FORCE_GPU] ?: true
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.zayonDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.zayonDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAudioPreset(preset: AudioPresetType, bands: List<Int> = preset.bandLevels) {
        context.zayonDataStore.edit {
            it[Keys.AUDIO_PRESET] = preset.name
            it[Keys.EQ_BANDS] = bands.joinToString(",")
        }
    }

    suspend fun updateHudConfig(config: HudConfig) {
        context.zayonDataStore.edit {
            it[Keys.HUD_SHOW_FPS] = config.showFps
            it[Keys.HUD_SHOW_TEMP] = config.showTemp
            it[Keys.HUD_SHOW_PING] = config.showPing
            it[Keys.HUD_SHOW_BATTERY] = config.showBattery
            it[Keys.HUD_SHOW_RAM] = config.showRam
            it[Keys.HUD_COMPACT] = config.compactMode
        }
    }

    suspend fun recordBoost() {
        context.zayonDataStore.edit {
            val current = it[Keys.BOOST_COUNT] ?: 0
            it[Keys.BOOST_COUNT] = current + 1
            it[Keys.LAST_BOOST_TIMESTAMP] = System.currentTimeMillis().toString()
        }
    }

    suspend fun setSensiXY(x: Float, y: Float) {
        context.zayonDataStore.edit {
            it[Keys.SENSI_X] = Math.max(1.0f, Math.min(5.0f, x))
            it[Keys.SENSI_Y] = Math.max(1.0f, Math.min(5.0f, y))
        }
    }

    suspend fun setDragBoostConfig(enabled: Boolean, intensity: Float) {
        val safeIntensity = Math.max(1.0f, Math.min(3.0f, intensity))
        val pct = ((safeIntensity - 1.0f) * 50f).toInt().coerceIn(0, 100)
        context.zayonDataStore.edit {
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
        context.zayonDataStore.edit {
            it[Keys.DRAG_BOOST_ENABLED] = enabled
            it[Keys.DRAG_PERCENT] = safePct
            it[Keys.DRAG_BOOST_INTENSITY] = intensity
            it[Keys.DRAG_CIRCLE_SIZE_DP] = safeSize
            it[Keys.DRAG_CIRCLE_OPACITY] = safeOpacity
        }
    }

    suspend fun setTouchAreaMode(mode: TouchAreaMode) {
        context.zayonDataStore.edit {
            it[Keys.TOUCH_AREA_MODE] = mode.name
        }
    }

    suspend fun setTouchZoneApiEnabled(enabled: Boolean) {
        context.zayonDataStore.edit {
            it[Keys.TOUCH_ZONE_API_ENABLED] = enabled
        }
    }

    suspend fun setReducedGraphicsScale(scaleFactor: Float) {
        context.zayonDataStore.edit {
            it[Keys.REDUCED_GRAPHICS_SCALE] = scaleFactor.coerceIn(0.35f, 1.0f)
        }
    }

    suspend fun setAutoGameSpaceConfig(autoMode: Boolean, autoExpand: Boolean) {
        context.zayonDataStore.edit {
            it[Keys.AUTO_GAME_SPACE_MODE] = autoMode
            it[Keys.AUTO_EXPAND_ON_GAME_OPEN] = autoExpand
        }
    }

    suspend fun setConsoleLayoutMode(enabled: Boolean) {
        context.zayonDataStore.edit {
            it[Keys.CONSOLE_LAYOUT_MODE] = enabled
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.zayonDataStore.edit {
            it[Keys.ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun setTexturaLeveConfig(config: TexturaLeveConfig) {
        context.zayonDataStore.edit {
            it[Keys.TEXTURA_ENABLED] = config.enabled
            it[Keys.TEXTURA_DETAIL] = config.detailLevel.name
            it[Keys.TEXTURA_CRISP_PIXELS] = config.crispPixels
            it[Keys.TEXTURA_STEPPED_DISTANCE] = config.steppedDistance
            it[Keys.TEXTURA_PRESERVE_SENSI_HUD] = config.preserveSensiAndHud
            it[Keys.TEXTURA_FORCE_GPU] = config.forceGpuDriver
            it[Keys.REDUCED_GRAPHICS_SCALE] = if (config.enabled) config.detailLevel.scaleFactor else 1.0f
        }
    }
}
