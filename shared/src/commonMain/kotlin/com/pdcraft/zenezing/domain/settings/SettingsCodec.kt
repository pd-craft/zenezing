package com.pdcraft.zenezing.domain.settings

import com.pdcraft.zenezing.domain.festive.HitEnvelope
import com.pdcraft.zenezing.domain.festive.PadShapeMode
import com.pdcraft.zenezing.domain.festive.PadShapeStyle
import com.pdcraft.zenezing.domain.festive.StageBackground
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.PadLayoutMode

/** What [SettingsCodec.decode] found: the settings, or a schema newer than this build reads. */
sealed interface SettingsDecode {
    data class Decoded(val stored: StoredSettings) : SettingsDecode

    data class NewerVersion(val version: Int) : SettingsDecode
}

/**
 * The phone settings as a key → value map: the one definition of their keys, value types, defaults and clamps, used by the settings
 * store (`zenezing_settings.preferences_pb`, one typed preference per key) and the state file (`StateFileCodec`, its `settings` object).
 *
 * Format (schema_version = 1; a missing key reads as its default, an unknown key is skipped; a numeric key takes any whole number):
 * - `schema_version`: Int (a version newer than [SCHEMA_VERSION] decodes as [SettingsDecode.NewerVersion]).
 * - `theme`: String (`"dark"` | `"light"` | `"christmas"`; missing reads as the [Settings] default, unknown as [ThemeMode.Dark]).
 * - `min_velocity`: Int (clamped to `1..max_velocity`, default 1).
 * - `max_velocity`: Int (clamped to `30..127`, default 127).
 * - `layer_medium_from`: Int (clamped to `2..126`, default [Settings.DEFAULT_MEDIUM_FROM]).
 * - `layer_loud_from`: Int (clamped to `layer_medium_from + 1..127`, default [Settings.DEFAULT_LOUD_FROM]).
 * - `show_fx_tabs`: Boolean (default true; hides the FX tab strip when false).
 * - `show_pro`: Boolean (default true; hides the Pro view's segment when false).
 * - `full_screen_snow`: Boolean (default false: the snow falls in the Stage scene only).
 * - `stage_background`: String ([StageBackground.wireKey]; missing or unknown reads as [StageBackground.DEFAULT]).
 * - `pad_layout`: String ([PadLayoutMode.wireKey]; missing or unknown reads as [PadLayoutMode.Grid3x3]).
 * - `show_note_labels`: Boolean (default false: missing reads as off).
 * - `gesture_span`: String ([GestureSpan.wireKey]; missing or unknown reads as [GestureSpan.DEFAULT]).
 * - `slide_effect`: String ([SlideEffect.wireKey]; missing or unknown reads as [SlideEffect.DEFAULT]).
 * - `pad_shape`: String ([PadShapeMode.wireKey]; missing or unknown reads as [PadShapeMode.DEFAULT]).
 * - `pad_shape_form_in_ms`: Int (clamped to the form-in range, default [HitEnvelope.FORM_IN_DEFAULT_MS]).
 * - `pad_shape_form_out_ms`: Int (clamped to the form-out range, default [HitEnvelope.FORM_OUT_DEFAULT_MS]).
 * - `pad_shape_form_hits`: Int (clamped to the form hit's range, default [PadShapeStyle.FORM_HITS]).
 * - `festive_sparkles`: Boolean (default false); `cpu_readout`: Boolean (default false).
 * - `animation_hz`: Int ([AnimationRate.hz]; missing or unknown reads as [AnimationRate.DEFAULT]).
 * - `output_lowcut`: Float (optional, clamped by the reducer to `output.lowcut`).
 * - `output_limiter`: Float (optional, clamped by the reducer to `output.limiter`).
 */
object SettingsCodec {
    const val SCHEMA_VERSION = 1

