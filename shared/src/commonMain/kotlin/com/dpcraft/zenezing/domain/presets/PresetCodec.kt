package com.dpcraft.zenezing.domain.presets

import com.dpcraft.zenezing.domain.bank.BankId
import com.dpcraft.zenezing.domain.bank.FIRST_BANK
import com.dpcraft.zenezing.domain.catalogue.Effect
import com.dpcraft.zenezing.domain.catalogue.FxCardId
import com.dpcraft.zenezing.domain.catalogue.MacroStrengths
import com.dpcraft.zenezing.domain.catalogue.ParameterRow
import com.dpcraft.zenezing.domain.catalogue.clamp
import com.dpcraft.zenezing.domain.gesture.GestureDirection
import com.dpcraft.zenezing.domain.gesture.GestureMath
import com.dpcraft.zenezing.domain.gesture.GestureRelease
import com.dpcraft.zenezing.domain.gesture.GestureSlot
import com.dpcraft.zenezing.domain.gesture.GestureSlots
import com.dpcraft.zenezing.domain.gesture.GestureTarget
import com.dpcraft.zenezing.domain.gesture.Macro
import com.dpcraft.zenezing.domain.gesture.MacroPositions
import com.dpcraft.zenezing.domain.json.Json
import com.dpcraft.zenezing.domain.json.JsonParse
import com.dpcraft.zenezing.domain.json.parseJson
import com.dpcraft.zenezing.domain.json.writeJson
import com.dpcraft.zenezing.domain.pitch.PitchMath
import com.dpcraft.zenezing.domain.pitch.PitchState

/*
 * Persisted preset library format `presets.v1.json` (app private storage) and `presets/factory.v1.json` (bundled asset).
 * This comment is the format's one definition. UTF-8 JSON without BOM; unknown keys at library, preset, row, and tab
 * level are preserved across load and save for downgrade safety.
 *
 * {
 *   "schemaVersion": 1,               positive int; > 1 loads as readOnlyNewerSchema and is never overwritten
 *   "activeId": "<preset id>",        must match a preset's id (falls back to first preset if absent/unknown)
 *   "presets": [                      non-empty ordered array
 *     {
 *       "id": "<preset id>",          unique non-blank string
 *       "nameKind": "factory"|"default"|"typed",
 *       "nameBank": "<bank id>",      present when nameKind == "factory"
 *       "nameNumber": 1,              present when nameKind == "default" (>= 1)
 *       "nameText": "<text>",         present when nameKind == "typed"
 *       "pinned": true,               at most 4 presets pinned (PresetLibrary.MAX_PINNED_PRESETS)
 *       "bank": "<bank id>",          non-blank bank key
 *       "rows": { "<key>": 30.0 },    base values of Persist rows + unknown future keys (never phone settings/latches)
 *       "visibleFxTabs": ["input", "output"],   FxCardId keys + unknown future keys
 *       "pitch": { "transpose": 0, "octave": 0, "fineTuneCents": 0 },
 *       "gestures": {                 optional; absent, or another version: every direction Off (another version's block is
 *                                     written back unchanged while every direction stays Off; "macros" the same at all 0)
 *         "version": 1,
 *         "up": { "target": "off"|"space"|"magic"|"crunch"|"tone"|"pitch_bend", "reverse": false, "amount": 100,
 *                 "release": "off"|"hold"|<ms 10..600> },    also "down", "left", "right"; a missing one is Off.
 *       },                                                     amount: percent (macro) or semitones 0..12 (pitch_bend)
 *       "macros": { "version": 1, "space": 0.0, "magic": 0.0, "crunch": 0.0, "tone": 0.0 }   optional; positions 0..1
 *       "macroStrengths": { "version": 1, "delay": 50 }   optional; percent 0..100 per effect, keyed by its FxCardId key; only the
 *                                     effects below 100 are written, a missing one reads 100; absent or another version: all 100
 *                                     (another version's block is written back while every effect stays at 100)
 *     }
 *   ]
 * }
 */

/** Outcome of decoding a preset library JSON string. */
sealed interface PresetDecodeResult {
    data class Valid(val library: PresetLibrary) : PresetDecodeResult

    data class Invalid(val reason: String) : PresetDecodeResult
}

