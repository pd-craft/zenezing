package com.pdcraft.zenezing.domain.presets

import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.MacroStrengths
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.catalogue.readFrom
import com.pdcraft.zenezing.domain.catalogue.toJson
import com.pdcraft.zenezing.domain.gesture.GestureDirection
import com.pdcraft.zenezing.domain.gesture.GestureMath
import com.pdcraft.zenezing.domain.gesture.GestureRelease
import com.pdcraft.zenezing.domain.gesture.GestureSlot
import com.pdcraft.zenezing.domain.gesture.GestureSlots
import com.pdcraft.zenezing.domain.gesture.GestureTarget
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.gesture.MacroPositions
import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.json.JsonObjectReader
import com.pdcraft.zenezing.domain.json.SavedValue
import com.pdcraft.zenezing.domain.json.map
import com.pdcraft.zenezing.domain.json.orDefault
import com.pdcraft.zenezing.domain.pitch.PitchMath
import com.pdcraft.zenezing.domain.pitch.PitchState

/*
 * The Sounds of the state file (its `presets` object; version and rules for changes: StateFileCodec.kt) and of the bundled
 * `presets/factory.v1.json`, which holds this object alone. This comment is the object's one definition.
 *
 * {
 *   "activeId": "<preset id>",        missing or unknown: the factory's
 *   "presets": [                      the state file: only Sounds that differ from their factory Sound (PresetMerge.kt)
 *     {
 *       "id": "<preset id>",          non-blank, unique
 *       "nameText": "<text>",         a typed name; or
 *       "nameNumber": 1,              a numbered one (>= 1); neither: named by its bank
 *       "pinned": true,               a favourite
 *       "bank": "<bank id>",          non-blank
 *       "rows": { "<key>": 30.0, "<choice key>": "<wire key>" },     RowSaved.Sound rows by catalogue key
 *       "visibleFxTabs": ["input", "output"],                        FxCardId keys
 *       "pitch": { "transpose": 0, "octave": 0, "fineTuneCents": 0 },
 *       "gestures": {                 "up", "down", "left", "right"; a missing one is Off
 *         "up": { "target": "off"|"space"|"magic"|"crunch"|"tone"|"pitch_bend", "reverse": false, "amount": 100,
 *                 "release": "off"|"hold"|<ms 10..600> } },          amount: percent (macro) or semitones 0..12 (pitch_bend)
 *       "macros": { "space": 0.0, "magic": 0.0, "crunch": 0.0, "tone": 0.0 },     positions 0..1
 *       "macroStrengths": { "delay": 100.0 }                         percent 0..100 per effect, by its FxCardId key
 *     }
 *   ]
 * }
 *
 * The writer writes every value of a Sound; the factory file may leave values out. A Sound that is no object, has no id or bank, or
 * repeats an id (the first one stays) is damage and dropped; the values follow the state file's reading rules.
 */

/** Pure JSON codec for [SavedPresets]. */
object PresetCodec {
    private const val KEY_ACTIVE_ID = "activeId"
    private const val KEY_PRESETS = "presets"

    private const val KEY_ID = "id"
    private const val KEY_NAME_NUMBER = "nameNumber"
    private const val KEY_NAME_TEXT = "nameText"
    private const val KEY_PINNED = "pinned"
    private const val KEY_BANK = "bank"
    private const val KEY_ROWS = "rows"
    private const val KEY_VISIBLE_FX_TABS = "visibleFxTabs"
    private const val KEY_PITCH = "pitch"
    private const val KEY_TRANSPOSE = "transpose"
    private const val KEY_OCTAVE = "octave"
    private const val KEY_FINE_TUNE_CENTS = "fineTuneCents"
    private const val KEY_GESTURES = "gestures"
    private const val KEY_MACROS = "macros"
    private const val KEY_MACRO_STRENGTHS = "macroStrengths"
    private const val KEY_TARGET = "target"
    private const val KEY_REVERSE = "reverse"
    private const val KEY_AMOUNT = "amount"
    private const val KEY_RELEASE = "release"
    private const val TARGET_OFF = "off"
    private const val TARGET_PITCH_BEND = "pitch_bend"
    private const val RELEASE_OFF = "off"
    private const val RELEASE_HOLD = "hold"

