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
    private val EFFECTS_BY_KEY: Map<String, Effect> = FxCardId.entries.mapNotNull { card -> card.effect?.let { card.key to it } }.toMap()

    fun decode(saved: JsonObjectReader, catalogueRows: List<ParameterRow>): SavedPresets {
        saved.noteOthersThan(listOf(KEY_ACTIVE_ID, KEY_PRESETS))
        val ids = HashSet<PresetId>()
        val presets =
            saved.children(KEY_PRESETS).mapNotNull { sound ->
                decodePreset(sound, catalogueRows)?.takeIf { doc -> ids.add(doc.id).also { if (!it) sound.damage(KEY_ID, "repeated") } }
            }
        val activeId = saved.text(KEY_ACTIVE_ID)
        if (activeId?.isBlank() == true) saved.damage(KEY_ACTIVE_ID, "blank")
        return SavedPresets(activeId?.takeIf { it.isNotBlank() }?.let(::PresetId), presets)
    }

    fun encode(saved: SavedPresets, catalogueRows: List<ParameterRow>): Json.Obj {
        val fields = LinkedHashMap<String, Json>()
        saved.activeId?.let { fields[KEY_ACTIVE_ID] = Json.Str(it.value) }
        fields[KEY_PRESETS] = Json.Arr(saved.presets.map { encodePreset(it, catalogueRows) })
        return Json.Obj(fields)
    }

    private fun decodePreset(saved: JsonObjectReader, catalogueRows: List<ParameterRow>): PresetDocument? {
        val id = saved.requiredText(KEY_ID)
        val bank = saved.requiredText(KEY_BANK)
        if (id == null || bank == null) return null
        saved.noteOthersThan(SOUND_KEYS)
        return PresetDocument(
            id = PresetId(id),
            name = decodeName(saved),
            pinned = saved.switch(KEY_PINNED) ?: false,
            bank = BankId(bank),
            rows = saved.child(KEY_ROWS)?.let { decodeRows(it, catalogueRows) }.orEmpty(),
            visibleFxTabs = decodeVisibleTabs(saved) ?: FxCardId.DEFAULT_VISIBLE,
            pitch = saved.child(KEY_PITCH)?.let(::decodePitch) ?: PitchState(),
            gestures = saved.child(KEY_GESTURES)?.let(::decodeGestures) ?: GestureSlots.OFF,
            macros = saved.child(KEY_MACROS)?.let(::decodeMacros) ?: MacroPositions(),
            macroStrengths = saved.child(KEY_MACRO_STRENGTHS)?.let(::decodeMacroStrengths) ?: MacroStrengths.FULL,
        )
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
        val text = if (saved.has(KEY_NAME_TEXT)) saved.text(KEY_NAME_TEXT) else null
        val number = if (saved.has(KEY_NAME_NUMBER)) saved.whole(KEY_NAME_NUMBER) else null
        val clamped = clampPresetName(text.orEmpty())
        if (text != null && clamped != text) saved.difference(KEY_NAME_TEXT, "clamped")
        if (number != null && number < 1) saved.difference(KEY_NAME_NUMBER, "out of range")
        return when {
            clamped.isNotEmpty() -> PresetName.Typed(clamped)
            number != null && number >= 1 -> PresetName.Default(number)
            else -> PresetName.Factory
        }
    }

    private fun decodeRows(saved: JsonObjectReader, catalogueRows: List<ParameterRow>): Map<String, Float> {
        val soundRows = catalogueRows.filter { it.saved == RowSaved.Sound }
        saved.noteOthersThan(soundRows.map { it.key })
        val out = LinkedHashMap<String, Float>()
        for (row in soundRows) row.readFrom(saved)?.let { out[row.key] = it }
        return out
    }

    private fun encodeRows(values: Map<String, Float>, catalogueRows: List<ParameterRow>): Json.Obj {
        val out = LinkedHashMap<String, Json>()
        for (row in catalogueRows) {
            if (row.saved == RowSaved.Sound) values[row.key]?.let { out[row.key] = row.toJson(it) }
        }
        return Json.Obj(out)
    }

    private fun decodeVisibleTabs(saved: JsonObjectReader): Set<FxCardId>? =
        saved.texts(KEY_VISIBLE_FX_TABS)?.mapNotNullTo(LinkedHashSet()) { key ->
            FX_CARDS_BY_KEY[key].also { if (it == null) saved.difference(KEY_VISIBLE_FX_TABS, "unknown tab") }
        }

    private fun decodePitch(saved: JsonObjectReader): PitchState {
        saved.noteOthersThan(listOf(KEY_TRANSPOSE, KEY_OCTAVE, KEY_FINE_TUNE_CENTS))
        return PitchState(
            transpose = saved.clampedWhole(KEY_TRANSPOSE, PitchMath::clampTranspose) ?: 0,
            octave = saved.clampedWhole(KEY_OCTAVE, PitchMath::clampOctave) ?: 0,
            fineTuneCents = saved.clampedWhole(KEY_FINE_TUNE_CENTS, PitchMath::clampFineTuneCents) ?: 0,
        )
    }

    private fun JsonObjectReader.clampedWhole(key: String, clamp: (Int) -> Int): Int? =
        whole(key)?.let { value -> clamp(value).also { if (it != value) difference(key, "out of range") } }

    private fun JsonObjectReader.clampedNumber(key: String, clamp: (Float) -> Float): Float? =
        number(key)?.let { value -> clamp(value).also { if (it != value) difference(key, "out of range") } }

    private fun decodeGestures(saved: JsonObjectReader): GestureSlots {
        saved.noteOthersThan(GestureDirection.entries.map { it.key })
        return GestureDirection.entries.fold(GestureSlots.OFF) { slots, direction ->
            saved.child(direction.key)?.let { slots.with(direction, decodeSlot(it)) } ?: slots
        }
    }

    private fun decodeSlot(saved: JsonObjectReader): GestureSlot {
        saved.noteOthersThan(listOf(KEY_TARGET, KEY_REVERSE, KEY_AMOUNT, KEY_RELEASE))
        val target = decodeTarget(saved, reverse = saved.switch(KEY_REVERSE) ?: false)
        val amount =
            saved.clampedNumber(KEY_AMOUNT) { GestureMath.clampAmount(target, it) }
                ?: GestureMath.amountFor(GestureTarget.Off, target, GestureMath.MACRO_AMOUNT_DEFAULT_PERCENT)
        return GestureSlot(target, amount, decodeRelease(saved))
    }

    private fun decodeTarget(saved: JsonObjectReader, reverse: Boolean): GestureTarget =
        when (val key = saved.text(KEY_TARGET)) {
            TARGET_PITCH_BEND -> GestureTarget.PitchBend(reverse)
            null, TARGET_OFF -> GestureTarget.Off
            else -> {
                val macro = MACROS_BY_KEY[key]
                if (macro == null) saved.difference(KEY_TARGET, "unknown choice")
                macro?.let(GestureTarget::MacroTarget) ?: GestureTarget.Off
            }
        }

    private fun decodeRelease(saved: JsonObjectReader): GestureRelease {
        if (saved.isNumber(KEY_RELEASE)) {
            val ms = saved.whole(KEY_RELEASE)
            if (ms != null && ms !in GestureMath.GLIDE_MIN_MS..GestureMath.GLIDE_MAX_MS) saved.difference(KEY_RELEASE, "out of range")
            return ms?.let(GestureMath::releaseOf) ?: GestureRelease.Hold
        }
        val key = saved.text(KEY_RELEASE)
        if (key != null && key != RELEASE_OFF && key != RELEASE_HOLD) saved.difference(KEY_RELEASE, "unknown choice")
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
            saved.clampedNumber(macro.key, MacroPositions::clamp)?.let { positions.with(macro, it) } ?: positions
        }
    }

    private fun decodeMacroStrengths(saved: JsonObjectReader): MacroStrengths {
        saved.noteOthersThan(EFFECTS_BY_KEY.keys)
        return EFFECTS_BY_KEY.entries.fold(MacroStrengths.FULL) { strengths, (key, effect) ->
            saved.clampedNumber(key, MacroStrengths::clamp)?.let { strengths.with(effect, it) } ?: strengths
        }
    }
}
