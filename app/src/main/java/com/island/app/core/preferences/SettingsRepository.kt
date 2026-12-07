package com.island.app.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.island.app.core.model.IslandGestureAction
import com.island.app.core.model.IslandSettings
import com.island.app.core.model.SpringPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.islandDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "island_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ENABLED = booleanPreferencesKey("enabled")
        val FALLBACK_ENABLED = booleanPreferencesKey("fallback_enabled")
        val IDLE_WIDTH_DP = floatPreferencesKey("idle_width_dp")
        val IDLE_HEIGHT_DP = floatPreferencesKey("idle_height_dp")
        val COMPACT_WIDTH_DP = floatPreferencesKey("compact_width_dp")
        val COMPACT_HEIGHT_DP = floatPreferencesKey("compact_height_dp")
        val EXPANDED_WIDTH_DP = floatPreferencesKey("expanded_width_dp")
        val EXPANDED_HEIGHT_DP = floatPreferencesKey("expanded_height_dp")
        val EXPANDED_CORNER_DP = floatPreferencesKey("expanded_corner_dp")
        val AUTO_DETECT_CAMERA = booleanPreferencesKey("auto_detect_camera")
        val OFFSET_X_DP = floatPreferencesKey("offset_x_dp")
        val OFFSET_Y_DP = floatPreferencesKey("offset_y_dp")
        val HIDE_IN_IDLE = booleanPreferencesKey("hide_in_idle")
        val HIDE_IN_LANDSCAPE = booleanPreferencesKey("hide_in_landscape")
        val HIDE_IN_FULLSCREEN = booleanPreferencesKey("hide_in_fullscreen")
        val AUTO_COLLAPSE_DELAY_MS = longPreferencesKey("auto_collapse_delay_ms")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val SPRING_PRESET = stringPreferencesKey("spring_preset")
        val SPRING_DAMPING = floatPreferencesKey("spring_damping")
        val SPRING_STIFFNESS = floatPreferencesKey("spring_stiffness")
        val TAP_ACTION = stringPreferencesKey("tap_action")
        val LONG_PRESS_ACTION = stringPreferencesKey("long_press_action")
        val SWIPE_UP_ACTION = stringPreferencesKey("swipe_up_action")
        val SWIPE_HORIZONTAL_ACTION = stringPreferencesKey("swipe_horizontal_action")
    }

    val settingsFlow: Flow<IslandSettings> = context.islandDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val defaults = IslandSettings()
            val preset = prefs[Keys.SPRING_PRESET]
                ?.let { runCatching { SpringPreset.valueOf(it) }.getOrNull() }
                ?: defaults.springPreset

            IslandSettings(
                enabled = prefs[Keys.ENABLED] ?: defaults.enabled,
                fallbackEnabled = prefs[Keys.FALLBACK_ENABLED] ?: defaults.fallbackEnabled,
                idleWidthDp = prefs[Keys.IDLE_WIDTH_DP] ?: defaults.idleWidthDp,
                idleHeightDp = prefs[Keys.IDLE_HEIGHT_DP] ?: defaults.idleHeightDp,
                compactWidthDp = prefs[Keys.COMPACT_WIDTH_DP] ?: defaults.compactWidthDp,
                compactHeightDp = prefs[Keys.COMPACT_HEIGHT_DP] ?: defaults.compactHeightDp,
                expandedWidthDp = prefs[Keys.EXPANDED_WIDTH_DP] ?: defaults.expandedWidthDp,
                expandedHeightDp = prefs[Keys.EXPANDED_HEIGHT_DP] ?: defaults.expandedHeightDp,
                expandedCornerRadiusDp = prefs[Keys.EXPANDED_CORNER_DP] ?: defaults.expandedCornerRadiusDp,
                autoDetectCamera = prefs[Keys.AUTO_DETECT_CAMERA] ?: defaults.autoDetectCamera,
                offsetXDp = prefs[Keys.OFFSET_X_DP] ?: defaults.offsetXDp,
                offsetYDp = prefs[Keys.OFFSET_Y_DP] ?: defaults.offsetYDp,
                hideInIdle = prefs[Keys.HIDE_IN_IDLE] ?: defaults.hideInIdle,
                hideInLandscape = prefs[Keys.HIDE_IN_LANDSCAPE] ?: defaults.hideInLandscape,
                hideInFullscreen = prefs[Keys.HIDE_IN_FULLSCREEN] ?: defaults.hideInFullscreen,
                autoCollapseDelayMs = prefs[Keys.AUTO_COLLAPSE_DELAY_MS] ?: defaults.autoCollapseDelayMs,
                hapticFeedbackEnabled = prefs[Keys.HAPTIC_ENABLED] ?: defaults.hapticFeedbackEnabled,
                springPreset = preset,
                springDampingRatio = prefs[Keys.SPRING_DAMPING] ?: preset.dampingRatio,
                springStiffness = prefs[Keys.SPRING_STIFFNESS] ?: preset.stiffness,
                tapAction = prefs[Keys.TAP_ACTION]
                    ?.let { runCatching { IslandGestureAction.valueOf(it) }.getOrNull() }
                    ?: defaults.tapAction,
                longPressAction = prefs[Keys.LONG_PRESS_ACTION]
                    ?.let { runCatching { IslandGestureAction.valueOf(it) }.getOrNull() }
                    ?: defaults.longPressAction,
                swipeUpAction = prefs[Keys.SWIPE_UP_ACTION]
                    ?.let { runCatching { IslandGestureAction.valueOf(it) }.getOrNull() }
                    ?: defaults.swipeUpAction,
                swipeHorizontalAction = prefs[Keys.SWIPE_HORIZONTAL_ACTION]
                    ?.let { runCatching { IslandGestureAction.valueOf(it) }.getOrNull() }
                    ?: defaults.swipeHorizontalAction
            )
        }

    suspend fun setEnabled(enabled: Boolean) {
        context.islandDataStore.edit { it[Keys.ENABLED] = enabled }
    }

    suspend fun setFallbackEnabled(enabled: Boolean) {
        context.islandDataStore.edit { it[Keys.FALLBACK_ENABLED] = enabled }
    }

    suspend fun setOffset(xDp: Float, yDp: Float) {
        context.islandDataStore.edit {
            it[Keys.OFFSET_X_DP] = xDp.coerceIn(-120f, 120f)
            it[Keys.OFFSET_Y_DP] = yDp.coerceIn(-40f, 80f)
        }
    }

    suspend fun resetAutoCameraPosition() {
        context.islandDataStore.edit {
            it[Keys.AUTO_DETECT_CAMERA] = true
            it[Keys.OFFSET_X_DP] = 0f
            it[Keys.OFFSET_Y_DP] = 0f
        }
    }

    suspend fun setIdleDimensions(widthDp: Float, heightDp: Float) {
        context.islandDataStore.edit {
            it[Keys.IDLE_WIDTH_DP] = widthDp.coerceIn(72f, 180f)
            it[Keys.IDLE_HEIGHT_DP] = heightDp.coerceIn(24f, 48f)
        }
    }

    suspend fun setHideInIdle(hide: Boolean) {
        context.islandDataStore.edit { it[Keys.HIDE_IN_IDLE] = hide }
    }

    suspend fun setHideInLandscape(hide: Boolean) {
        context.islandDataStore.edit { it[Keys.HIDE_IN_LANDSCAPE] = hide }
    }

    suspend fun setHideInFullscreen(hide: Boolean) {
        context.islandDataStore.edit { it[Keys.HIDE_IN_FULLSCREEN] = hide }
    }

    suspend fun setSpringPreset(preset: SpringPreset) {
        context.islandDataStore.edit {
            it[Keys.SPRING_PRESET] = preset.name
            if (preset != SpringPreset.CUSTOM) {
                it[Keys.SPRING_DAMPING] = preset.dampingRatio
                it[Keys.SPRING_STIFFNESS] = preset.stiffness
            }
        }
    }

    suspend fun setCustomSpring(dampingRatio: Float, stiffness: Float) {
        context.islandDataStore.edit {
            it[Keys.SPRING_PRESET] = SpringPreset.CUSTOM.name
            it[Keys.SPRING_DAMPING] = dampingRatio.coerceIn(0.45f, 1.0f)
            it[Keys.SPRING_STIFFNESS] = stiffness.coerceIn(150f, 900f)
        }
    }
}