/** Pure JSON codec for [PresetLibrary] and [PresetDocument]. */
object PresetCodec {
    private const val KEY_SCHEMA_VERSION = "schemaVersion"
    private const val KEY_ACTIVE_ID = "activeId"
    private const val KEY_PRESETS = "presets"

    private const val KEY_ID = "id"
    private const val KEY_NAME_KIND = "nameKind"
    private const val KEY_NAME_BANK = "nameBank"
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
    private const val KEY_VERSION = "version"
    private const val KEY_TARGET = "target"
    private const val KEY_REVERSE = "reverse"
    private const val KEY_AMOUNT = "amount"
    private const val KEY_RELEASE = "release"
    private const val GESTURES_VERSION = 1
    private const val MACROS_VERSION = 1
    private const val MACRO_STRENGTHS_VERSION = 1
    private const val TARGET_OFF = "off"
    private const val TARGET_PITCH_BEND = "pitch_bend"
    private const val RELEASE_OFF = "off"
    private const val RELEASE_HOLD = "hold"

    private const val NAME_KIND_FACTORY = "factory"
    private const val NAME_KIND_DEFAULT = "default"
    private const val NAME_KIND_TYPED = "typed"

    private val KNOWN_LIBRARY_KEYS = setOf(KEY_SCHEMA_VERSION, KEY_ACTIVE_ID, KEY_PRESETS)
    private val KNOWN_PRESET_KEYS =
        setOf(
            KEY_ID,
            KEY_NAME_KIND,
            KEY_NAME_BANK,
            KEY_NAME_NUMBER,
            KEY_NAME_TEXT,
            KEY_PINNED,
            KEY_BANK,
            KEY_ROWS,
            KEY_VISIBLE_FX_TABS,
            KEY_PITCH,
            KEY_GESTURES,
            KEY_MACROS,
            KEY_MACRO_STRENGTHS,
        )

    private val FX_CARDS_BY_KEY: Map<String, FxCardId> = FxCardId.entries.associateBy { it.key }
    private val MACROS_BY_KEY: Map<String, Macro> = Macro.entries.associateBy { it.key }

    // An effect's key is its card's: one persisted name per effect (Resonator has no card and no macro row, so it is never written).
    private val EFFECTS_BY_KEY: Map<String, Effect> = FxCardId.entries.mapNotNull { card -> card.effect?.let { card.key to it } }.toMap()

    /** Decodes [text] into a validated [PresetLibrary]; rejects oversized, malformed, or schema<=0 payloads. */
    fun decodeLibrary(text: String, catalogueRows: List<ParameterRow>): PresetDecodeResult {
        val result =
            if (text.encodeToByteArray().size > PresetLibrary.MAX_FILE_BYTES) {
                PresetDecodeResult.Invalid("file exceeds ${PresetLibrary.MAX_FILE_BYTES} bytes")
            } else {
                when (val parsed = parseJson(text)) {
                    is JsonParse.Invalid -> PresetDecodeResult.Invalid("invalid JSON: ${parsed.reason} at ${parsed.offset}")
                    is JsonParse.Parsed -> {
                        val root = parsed.value as? Json.Obj
                        if (root == null) PresetDecodeResult.Invalid("root is not an object") else decodeLibraryJson(root, catalogueRows)
                    }
                }
            }
        return result
    }

    /** Decodes an already parsed library object [root] (the state file's `presets` section); no file size check. */
    fun decodeLibraryJson(root: Json.Obj, catalogueRows: List<ParameterRow>): PresetDecodeResult {
        val schemaVersion = root.int(KEY_SCHEMA_VERSION)
        val presetsArr = (root.fields[KEY_PRESETS] as? Json.Arr)?.items
        return when {
            schemaVersion == null || schemaVersion <= 0 -> PresetDecodeResult.Invalid("missing or non-positive schemaVersion")
            presetsArr == null -> PresetDecodeResult.Invalid("missing presets array")
            presetsArr.isEmpty() -> PresetDecodeResult.Invalid("presets array is empty")
            else -> decodePresetsList(root, schemaVersion, presetsArr, catalogueRows)
        }
    }