    private val SOUND_KEYS =
        listOf(
            KEY_ID, KEY_NAME_NUMBER, KEY_NAME_TEXT, KEY_PINNED, KEY_BANK, KEY_ROWS, KEY_VISIBLE_FX_TABS, KEY_PITCH, KEY_GESTURES,
            KEY_MACROS, KEY_MACRO_STRENGTHS,
        )

    private val FX_CARDS_BY_KEY: Map<String, FxCardId> = FxCardId.entries.associateBy { it.key }
    private val MACROS_BY_KEY: Map<String, Macro> = Macro.entries.associateBy { it.key }

    // An effect's key is its card's: one persisted name per effect (Resonator has no card and no macro row, so it is never written).
    private val EFFECTS_BY_KEY: Map<String, Effect> =
        buildMap { for (card in FxCardId.entries) if (card.effect is Effect) put(card.key, card.effect) }

    fun decode(saved: JsonObjectReader, catalogueRows: List<ParameterRow>): SavedPresets {
        saved.noteOthersThan(listOf(KEY_ACTIVE_ID, KEY_PRESETS))
        val presets = LinkedHashMap<PresetId, PresetDocument>()
        for (sound in saved.children(KEY_PRESETS)) {
            val preset = decodePreset(sound, catalogueRows)
            when {
                preset !is SavedValue.Present -> Unit
                preset.value.id in presets -> sound.damage(KEY_ID, "repeated")
                else -> presets[preset.value.id] = preset.value
            }
        }
        return SavedPresets(decodeActiveId(saved), presets.values.toList())
    }

    private fun decodeActiveId(saved: JsonObjectReader): SavedValue<PresetId> {
        val id = saved.text(KEY_ACTIVE_ID)
        val isBlank = id is SavedValue.Present && id.value.isBlank()
        if (isBlank) saved.damage(KEY_ACTIVE_ID, "blank")
        return if (isBlank) SavedValue.Missing else id.map(::PresetId)
    }

    fun encode(saved: SavedPresets, catalogueRows: List<ParameterRow>): Json.Obj {
        val fields = LinkedHashMap<String, Json>()
        val activeId = saved.activeId
        if (activeId is SavedValue.Present) fields[KEY_ACTIVE_ID] = Json.Str(activeId.value.value)
        fields[KEY_PRESETS] = Json.Arr(saved.presets.map { encodePreset(it, catalogueRows) })
        return Json.Obj(fields)
    }

    private fun decodePreset(saved: JsonObjectReader, catalogueRows: List<ParameterRow>): SavedValue<PresetDocument> {
        val id = saved.requiredText(KEY_ID)
        val bank = saved.requiredText(KEY_BANK)
        if (id !is SavedValue.Present || bank !is SavedValue.Present) return SavedValue.Missing
        saved.noteOthersThan(SOUND_KEYS)
        val preset =
            PresetDocument(
                id = PresetId(id.value),
                name = decodeName(saved),
                pinned = saved.switch(KEY_PINNED).orDefault(false),
                bank = BankId(bank.value),
                rows = decodeRows(saved.child(KEY_ROWS), catalogueRows),
                visibleFxTabs = decodeVisibleTabs(saved),
                pitch = decodePitch(saved.child(KEY_PITCH)),
                gestures = decodeGestures(saved.child(KEY_GESTURES)),
                macros = decodeMacros(saved.child(KEY_MACROS)),
                macroStrengths = decodeMacroStrengths(saved.child(KEY_MACRO_STRENGTHS)),
            )
        return SavedValue.Present(preset)
    }

