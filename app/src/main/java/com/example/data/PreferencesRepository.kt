package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val Context.volumeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "volume_controller_prefs"
)

/**
 * Lightweight local persistence using Jetpack DataStore Preferences and built-in org.json.
 * Zero network calls, zero third-party serialization overhead.
 */
class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val FLOATING_ENABLED = booleanPreferencesKey("floating_enabled")
        val NOTIFICATION_ENABLED = booleanPreferencesKey("notification_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val FLOATING_SIZE_DP = intPreferencesKey("floating_size_dp")
        val FLOATING_OPACITY = floatPreferencesKey("floating_opacity")
        val FLOATING_POS_X = intPreferencesKey("floating_pos_x")
        val FLOATING_POS_Y = intPreferencesKey("floating_pos_y")
        val ACTIVE_PRESET_ID = stringPreferencesKey("active_preset_id")
        val PRESETS_JSON = stringPreferencesKey("presets_json")
        val LAST_UNMUTED_PREFIX = "last_unmuted_"
    }

    private val dataStore get() = context.volumeDataStore

    val preferencesFlow: Flow<AppPreferences> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            AppPreferences(
                themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
                floatingEnabled = prefs[Keys.FLOATING_ENABLED] ?: false,
                notificationEnabled = prefs[Keys.NOTIFICATION_ENABLED] ?: false,
                vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
                floatingSizeDp = (prefs[Keys.FLOATING_SIZE_DP] ?: 56).coerceIn(48, 72),
                floatingOpacity = (prefs[Keys.FLOATING_OPACITY] ?: 0.92f).coerceIn(0.35f, 1.0f),
                floatingPosX = prefs[Keys.FLOATING_POS_X] ?: 24,
                floatingPosY = prefs[Keys.FLOATING_POS_Y] ?: 360,
                activePresetId = prefs[Keys.ACTIVE_PRESET_ID],
            )
        }

    val presetsFlow: Flow<List<VolumePreset>> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            val raw = prefs[Keys.PRESETS_JSON]
            if (raw.isNullOrBlank()) {
                VolumePreset.defaultPresets()
            } else {
                parsePresets(raw).ifEmpty { VolumePreset.defaultPresets() }
            }
        }

    suspend fun getPreferences(): AppPreferences = preferencesFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setFloatingEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.FLOATING_ENABLED] = enabled }
    }

    suspend fun setNotificationEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIFICATION_ENABLED] = enabled }
    }

    suspend fun setVibrationEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.VIBRATION_ENABLED] = enabled }
    }

    suspend fun setFloatingSizeDp(sizeDp: Int) {
        dataStore.edit { it[Keys.FLOATING_SIZE_DP] = sizeDp.coerceIn(48, 72) }
    }

    suspend fun setFloatingOpacity(opacity: Float) {
        dataStore.edit { it[Keys.FLOATING_OPACITY] = opacity.coerceIn(0.35f, 1.0f) }
    }

    suspend fun setFloatingPosition(x: Int, y: Int) {
        dataStore.edit {
            it[Keys.FLOATING_POS_X] = x
            it[Keys.FLOATING_POS_Y] = y
        }
    }

    suspend fun setActivePresetId(id: String?) {
        dataStore.edit {
            if (id == null) it.remove(Keys.ACTIVE_PRESET_ID) else it[Keys.ACTIVE_PRESET_ID] = id
        }
    }

    suspend fun saveLastUnmutedVolume(type: VolumeStreamType, volume: Int) {
        if (volume <= 0) return
        dataStore.edit {
            it[intPreferencesKey(Keys.LAST_UNMUTED_PREFIX + type.key)] = volume
        }
    }

    suspend fun getLastUnmutedVolume(type: VolumeStreamType): Int? {
        val prefs = dataStore.data.catch { emit(emptyPreferences()) }.first()
        return prefs[intPreferencesKey(Keys.LAST_UNMUTED_PREFIX + type.key)]
    }

    suspend fun savePresets(presets: List<VolumePreset>) {
        dataStore.edit { it[Keys.PRESETS_JSON] = serializePresets(presets) }
    }

    suspend fun upsertPreset(preset: VolumePreset) {
        val current = presetsFlow.first().toMutableList()
        val index = current.indexOfFirst { it.id == preset.id }
        if (index >= 0) {
            current[index] = preset
        } else {
            current.add(preset)
        }
        savePresets(current)
    }

    suspend fun deletePreset(id: String) {
        val current = presetsFlow.first().filterNot { it.id == id && !it.isBuiltIn }
        savePresets(current)
        dataStore.edit {
            if (it[Keys.ACTIVE_PRESET_ID] == id) it.remove(Keys.ACTIVE_PRESET_ID)
        }
    }

    suspend fun resetAll() {
        dataStore.edit { it.clear() }
    }

    private fun serializePresets(presets: List<VolumePreset>): String {
        val array = JSONArray()
        presets.forEach { preset ->
            val obj = JSONObject()
            obj.put("id", preset.id)
            obj.put("name", preset.name)
            obj.put("isBuiltIn", preset.isBuiltIn)
            obj.put("iconKey", preset.iconKey)
            val levelsObj = JSONObject()
            preset.levels.forEach { (stream, pct) ->
                levelsObj.put(stream.key, pct.coerceIn(0, 100))
            }
            obj.put("levels", levelsObj)
            array.put(obj)
        }
        return array.toString()
    }

    private fun parsePresets(json: String): List<VolumePreset> {
        return try {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val levelsObj = obj.optJSONObject("levels")
                    val levels = mutableMapOf<VolumeStreamType, Int>()
                    VolumeStreamType.entries.forEach { type ->
                        levels[type] = (levelsObj?.optInt(type.key, type.defaultPercent) ?: type.defaultPercent)
                            .coerceIn(0, 100)
                    }
                    add(
                        VolumePreset(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            levels = levels,
                            isBuiltIn = obj.optBoolean("isBuiltIn", false),
                            iconKey = obj.optString("iconKey", "tune"),
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