    private fun decodePresetsList(
        root: Json.Obj,
        schemaVersion: Int,
        presetsArr: List<Json>,
        catalogueRows: List<ParameterRow>,
    ): PresetDecodeResult {
        val rowsByKey = catalogueRows.associateBy { it.key }
        val presets = ArrayList<PresetDocument>(presetsArr.size)
        val seenIds = HashSet<PresetId>(presetsArr.size)
        var pinnedCount = 0
        var error: String? = null
        var i = 0
        while (i < presetsArr.size && error == null) {
            val obj = presetsArr[i] as? Json.Obj
            val doc = obj?.let { decodePreset(it, rowsByKey, pinnedCount < PresetLibrary.MAX_PINNED_PRESETS) }
            when {
                obj == null -> error = "preset[$i] is not an object"
                doc == null -> error = "preset[$i] is invalid"
                !seenIds.add(doc.id) -> error = "duplicate preset id: ${doc.id.value}"
                else -> {
                    if (doc.pinned) pinnedCount++
                    presets.add(doc)
                }
            }
            i++
        }
        if (error != null) return PresetDecodeResult.Invalid(error)

        val requestedActive = root.string(KEY_ACTIVE_ID)?.takeIf { it.isNotBlank() }?.let(::PresetId)
        val activeId = if (requestedActive != null && requestedActive in seenIds) requestedActive else presets.first().id
        val unknownFields = root.fields.filterKeys { it !in KNOWN_LIBRARY_KEYS }

        return PresetDecodeResult.Valid(
            PresetLibrary(
                schemaVersion = schemaVersion,
                activeId = activeId,
                presets = presets,
                readOnlyNewerSchema = schemaVersion > PresetLibrary.CURRENT_SCHEMA_VERSION,
                unknownFields = unknownFields,
            ),
        )
    }

    /** Serialises [library] to compact JSON, preserving unknown keys. */
    fun encodeLibrary(library: PresetLibrary): String = writeJson(encodeLibraryJson(library))

    /** [library] as the JSON object [encodeLibrary] writes, preserving unknown keys. */
    fun encodeLibraryJson(library: PresetLibrary): Json.Obj {
        val fields = LinkedHashMap<String, Json>()
        for ((k, v) in library.unknownFields) {
            if (k !in KNOWN_LIBRARY_KEYS) fields[k] = v
        }
        fields[KEY_SCHEMA_VERSION] = Json.Num(library.schemaVersion.toDouble())
        fields[KEY_ACTIVE_ID] = Json.Str(library.activeId.value)
        fields[KEY_PRESETS] = Json.Arr(library.presets.map(::encodePreset))
        return Json.Obj(fields)
    }

    /** [library] without the active Sound's other-version gestures block: once the Sound sets a direction, a later clear saves its own. */
    fun ownGestures(library: PresetLibrary): PresetLibrary = withoutActiveUnknown(library, KEY_GESTURES)

    /** [library] without the active Sound's other-version macros block: once the Sound moves a macro, a later reset saves its own. */
    fun ownMacros(library: PresetLibrary): PresetLibrary = withoutActiveUnknown(library, KEY_MACROS)

    /** [library] without the active Sound's other-version macro strengths block: once the Sound sets a strength, a reset saves its own. */
    fun ownMacroStrengths(library: PresetLibrary): PresetLibrary = withoutActiveUnknown(library, KEY_MACRO_STRENGTHS)

    private fun withoutActiveUnknown(library: PresetLibrary, key: String): PresetLibrary {
        if (key !in library.activePreset().unknownFields) return library
        return library.copy(
            presets = library.presets.map { if (it.id == library.activeId) it.copy(unknownFields = it.unknownFields - key) else it },
        )
    }