    const val KEY_SCHEMA_VERSION = "schema_version"
    const val KEY_THEME = "theme"
    const val KEY_MIN_VELOCITY = "min_velocity"
    const val KEY_MAX_VELOCITY = "max_velocity"
    const val KEY_LAYER_MEDIUM_FROM = "layer_medium_from"
    const val KEY_LAYER_LOUD_FROM = "layer_loud_from"
    const val KEY_SHOW_FX_TABS = "show_fx_tabs"
    const val KEY_SHOW_PRO = "show_pro"
    const val KEY_FULL_SCREEN_SNOW = "full_screen_snow"
    const val KEY_STAGE_BACKGROUND = "stage_background"
    const val KEY_PAD_LAYOUT = "pad_layout"
    const val KEY_SHOW_NOTE_LABELS = "show_note_labels"
    const val KEY_GESTURE_SPAN = "gesture_span"
    const val KEY_SLIDE_EFFECT = "slide_effect"
    const val KEY_PAD_SHAPE = "pad_shape"
    const val KEY_FORM_IN_MS = "pad_shape_form_in_ms"
    const val KEY_FORM_OUT_MS = "pad_shape_form_out_ms"
    const val KEY_FORM_HITS = "pad_shape_form_hits"
    const val KEY_SPARKLES = "festive_sparkles"
    const val KEY_CPU_READOUT = "cpu_readout"
    const val KEY_ANIMATION_HZ = "animation_hz"
    const val KEY_LOW_CUT = "output_lowcut"
    const val KEY_LIMITER = "output_limiter"

    private const val THEME_DARK = "dark"
    private const val THEME_LIGHT = "light"
    private const val THEME_CHRISTMAS = "christmas"

    /** Reads [values] (Int, Float, Boolean, String or any [Number] by key); a value of the wrong type reads as missing. */
    @Suppress("CyclomaticComplexMethod") // One flat read per key; each default is an elvis branch.
    fun decode(values: Map<String, Any>): SettingsDecode {
        val version = values.int(KEY_SCHEMA_VERSION)
        if (version != null && version > SCHEMA_VERSION) return SettingsDecode.NewerVersion(version)
        val defaults = Settings()
        val maxVel = (values.int(KEY_MAX_VELOCITY) ?: defaults.maxVelocity).coerceIn(Settings.MIN_MAX_VELOCITY, HitStrength.MAX)
        val minVel = (values.int(KEY_MIN_VELOCITY) ?: defaults.minVelocity).coerceIn(HitStrength.MIN, maxVel)
        val mediumFrom = Settings.clampMediumFrom(values.int(KEY_LAYER_MEDIUM_FROM) ?: defaults.mediumFrom)
        val loudFrom = Settings.clampLoudFrom(values.int(KEY_LAYER_LOUD_FROM) ?: defaults.loudFrom, mediumFrom)
        val settings =
            Settings(
                theme = decodeTheme(values[KEY_THEME] as? String, defaults.theme),
                minVelocity = minVel,
                maxVelocity = maxVel,
                mediumFrom = mediumFrom,
                loudFrom = loudFrom,
                showFxTabs = values.bool(KEY_SHOW_FX_TABS) ?: defaults.showFxTabs,
                padLayout = PadLayoutMode.fromWireKey(values[KEY_PAD_LAYOUT] as? String),
                showNoteLabels = values.bool(KEY_SHOW_NOTE_LABELS) ?: defaults.showNoteLabels,
                gestureSpan = GestureSpan.fromWireKey(values[KEY_GESTURE_SPAN] as? String),
                slideEffect = SlideEffect.fromWireKey(values[KEY_SLIDE_EFFECT] as? String),
                padShape = PadShapeMode.fromWireKey(values[KEY_PAD_SHAPE] as? String),
                formInMs = HitEnvelope.clampFormInMs(values.int(KEY_FORM_IN_MS) ?: defaults.formInMs),
                formOutMs = HitEnvelope.clampFormOutMs(values.int(KEY_FORM_OUT_MS) ?: defaults.formOutMs),
                formHits = PadShapeStyle.clampFormHits(values.int(KEY_FORM_HITS) ?: defaults.formHits),
                sparkles = values.bool(KEY_SPARKLES) ?: defaults.sparkles,
                cpuReadout = values.bool(KEY_CPU_READOUT) ?: defaults.cpuReadout,
                animationRate = AnimationRate.fromHz(values.int(KEY_ANIMATION_HZ)),
                showPro = values.bool(KEY_SHOW_PRO) ?: defaults.showPro,
                fullScreenSnow = values.bool(KEY_FULL_SCREEN_SNOW) ?: defaults.fullScreenSnow,
                stageBackground = StageBackground.fromWireKey(values[KEY_STAGE_BACKGROUND] as? String),
            )
        return SettingsDecode.Decoded(StoredSettings(settings, values.float(KEY_LOW_CUT), values.float(KEY_LIMITER)))
    }