    private fun encodePreset(doc: PresetDocument, catalogueRows: List<ParameterRow>): Json.Obj {
        val fields = LinkedHashMap<String, Json>()
        fields[KEY_ID] = Json.Str(doc.id.value)
        when (val name = doc.name) {
            PresetName.Factory -> Unit
            is PresetName.Default -> fields[KEY_NAME_NUMBER] = Json.Num(name.number.toDouble())
            is PresetName.Typed -> fields[KEY_NAME_TEXT] = Json.Str(name.text)
        }
        fields[KEY_PINNED] = Json.Bool(doc.pinned)
        fields[KEY_BANK] = Json.Str(doc.bank.value)
        fields[KEY_ROWS] = encodeRows(doc.rows, catalogueRows)
        fields[KEY_VISIBLE_FX_TABS] = Json.Arr(FxCardId.entries.filter { it in doc.visibleFxTabs }.map { Json.Str(it.key) })
        fields[KEY_PITCH] =
            Json.Obj(
                linkedMapOf(
                    KEY_TRANSPOSE to Json.Num(doc.pitch.transpose.toDouble()),
                    KEY_OCTAVE to Json.Num(doc.pitch.octave.toDouble()),
                    KEY_FINE_TUNE_CENTS to Json.Num(doc.pitch.fineTuneCents.toDouble()),
                ),
            )
        fields[KEY_GESTURES] = Json.Obj(GestureDirection.entries.associate { it.key to encodeSlot(doc.gestures.of(it)) })
        fields[KEY_MACROS] = Json.Obj(Macro.entries.associate { it.key to Json.Num(doc.macros.of(it).toDouble()) })
        fields[KEY_MACRO_STRENGTHS] =
            Json.Obj(EFFECTS_BY_KEY.mapValues { (_, effect) -> Json.Num(doc.macroStrengths.percent(effect).toDouble()) })
        return Json.Obj(fields)
    }

    private fun decodeName(saved: JsonObjectReader): PresetName {
        val text = if (saved.has(KEY_NAME_TEXT)) saved.text(KEY_NAME_TEXT).orDefault("") else ""
        val number = if (saved.has(KEY_NAME_NUMBER)) saved.whole(KEY_NAME_NUMBER) else SavedValue.Missing
        val clamped = clampPresetName(text)
        if (clamped != text) saved.difference(KEY_NAME_TEXT, "clamped")
        if (number is SavedValue.Present && number.value < 1) saved.difference(KEY_NAME_NUMBER, "out of range")
        return when {
            clamped.isNotEmpty() -> PresetName.Typed(clamped)
            number is SavedValue.Present && number.value >= 1 -> PresetName.Default(number.value)
            else -> PresetName.Factory
        }
    }

    private fun decodeRows(saved: JsonObjectReader, catalogueRows: List<ParameterRow>): Map<String, Float> {
        val soundRows = catalogueRows.filter { it.saved == RowSaved.Sound }
        saved.noteOthersThan(soundRows.map { it.key })
        val out = LinkedHashMap<String, Float>()
        for (row in soundRows) {
            val value = row.readFrom(saved)
            if (value is SavedValue.Present) out[row.key] = value.value
        }
        return out
    }

    private fun encodeRows(values: Map<String, Float>, catalogueRows: List<ParameterRow>): Json.Obj {
        val out = LinkedHashMap<String, Json>()
        for (row in catalogueRows) {
            if (row.saved == RowSaved.Sound) values[row.key]?.let { out[row.key] = row.toJson(it) }
        }
        return Json.Obj(out)
    }

    private fun decodeVisibleTabs(saved: JsonObjectReader): Set<FxCardId> =
        saved.texts(KEY_VISIBLE_FX_TABS)
            .map { keys ->
                for (key in keys) if (key !in FX_CARDS_BY_KEY) saved.difference(KEY_VISIBLE_FX_TABS, "unknown tab")
                keys.mapNotNull(FX_CARDS_BY_KEY::get).toSet()
            }.orDefault(FxCardId.DEFAULT_VISIBLE)

    private fun decodePitch(saved: JsonObjectReader): PitchState {
        saved.noteOthersThan(listOf(KEY_TRANSPOSE, KEY_OCTAVE, KEY_FINE_TUNE_CENTS))
        return PitchState(
            transpose = saved.clampedWhole(KEY_TRANSPOSE, PitchMath::clampTranspose).orDefault(0),
            octave = saved.clampedWhole(KEY_OCTAVE, PitchMath::clampOctave).orDefault(0),
            fineTuneCents = saved.clampedWhole(KEY_FINE_TUNE_CENTS, PitchMath::clampFineTuneCents).orDefault(0),
        )
    }

    private fun JsonObjectReader.clampedWhole(key: String, clamp: (Int) -> Int): SavedValue<Int> =
        whole(key).map { value -> clamp(value).also { if (it != value) difference(key, "out of range") } }

    private fun JsonObjectReader.clampedNumber(key: String, clamp: (Float) -> Float): SavedValue<Float> =
        number(key).map { value -> clamp(value).also { if (it != value) difference(key, "out of range") } }