    private fun decodePreset(
        obj: Json.Obj,
        rowsByKey: Map<String, ParameterRow>,
        allowPin: Boolean,
    ): PresetDocument? {
        val idStr = obj.string(KEY_ID)?.takeIf { it.isNotBlank() }
        val bank = BankId(obj.string(KEY_BANK)?.takeIf { it.isNotBlank() } ?: FIRST_BANK.value)
        val name = if (idStr != null) decodeName(obj, bank) else null
        return if (idStr == null || name == null) {
            null
        } else {
            val pinned = ((obj.fields[KEY_PINNED] as? Json.Bool)?.value ?: false) && allowPin
            val rows = decodeRows(obj.fields[KEY_ROWS] as? Json.Obj, rowsByKey)
            val (visibleTabs, unknownTabs) = decodeVisibleTabs(obj.fields[KEY_VISIBLE_FX_TABS] as? Json.Arr)
            val pitch = decodePitch(obj.fields[KEY_PITCH] as? Json.Obj)
            val gestures = decodeGestures(obj.fields[KEY_GESTURES] as? Json.Obj)
            val macros = decodeMacros(obj.fields[KEY_MACROS] as? Json.Obj)
            val macroStrengths = decodeMacroStrengths(obj.fields[KEY_MACRO_STRENGTHS] as? Json.Obj)
            val unknownFields =
                obj.fields.filter { (k, v) ->
                    k !in KNOWN_PRESET_KEYS || (k == KEY_GESTURES && otherVersion(v, GESTURES_VERSION)) ||
                        (k == KEY_MACROS && otherVersion(v, MACROS_VERSION)) ||
                        (k == KEY_MACRO_STRENGTHS && otherVersion(v, MACRO_STRENGTHS_VERSION))
                }
            PresetDocument(
                id = PresetId(idStr),
                name = name,
                pinned = pinned,
                bank = bank,
                rows = rows,
                visibleFxTabs = visibleTabs,
                unknownVisibleFxTabs = unknownTabs,
                pitch = pitch,
                gestures = gestures,
                macros = macros,
                macroStrengths = macroStrengths,
                unknownFields = unknownFields,
            )
        }
    }

    private fun decodeName(obj: Json.Obj, fallbackBank: BankId): PresetName? =
        when (obj.string(KEY_NAME_KIND)) {
            NAME_KIND_FACTORY -> {
                val bankKey = obj.string(KEY_NAME_BANK)?.takeIf { it.isNotBlank() } ?: fallbackBank.value
                PresetName.Factory(BankId(bankKey))
            }
            NAME_KIND_DEFAULT -> {
                val number = obj.int(KEY_NAME_NUMBER)?.takeIf { it >= 1 } ?: return null
                PresetName.Default(number)
            }
            NAME_KIND_TYPED -> {
                val text = clampPresetName(obj.string(KEY_NAME_TEXT).orEmpty())
                if (text.isEmpty()) return null
                PresetName.Typed(text)
            }
            else -> null
        }

    private fun decodeRows(rowsObj: Json.Obj?, rowsByKey: Map<String, ParameterRow>): Map<String, Float> {
        if (rowsObj == null) return emptyMap()
        val out = LinkedHashMap<String, Float>()
        for ((key, rawJson) in rowsObj.fields) {
            val floatVal = (rawJson as? Json.Num)?.value?.toFloat()
            if (floatVal != null && floatVal.isFinite()) {
                val catalogueRow = rowsByKey[key]
                if (catalogueRow == null) {
                    // Unknown future row key: preserve verbatim for downgrade safety.
                    out[key] = floatVal
                } else if (catalogueRow.persist) {
                    out[key] = catalogueRow.clamp(floatVal)
                }
            }
        }
        return out
    }

    private fun decodeVisibleTabs(arr: Json.Arr?): Pair<Set<FxCardId>, List<String>> {
        if (arr == null) return FxCardId.DEFAULT_VISIBLE to emptyList()
        val known = LinkedHashSet<FxCardId>()
        val unknown = ArrayList<String>()
        for (item in arr.items) {
            val key = (item as? Json.Str)?.value ?: continue
            val card = FX_CARDS_BY_KEY[key]
            if (card != null) known.add(card) else unknown.add(key)
        }
        return known to unknown
    }

    private fun decodePitch(pitchObj: Json.Obj?): PitchState {
        if (pitchObj == null) return PitchState()
        val transpose = PitchMath.clampTranspose(pitchObj.int(KEY_TRANSPOSE) ?: 0)
        val octave = PitchMath.clampOctave(pitchObj.int(KEY_OCTAVE) ?: 0)
        val fineTuneCents = PitchMath.clampFineTuneCents(pitchObj.int(KEY_FINE_TUNE_CENTS) ?: 0)
        return PitchState(transpose = transpose, octave = octave, fineTuneCents = fineTuneCents)
    }