    /** Every key of [stored] and [SCHEMA_VERSION], in the store's old write order; Low Cut and Limiter only when set and finite. */
    fun encode(stored: StoredSettings): Map<String, Any> {
        val s = stored.settings
        val out = LinkedHashMap<String, Any>()
        out[KEY_SCHEMA_VERSION] = SCHEMA_VERSION
        out[KEY_THEME] =
            when (s.theme) {
                ThemeMode.Dark -> THEME_DARK
                ThemeMode.Light -> THEME_LIGHT
                ThemeMode.Christmas -> THEME_CHRISTMAS
            }
        out[KEY_MIN_VELOCITY] = s.minVelocity
        out[KEY_MAX_VELOCITY] = s.maxVelocity
        out[KEY_SHOW_FX_TABS] = s.showFxTabs
        out[KEY_SHOW_PRO] = s.showPro
        out[KEY_FULL_SCREEN_SNOW] = s.fullScreenSnow
        out[KEY_PAD_LAYOUT] = s.padLayout.wireKey
        out[KEY_SHOW_NOTE_LABELS] = s.showNoteLabels
        out[KEY_GESTURE_SPAN] = s.gestureSpan.wireKey
        out[KEY_PAD_SHAPE] = s.padShape.wireKey
        out[KEY_FORM_IN_MS] = s.formInMs
        out[KEY_FORM_OUT_MS] = s.formOutMs
        out[KEY_FORM_HITS] = s.formHits
        out[KEY_SPARKLES] = s.sparkles
        out[KEY_CPU_READOUT] = s.cpuReadout
        out[KEY_ANIMATION_HZ] = s.animationRate.hz
        out[KEY_SLIDE_EFFECT] = s.slideEffect.wireKey
        out[KEY_LAYER_MEDIUM_FROM] = s.mediumFrom
        out[KEY_LAYER_LOUD_FROM] = s.loudFrom
        out[KEY_STAGE_BACKGROUND] = s.stageBackground.wireKey
        stored.lowCut?.takeIf { it.isFinite() }?.let { out[KEY_LOW_CUT] = it }
        stored.limiter?.takeIf { it.isFinite() }?.let { out[KEY_LIMITER] = it }
        return out
    }

    private fun decodeTheme(value: String?, default: ThemeMode): ThemeMode =
        when (value) {
            null -> default
            THEME_LIGHT -> ThemeMode.Light
            THEME_CHRISTMAS -> ThemeMode.Christmas
            else -> ThemeMode.Dark
        }

    private fun Map<String, Any>.bool(key: String): Boolean? = this[key] as? Boolean

    private fun Map<String, Any>.float(key: String): Float? = (this[key] as? Number)?.toFloat()?.takeIf { it.isFinite() }

    // A JSON number arrives as a Double: only a whole value in Int range reads as an Int.
    private fun Map<String, Any>.int(key: String): Int? =
        when (val v = this[key]) {
            is Int -> v
            is Number -> v.toDouble().let { d -> d.toInt().takeIf { it.toDouble() == d } }
            else -> null
        }
}
