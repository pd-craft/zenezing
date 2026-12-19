package com.dpcraft.zenezing.services.settings.impl

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.dpcraft.zenezing.domain.settings.Settings
import com.dpcraft.zenezing.domain.settings.SettingsCodec
import com.dpcraft.zenezing.domain.settings.SettingsDecode
import com.dpcraft.zenezing.domain.settings.StoredSettings
import com.dpcraft.zenezing.services.settings.api.SettingsReadResult
import com.dpcraft.zenezing.services.settings.api.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import okio.Path.Companion.toPath

/** Optional log callback for one-shot runtime IO warnings. */
fun interface SettingsLog {
    fun warn(message: String)
}

/**
 * Multiplatform DataStore Preferences implementation of [SettingsStore]: one typed preference per [SettingsCodec] key (Int, Float,
 * Boolean or String by the value's type); keys, defaults, clamps and schema_version are the codec's. A version newer than
 * [SCHEMA_VERSION] yields defaults in memory and is never overwritten.
 */
class DataStoreSettingsStore(
    private val dataStore: DataStore<Preferences>,
    private val log: SettingsLog? = null,
) : SettingsStore {
    private var readErrorLogged = false
    private var writeErrorLogged = false

    override suspend fun load(): SettingsReadResult =
        try {
            decode(dataStore.data.first())
        } catch (e: IOException) {
            if (!readErrorLogged) {
                readErrorLogged = true
                log?.warn("ZENEZING settings: read failed, using defaults: ${e.message ?: "IOException"}")
            }
            SettingsReadResult(StoredSettings(Settings(), lowCut = null, limiter = null), newerVersion = false)
        }

    override suspend fun save(snapshot: StoredSettings) {
        try {
            dataStore.edit { prefs -> encode(snapshot, prefs) }
        } catch (e: IOException) {
            if (!writeErrorLogged) {
                writeErrorLogged = true
                log?.warn("ZENEZING settings: write failed: ${e.message ?: "IOException"}")
            }
        }
    }

    companion object {
        const val SCHEMA_VERSION = SettingsCodec.SCHEMA_VERSION
        const val FILE_NAME = "zenezing_settings.preferences_pb"

        val KEY_SCHEMA_VERSION = intPreferencesKey(SettingsCodec.KEY_SCHEMA_VERSION)
        val KEY_THEME = stringPreferencesKey(SettingsCodec.KEY_THEME)
        val KEY_MIN_VELOCITY = intPreferencesKey(SettingsCodec.KEY_MIN_VELOCITY)
        val KEY_MAX_VELOCITY = intPreferencesKey(SettingsCodec.KEY_MAX_VELOCITY)
        val KEY_SHOW_FX_TABS = booleanPreferencesKey(SettingsCodec.KEY_SHOW_FX_TABS)
        val KEY_SHOW_PRO = booleanPreferencesKey(SettingsCodec.KEY_SHOW_PRO)
        val KEY_FULL_SCREEN_SNOW = booleanPreferencesKey(SettingsCodec.KEY_FULL_SCREEN_SNOW)
        val KEY_PAD_LAYOUT = stringPreferencesKey(SettingsCodec.KEY_PAD_LAYOUT)
        val KEY_SHOW_NOTE_LABELS = booleanPreferencesKey(SettingsCodec.KEY_SHOW_NOTE_LABELS)
        val KEY_GESTURE_SPAN = stringPreferencesKey(SettingsCodec.KEY_GESTURE_SPAN)
        val KEY_SLIDE_EFFECT = stringPreferencesKey(SettingsCodec.KEY_SLIDE_EFFECT)
        val KEY_PAD_SHAPE = stringPreferencesKey(SettingsCodec.KEY_PAD_SHAPE)
        val KEY_FORM_IN_MS = intPreferencesKey(SettingsCodec.KEY_FORM_IN_MS)
        val KEY_FORM_OUT_MS = intPreferencesKey(SettingsCodec.KEY_FORM_OUT_MS)
        val KEY_FORM_HITS = intPreferencesKey(SettingsCodec.KEY_FORM_HITS)
        val KEY_SPARKLES = booleanPreferencesKey(SettingsCodec.KEY_SPARKLES)
        val KEY_CPU_READOUT = booleanPreferencesKey(SettingsCodec.KEY_CPU_READOUT)
        val KEY_ANIMATION_HZ = intPreferencesKey(SettingsCodec.KEY_ANIMATION_HZ)
        val KEY_LOW_CUT = floatPreferencesKey(SettingsCodec.KEY_LOW_CUT)
        val KEY_LIMITER = floatPreferencesKey(SettingsCodec.KEY_LIMITER)

        fun create(producePath: () -> String, scope: CoroutineScope, log: SettingsLog? = null): DataStoreSettingsStore {
            val dataStore = PreferenceDataStoreFactory.createWithPath(scope = scope) { producePath().toPath() }
            return DataStoreSettingsStore(dataStore, log)
        }

        fun decode(prefs: Preferences): SettingsReadResult {
            val values = prefs.asMap().mapKeys { (key, _) -> key.name }
            return when (val decoded = SettingsCodec.decode(values)) {
                is SettingsDecode.Decoded -> SettingsReadResult(decoded.stored, newerVersion = false)
                is SettingsDecode.NewerVersion ->
                    SettingsReadResult(StoredSettings(Settings(), lowCut = null, limiter = null), newerVersion = true)
            }
        }

        fun encode(snapshot: StoredSettings, prefs: MutablePreferences) {
            val values = SettingsCodec.encode(snapshot)
            for ((name, value) in values) {
                when (value) {
                    is Int -> prefs[intPreferencesKey(name)] = value
                    is Float -> prefs[floatPreferencesKey(name)] = value
                    is Boolean -> prefs[booleanPreferencesKey(name)] = value
                    is String -> prefs[stringPreferencesKey(name)] = value
                    else -> error("settings key $name has an unstorable value type")
                }
            }
            // The two optional rows: an unset one leaves no stale value behind.
            if (KEY_LOW_CUT.name !in values) prefs.remove(KEY_LOW_CUT)
            if (KEY_LIMITER.name !in values) prefs.remove(KEY_LIMITER)
        }
    }
}