    private fun encodePreset(doc: PresetDocument): Json.Obj {
        val fields = LinkedHashMap<String, Json>()
        for ((k, v) in doc.unknownFields) {
            if (k !in KNOWN_PRESET_KEYS) fields[k] = v
        }
        fields[KEY_ID] = Json.Str(doc.id.value)
        when (val name = doc.name) {
            is PresetName.Factory -> {
                fields[KEY_NAME_KIND] = Json.Str(NAME_KIND_FACTORY)
                fields[KEY_NAME_BANK] = Json.Str(name.bank.value)
            }
            is PresetName.Default -> {
                fields[KEY_NAME_KIND] = Json.Str(NAME_KIND_DEFAULT)
                fields[KEY_NAME_NUMBER] = Json.Num(name.number.toDouble())
            }
            is PresetName.Typed -> {
                fields[KEY_NAME_KIND] = Json.Str(NAME_KIND_TYPED)
                fields[KEY_NAME_TEXT] = Json.Str(name.text)
            }
        }
        fields[KEY_PINNED] = Json.Bool(doc.pinned)
        fields[KEY_BANK] = Json.Str(doc.bank.value)
        val rowFields = LinkedHashMap<String, Json>()
        for ((k, v) in doc.rows) {
            if (v.isFinite()) rowFields[k] = Json.Num(v.toDouble())
        }
        fields[KEY_ROWS] = Json.Obj(rowFields)
        val tabItems = ArrayList<Json>(doc.visibleFxTabs.size + doc.unknownVisibleFxTabs.size)
        for (card in FxCardId.entries) {
            if (card in doc.visibleFxTabs) tabItems.add(Json.Str(card.key))
        }
        for (unknownKey in doc.unknownVisibleFxTabs) {
            tabItems.add(Json.Str(unknownKey))
        }
        fields[KEY_VISIBLE_FX_TABS] = Json.Arr(tabItems)
        fields[KEY_PITCH] =
            Json.Obj(
                linkedMapOf(
                    KEY_TRANSPOSE to Json.Num(doc.pitch.transpose.toDouble()),
                    KEY_OCTAVE to Json.Num(doc.pitch.octave.toDouble()),
                    KEY_FINE_TUNE_CENTS to Json.Num(doc.pitch.fineTuneCents.toDouble()),
                ),
            )
        // Downgrade safety: a newer build's block survives an older build's autosave until the user sets a direction or macro here.
        fields[KEY_GESTURES] = doc.unknownFields[KEY_GESTURES]?.takeIf { doc.gestures == GestureSlots.OFF } ?: encodeGestures(doc.gestures)
        fields[KEY_MACROS] = doc.unknownFields[KEY_MACROS]?.takeIf { doc.macros == MacroPositions() } ?: encodeMacros(doc.macros)
        fields[KEY_MACRO_STRENGTHS] =
            doc.unknownFields[KEY_MACRO_STRENGTHS]?.takeIf { doc.macroStrengths == MacroStrengths.FULL }
                ?: encodeMacroStrengths(doc.macroStrengths)
        return Json.Obj(fields)
    }

    private fun otherVersion(block: Json, version: Int): Boolean {
        val found = (block as? Json.Obj)?.int(KEY_VERSION)
        return found != null && found != version
    }

    private fun decodeGestures(obj: Json.Obj?): GestureSlots {
        if (obj == null || obj.int(KEY_VERSION) != GESTURES_VERSION) return GestureSlots.OFF
        var slots = GestureSlots.OFF
        for (direction in GestureDirection.entries) {
            val slotObj = obj.fields[direction.key] as? Json.Obj ?: continue
            slots = slots.with(direction, decodeSlot(slotObj))
        }
        return slots
    }