    private fun decodeGestures(saved: JsonObjectReader): GestureSlots {
        saved.noteOthersThan(GestureDirection.entries.map { it.key })
        return GestureDirection.entries.fold(GestureSlots.OFF) { slots, direction ->
            slots.with(direction, decodeSlot(saved.child(direction.key)))
        }
    }

    private fun decodeSlot(saved: JsonObjectReader): GestureSlot {
        saved.noteOthersThan(listOf(KEY_TARGET, KEY_REVERSE, KEY_AMOUNT, KEY_RELEASE))
        val target = decodeTarget(saved, reverse = saved.switch(KEY_REVERSE).orDefault(false))
        val amount =
            saved.clampedNumber(KEY_AMOUNT) { GestureMath.clampAmount(target, it) }
                .orDefault(GestureMath.amountFor(GestureTarget.Off, target, GestureMath.MACRO_AMOUNT_DEFAULT_PERCENT))
        return GestureSlot(target, amount, decodeRelease(saved))
    }

    private fun decodeTarget(saved: JsonObjectReader, reverse: Boolean): GestureTarget =
        when (val key = saved.text(KEY_TARGET).orDefault(TARGET_OFF)) {
            TARGET_PITCH_BEND -> GestureTarget.PitchBend(reverse)
            TARGET_OFF -> GestureTarget.Off
            else -> {
                val macro = MACROS_BY_KEY[key]
                if (macro == null) {
                    saved.difference(KEY_TARGET, "unknown choice")
                    GestureTarget.Off
                } else {
                    GestureTarget.MacroTarget(macro)
                }
            }
        }

    private fun decodeRelease(saved: JsonObjectReader): GestureRelease {
        if (saved.isNumber(KEY_RELEASE)) {
            val ms = saved.whole(KEY_RELEASE)
            if (ms is SavedValue.Present && ms.value !in GestureMath.GLIDE_MIN_MS..GestureMath.GLIDE_MAX_MS) {
                saved.difference(KEY_RELEASE, "out of range")
            }
            return ms.map(GestureMath::releaseOf).orDefault(GestureRelease.Hold)
        }
        val key = saved.text(KEY_RELEASE).orDefault(RELEASE_HOLD)
        if (key != RELEASE_OFF && key != RELEASE_HOLD) saved.difference(KEY_RELEASE, "unknown choice")
        return if (key == RELEASE_OFF) GestureRelease.Off else GestureRelease.Hold
    }

    private fun encodeSlot(slot: GestureSlot): Json.Obj {
        val target = slot.target
        val targetKey =
            when (target) {
                GestureTarget.Off -> TARGET_OFF
                is GestureTarget.MacroTarget -> target.macro.key
                is GestureTarget.PitchBend -> TARGET_PITCH_BEND
            }
        val release =
            when (val release = slot.release) {
                GestureRelease.Off -> Json.Str(RELEASE_OFF)
                GestureRelease.Hold -> Json.Str(RELEASE_HOLD)
                is GestureRelease.Glide -> Json.Num(release.ms.toDouble())
            }
        return Json.Obj(
            linkedMapOf(
                KEY_TARGET to Json.Str(targetKey),
                KEY_REVERSE to Json.Bool(target is GestureTarget.PitchBend && target.reverse),
                KEY_AMOUNT to Json.Num(slot.amount.toDouble()),
                KEY_RELEASE to release,
            ),
        )
    }

    private fun decodeMacros(saved: JsonObjectReader): MacroPositions {
        saved.noteOthersThan(MACROS_BY_KEY.keys)
        return Macro.entries.fold(MacroPositions()) { positions, macro ->
            positions.with(macro, saved.clampedNumber(macro.key, MacroPositions::clamp).orDefault(positions.of(macro)))
        }
    }

    private fun decodeMacroStrengths(saved: JsonObjectReader): MacroStrengths {
        saved.noteOthersThan(EFFECTS_BY_KEY.keys)
        return EFFECTS_BY_KEY.entries.fold(MacroStrengths.FULL) { strengths, (key, effect) ->
            strengths.with(effect, saved.clampedNumber(key, MacroStrengths::clamp).orDefault(strengths.percent(effect)))
        }
    }
}
