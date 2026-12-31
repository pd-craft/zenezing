package com.pdcraft.zenezing.domain.settings

import com.pdcraft.zenezing.domain.festive.HitEnvelope
import com.pdcraft.zenezing.domain.festive.PadShapeMode
import com.pdcraft.zenezing.domain.festive.PadShapeStyle
import com.pdcraft.zenezing.domain.festive.SnowMode
import com.pdcraft.zenezing.domain.festive.StageBackground
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.json.JsonObjectReader
import com.pdcraft.zenezing.domain.json.SavedValue
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.touch.PianoView
import com.pdcraft.zenezing.domain.wire.WireKeyed

private val DEFAULTS = Settings()

/** One saved setting; its default is [read] of [DEFAULTS], and [write] clamps with the reducer's own clamps. */
private class SettingRow<T : Any>(
    val key: String,
    private val read: (Settings) -> T,
    private val write: (Settings, T) -> Settings,
    private val toJson: (T) -> Json,
    private val readFrom: (JsonObjectReader, String) -> SavedValue<T>,
) {
    fun isChanged(settings: Settings): Boolean = read(settings) != read(DEFAULTS)

    fun encode(settings: Settings): Json = toJson(read(settings))

    /** [settings] with the value in [saved], if it has a usable one. */
    fun decode(settings: Settings, saved: JsonObjectReader): Settings =
        when (val found = readFrom(saved, key)) {
            SavedValue.Missing -> settings
            is SavedValue.Present ->
                write(settings, found.value).also { if (read(it) != found.value) saved.difference(key, "out of range") }
        }
}

private fun switch(key: String, read: (Settings) -> Boolean, write: (Settings, Boolean) -> Settings) =
    SettingRow(key, read, write, Json::Bool, JsonObjectReader::switch)

private fun number(key: String, read: (Settings) -> Int, write: (Settings, Int) -> Settings) =
    SettingRow(key, read, write, { Json.Num(it.toDouble()) }, JsonObjectReader::whole)

private fun <E : WireKeyed> choice(key: String, entries: List<E>, read: (Settings) -> E, write: (Settings, E) -> Settings) =
    SettingRow(key, read, write, { Json.Str(it.wireKey) }, { saved, name -> saved.choice(name, entries) })

/**
 * The saved phone settings, one row each: the one definition of their keys (flat, grouped by prefix; format and rules for changes:
 * `StateFileCodec`). A new setting is a new row here and a field with its default in [Settings].
 */
object SettingsCodec {
    // Decoded in this order: a row whose clamp reads another field comes after that field's row.
    private val rows: List<SettingRow<*>> =
        listOf(
            number("play.velocity_max", Settings::maxVelocity) { s, v ->
                val max = Settings.clampMaxVelocity(v)
                s.copy(maxVelocity = max, minVelocity = Settings.clampMinVelocity(s.minVelocity, max))
            },
            number("play.velocity_min", Settings::minVelocity) { s, v ->
                s.copy(minVelocity = Settings.clampMinVelocity(v, s.maxVelocity))
            },
            number("play.layer_medium_from", Settings::mediumFrom) { s, v ->
                val medium = Settings.clampMediumFrom(v)
                s.copy(mediumFrom = medium, loudFrom = Settings.clampLoudFrom(s.loudFrom, medium))
            },
            number("play.layer_loud_from", Settings::loudFrom) { s, v -> s.copy(loudFrom = Settings.clampLoudFrom(v, s.mediumFrom)) },
            choice("play.pad_layout", PadLayoutMode.entries, Settings::padLayout) { s, v -> s.copy(padLayout = v) },
            choice("play.piano_view", PianoView.entries, Settings::pianoView) { s, v -> s.copy(pianoView = v) },
            choice("play.gesture_span", GestureSpan.entries, Settings::gestureSpan) { s, v -> s.copy(gestureSpan = v) },
            switch("play.demo_played", Settings::demoPlayed) { s, v -> s.copy(demoPlayed = v) },
            choice("app.language", AppLanguage.entries, Settings::language) { s, v -> s.copy(language = v) },
            choice("look.theme", ThemeMode.entries, Settings::theme) { s, v -> s.copy(theme = v) },
            switch("look.note_labels", Settings::showNoteLabels) { s, v -> s.copy(showNoteLabels = v) },
            choice("look.slide_effect", SlideEffect.entries, Settings::slideEffect) { s, v -> s.copy(slideEffect = v) },
            number("look.animation_hz", { it.animationRate.hz }) { s, v ->
                s.copy(animationRate = AnimationRate.entries.firstOrNull { it.hz == v } ?: s.animationRate)
            },
            switch("look.show_fx_tabs", Settings::showFxTabs) { s, v -> s.copy(showFxTabs = v) },
            switch("look.show_pro", Settings::showPro) { s, v -> s.copy(showPro = v) },
            choice("festive.pad_shape", PadShapeMode.entries, Settings::padShape) { s, v -> s.copy(padShape = v) },
            number("festive.form_in_ms", Settings::formInMs) { s, v -> s.copy(formInMs = HitEnvelope.clampFormInMs(v)) },
            number("festive.form_out_ms", Settings::formOutMs) { s, v -> s.copy(formOutMs = HitEnvelope.clampFormOutMs(v)) },
            number("festive.form_hits", Settings::formHits) { s, v -> s.copy(formHits = PadShapeStyle.clampFormHits(v)) },
            switch("festive.sparkles", Settings::sparkles) { s, v -> s.copy(sparkles = v) },
            switch("festive.snow_full_screen", Settings::fullScreenSnow) { s, v -> s.copy(fullScreenSnow = v) },
            choice("festive.snow_mode", SnowMode.entries, Settings::snowMode) { s, v -> s.copy(snowMode = v) },
            choice("festive.stage_background", StageBackground.entries, Settings::stageBackground) { s, v -> s.copy(stageBackground = v) },
            switch("debug.cpu_readout", Settings::cpuReadout) { s, v -> s.copy(cpuReadout = v) },
        )

    /** The settings of [settings] that differ from their default. */
    fun encode(settings: Settings): Json.Obj =
        Json.Obj(rows.filter { it.isChanged(settings) }.associate { it.key to it.encode(settings) })

    /** A key [saved] lacks is at its default. */
    fun decode(saved: JsonObjectReader): Settings {
        saved.noteOthersThan(rows.map { it.key })
        return rows.fold(DEFAULTS) { settings, row -> row.decode(settings, saved) }
    }
}