    // A bad value falls back to its default; the reducer's clamp then holds the slot in range.
    private fun decodeSlot(obj: Json.Obj): GestureSlot {
        val reverse = (obj.fields[KEY_REVERSE] as? Json.Bool)?.value ?: false
        val target =
            when (val key = obj.string(KEY_TARGET)) {
                TARGET_PITCH_BEND -> GestureTarget.PitchBend(reverse)
                null, TARGET_OFF -> GestureTarget.Off
                else -> MACROS_BY_KEY[key]?.let(GestureTarget::MacroTarget) ?: GestureTarget.Off
            }
        val defaultAmount = GestureMath.amountFor(GestureTarget.Off, target, GestureMath.MACRO_AMOUNT_DEFAULT_PERCENT)
        val amount = obj.float(KEY_AMOUNT) ?: defaultAmount
        val raw = obj.fields[KEY_RELEASE]
        val release =
            when {
                raw is Json.Num -> GestureRelease.Glide(raw.value.toInt())
                raw is Json.Str && raw.value == RELEASE_OFF -> GestureRelease.Off
                else -> GestureRelease.Hold
            }
        return GestureMath.clamp(GestureSlot(target, amount, release))
    }

    private fun encodeGestures(slots: GestureSlots): Json.Obj {
        val fields = LinkedHashMap<String, Json>()
        fields[KEY_VERSION] = Json.Num(GESTURES_VERSION.toDouble())
        for (direction in GestureDirection.entries) {
            val slot = slots.of(direction)
            val target = slot.target
            val slotFields = LinkedHashMap<String, Json>()
            slotFields[KEY_TARGET] =
                Json.Str(
                    when (target) {
                        GestureTarget.Off -> TARGET_OFF
                        is GestureTarget.MacroTarget -> target.macro.key
                        is GestureTarget.PitchBend -> TARGET_PITCH_BEND
                    },
                )
            slotFields[KEY_REVERSE] = Json.Bool(target is GestureTarget.PitchBend && target.reverse)
            slotFields[KEY_AMOUNT] = Json.Num(slot.amount.toDouble())
            slotFields[KEY_RELEASE] =
                when (val release = slot.release) {
                    GestureRelease.Off -> Json.Str(RELEASE_OFF)
                    GestureRelease.Hold -> Json.Str(RELEASE_HOLD)
                    is GestureRelease.Glide -> Json.Num(release.ms.toDouble())
                }
            fields[direction.key] = Json.Obj(slotFields)
        }
        return Json.Obj(fields)
    }

    private fun decodeMacros(obj: Json.Obj?): MacroPositions {
        if (obj == null || obj.int(KEY_VERSION) != MACROS_VERSION) return MacroPositions()
        var positions = MacroPositions()
        for (macro in Macro.entries) {
            val raw = obj.float(macro.key) ?: continue
            positions = positions.with(macro, raw.coerceIn(0f, 1f))
        }
        return positions
    }

    private fun encodeMacros(positions: MacroPositions): Json.Obj {
        val fields = LinkedHashMap<String, Json>()
        fields[KEY_VERSION] = Json.Num(MACROS_VERSION.toDouble())
        for (macro in Macro.entries) fields[macro.key] = Json.Num(positions.of(macro).toDouble())
        return Json.Obj(fields)
    }

    private fun decodeMacroStrengths(obj: Json.Obj?): MacroStrengths {
        if (obj == null || obj.int(KEY_VERSION) != MACRO_STRENGTHS_VERSION) return MacroStrengths.FULL
        var strengths = MacroStrengths.FULL
        for ((key, effect) in EFFECTS_BY_KEY) {
            val raw = obj.float(key) ?: continue
            strengths = strengths.with(effect, raw)
        }
        return strengths
    }

    private fun encodeMacroStrengths(strengths: MacroStrengths): Json.Obj {
        val fields = LinkedHashMap<String, Json>()
        fields[KEY_VERSION] = Json.Num(MACRO_STRENGTHS_VERSION.toDouble())
        for ((key, effect) in EFFECTS_BY_KEY) {
            val percent = strengths.percent(effect)
            if (percent != MacroStrengths.FULL_PERCENT) fields[key] = Json.Num(percent.toDouble())
        }
        return Json.Obj(fields)
    }

    private fun Json.Obj.string(key: String): String? = (fields[key] as? Json.Str)?.value

    private fun Json.Obj.float(key: String): Float? = (fields[key] as? Json.Num)?.value?.toFloat()?.takeIf { it.isFinite() }

    private fun Json.Obj.int(key: String): Int? {
        val d = (fields[key] as? Json.Num)?.value ?: return null
        val i = d.toInt()
        return if (d == i.toDouble()) i else null
    }
}
