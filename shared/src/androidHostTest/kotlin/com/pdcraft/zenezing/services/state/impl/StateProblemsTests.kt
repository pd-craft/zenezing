package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.bank.BANK_CELLO
import com.pdcraft.zenezing.domain.bank.BankDefinition
import com.pdcraft.zenezing.domain.bank.BankFailure
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.MacroStrengths
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.gesture.GestureRelease
import com.pdcraft.zenezing.domain.gesture.GestureSlot
import com.pdcraft.zenezing.domain.gesture.GestureSlots
import com.pdcraft.zenezing.domain.gesture.MacroPositions
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetDocument
import com.pdcraft.zenezing.domain.presets.PresetId
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.presets.PresetName
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.services.state.api.BankPayload
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.EngineBank
import com.pdcraft.zenezing.services.state.api.GestureState
import com.pdcraft.zenezing.services.state.api.Lane
import com.pdcraft.zenezing.services.state.api.Layer
import com.pdcraft.zenezing.services.state.api.LiveGesture
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.services.state.api.PresetState
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.RequestId
import com.pdcraft.zenezing.services.state.api.Sounds
import com.pdcraft.zenezing.services.state.api.State
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.lang.reflect.WildcardType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * How every field of the store's state stays valid. A new field, also one of a new type anywhere in the state, fails
 * [EveryField_SaysWhatKeepsItValid] until it has its line here: an invalid value that [stateProblems] reports, one that its type
 * refuses, or the reason why no value of it can be invalid.
 */
@Suppress("FunctionName")
class StateProblemsTests {
    private sealed interface Held

    /** States with this field broken, each reported by [stateProblems]. */
    private class Checked(vararg val broken: State) : Held

    /** Builds an invalid value, which throws. */
    private class ByType(val build: () -> Any) : Held

    private class Needless(val why: String) : Held

    private val rows = ParameterCatalogue.rows
    private val factory = FactoryPresets.defaultLibrary()
    private val valid = assertIs<Result.Applied>(reduce(State.initial(rows), PresetsLoaded(factory, factory))).state
    private val sound = factory.presets.first()
    private val request = RequestId(1)

    private fun row(key: String): Int = ParameterCatalogue.idOf(rows, key).index

    private fun base(key: String, value: Float): State = valid.with(base = valid.copyBase().also { it[row(key)] = value })

    private fun parked(value: Float): State =
        valid.with(base = valid.copyBase(), lastOn = valid.copyLastOn().also { it[row("delay.mix")] = value })

    private fun library(key: String, value: Float): PresetLibrary =
        factory.copy(presets = factory.presets.map { if (it.id == sound.id) it.copy(rows = mapOf(key to value)) else it })

    private fun touching(finger: LiveGesture = LiveGesture(1L, 0f, 0f), x: Float = 0f, y: Float = 0f): State =
        valid.withGesture(GestureState.Touching(finger, x, y))

    private fun released(laneX: Lane = Lane.Idle, laneY: Lane = Lane.Idle): State = valid.withGesture(GestureState.Released(laneX, laneY))

    private fun gliding(value: Float, from: Float): Lane = Lane.Gliding(value, from, durationMs = 100, startNs = 0L)

    private val otherBank = checkNotNull(listOf(FIRST_BANK, BANK_CELLO).firstOrNull { it != factory.activePreset().bank })
    private val activeBank = factory.activePreset().bank

    private fun playing(bank: BankId): EngineBank = EngineBank.Playing(BankDefinition(bank, emptyList()))

    private val state: Map<String, Held> =
        mapOf(
            "rows" to Needless("the catalogue, the same list for the whole run; StoreTests checks its rows"),
            "base" to
                Checked(
                    base("delay.mix", Float.NaN), base("delay.mix", Float.POSITIVE_INFINITY),
                    base("delay.mix", -1f), base("delay.mix", 101f),
                    base("delay.mode", 0.5f),
                ),
            "lastOn" to Checked(parked(Float.NEGATIVE_INFINITY), parked(101f)),
            "layers" to Checked(valid.withLayers(listOf(Layer.Settings, Layer.About, Layer.Settings))),
            "bank" to Checked(valid.withBank(BankState.Loading(otherBank, request)), valid.withBank(BankState.None)),
            "settings" to Checked(valid.withPlayView(PlayView.Quick).withSettings(Settings(showFxTabs = false))),
            "visibleFxTabs" to Needless("a set of enum entries"),
            "pitch" to ByType { PitchState(transpose = Int.MAX_VALUE) },
            "presets" to Checked(valid.withPresets(PresetState(Sounds.Loaded(library("delay.mix", 101f), factory = factory)))),
            "engineBank" to
                Checked(
                    valid.withBank(BankState.Ready(activeBank, request)),
                    valid.withBank(BankState.Ready(activeBank, request), engineBank = playing(otherBank)),
                ),
            "gestureSlots" to ByType { GestureSlots(up = GestureSlot(amount = Float.NaN)) },
            "macros" to ByType { MacroPositions(space = Float.NaN) },
            "macroStrengths" to ByType { MacroStrengths.FULL.with(Effect.Delay, Float.NaN) },
            "gesture" to Checked(touching(x = Float.NaN)),
            "celebration" to Needless("a count that only grows from 0"),
            "demoPlaying" to Checked(valid.withDemoPlaying(true)),
            "playView" to Checked(valid.withSettings(Settings(showPro = false)).withPlayView(PlayView.Pro)),
        )

    private val nested: Map<Class<*>, Map<String, Held>> =
        mapOf(
            Settings::class.java to
                mapOf(
                    "minVelocity" to ByType { Settings(minVelocity = 0) },
                    "maxVelocity" to ByType { Settings(maxVelocity = 0) },
                    "mediumFrom" to ByType { Settings(mediumFrom = 0) },
                    "loudFrom" to ByType { Settings(loudFrom = 0) },
                    "formInMs" to ByType { Settings(formInMs = -1) },
                    "formOutMs" to ByType { Settings(formOutMs = -1) },
                    "formHits" to ByType { Settings(formHits = -1) },
                ),
            PitchState::class.java to
                mapOf(
                    "transpose" to ByType { PitchState(transpose = Int.MIN_VALUE) },
                    "octave" to ByType { PitchState(octave = 2) },
                    "fineTuneCents" to ByType { PitchState(fineTuneCents = 51) },
                ),
            Sounds.Loaded::class.java to
                mapOf(
                    "library" to Checked(valid.withPresets(PresetState(Sounds.Loaded(library("output.limiter", 0f), factory = factory)))),
                    "factory" to Checked(valid.withPresets(PresetState(Sounds.Loaded(factory, factory = library("gone", 0f))))),
                ),
            PresetState::class.java to
                mapOf(
                    "sounds" to Checked(valid.withPresets(PresetState(Sounds.Loaded(library("delay.mix", -1f), factory = factory)))),
                    "dirtyRevision" to Needless("a count that only grows; any value saves"),
                    "switchRevision" to Needless("a count that only grows; any value saves"),
                ),
            PresetLibrary::class.java to
                mapOf(
                    "activeId" to ByType { factory.copy(activeId = PresetId("gone")) },
                    "presets" to ByType { factory.copy(presets = factory.presets + sound) },
                ),
            PresetDocument::class.java to
                mapOf(
                    "id" to ByType { PresetId(" ") },
                    "name" to ByType { PresetName.Typed("") },
                    "bank" to ByType { BankId("") },
                    "rows" to
                        Checked(
                            valid.withPresets(PresetState(Sounds.Loaded(library("reverb.freeze", 1f), factory = factory))),
                            valid.withPresets(PresetState(Sounds.Loaded(library("delay.mode", 0.5f), factory = factory))),
                        ),
                    "visibleFxTabs" to Needless("a set of enum entries"),
                    "pitch" to ByType { PitchState(octave = Int.MAX_VALUE) },
                    "gestures" to ByType { GestureSlots(down = GestureSlot(amount = -1f)) },
                    "macros" to ByType { MacroPositions(tone = -1f) },
                    "macroStrengths" to ByType { MacroStrengths.FULL.with(Effect.Delay, Float.POSITIVE_INFINITY) },
                ),
            GestureSlots::class.java to
                mapOf(
                    "up" to ByType { GestureSlots(up = GestureSlot(amount = 101f)) },
                    "down" to ByType { GestureSlots(down = GestureSlot(amount = 101f)) },
                    "left" to ByType { GestureSlots(left = GestureSlot(amount = 101f)) },
                    "right" to ByType { GestureSlots(right = GestureSlot(amount = 101f)) },
                ),
            PresetName.Typed::class.java to mapOf("text" to ByType { PresetName.Typed(" a") }),
            PresetName.Default::class.java to mapOf("number" to ByType { PresetName.Default(0) }),
            MacroStrengths::class.java to mapOf("percent" to ByType { MacroStrengths.FULL.with(Effect.Delay, Float.NaN) }),
            GestureRelease.Glide::class.java to mapOf("ms" to ByType { GestureRelease.Glide(601) }),
            GestureSlot::class.java to
                mapOf(
                    "target" to Needless("every target is an enum entry or a switch"),
                    "amount" to ByType { GestureSlot(amount = 101f) },
                    "release" to ByType { GestureRelease.Glide(0) },
                ),
            MacroPositions::class.java to
                mapOf(
                    "space" to ByType { MacroPositions(space = 2f) },
                    "magic" to ByType { MacroPositions(magic = 2f) },
                    "crunch" to ByType { MacroPositions(crunch = 2f) },
                    "tone" to ByType { MacroPositions(tone = 2f) },
                ),
            GestureState.Touching::class.java to
                mapOf(
                    "finger" to Checked(touching(LiveGesture(1L, Float.NaN, Float.NaN))),
                    "x" to Checked(touching(x = 1.5f)),
                    "y" to Checked(touching(y = Float.NaN), touching(y = -1.5f)),
                ),
            LiveGesture::class.java to
                mapOf(
                    "pointerId" to Needless("any id the platform gives"),
                    "hitXDp" to Checked(touching(LiveGesture(1L, Float.NaN, 0f))),
                    "hitYDp" to Checked(touching(LiveGesture(1L, 0f, Float.POSITIVE_INFINITY))),
                ),
            GestureState.Released::class.java to
                mapOf("laneX" to Checked(released(laneX = Lane.Held(Float.NaN))), "laneY" to Checked(released(laneY = Lane.Held(1.5f)))),
            Lane.Held::class.java to mapOf("value" to Checked(released(laneX = Lane.Held(-1.5f)))),
            Lane.Gliding::class.java to
                mapOf(
                    "value" to Checked(released(laneX = gliding(value = Float.NaN, from = 1f))),
                    "from" to Checked(released(laneY = gliding(value = 0.5f, from = Float.NaN))),
                    "durationMs" to Needless("a Glide's time, which its type limits"),
                    "startNs" to Needless("GestureMath.glide takes any time"),
                ),
            EngineBank.Playing::class.java to
                mapOf("definition" to Checked(valid.withBank(BankState.Ready(activeBank, request), engineBank = playing(otherBank)))),
            BankState.Loading::class.java to bankFields("bankId", BankState.Loading(otherBank, request)),
            BankState.Loaded::class.java to
                bankFields(
                    "bank",
                    BankState.Loaded(
                        object : BankPayload {
                            override val definition = BankDefinition(otherBank, emptyList())
                        },
                        request,
                    ),
                ),
            BankState.Ready::class.java to bankFields("bankId", BankState.Ready(otherBank, request)),
            BankState.Failed::class.java to bankFields("bankId", BankState.Failed(otherBank, BankFailure.entries.first(), request)),
        )

    /** Types that other tests hold valid, with all they hold: the catalogue (StoreTests) and what the manifest's reader builds. */
    private val heldElsewhere: Set<Class<*>> = setOf(ParameterRow::class.java, BankDefinition::class.java)

    private fun bankFields(name: String, bank: BankState): Map<String, Held> =
        mapOf(
            name to Checked(valid.withBank(bank, engineBank = playing(otherBank))),
            "request" to Needless("a count; reduce compares it only"),
        )

    // Every value of a switch or an enum is valid. State's own fields need a line even so.
    private fun needsNoLine(field: Field): Boolean = field.type == Boolean::class.javaPrimitiveType || field.type.isEnum

    private fun fieldsOf(type: Class<*>): List<Field> =
        type.declaredFields.filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }

    private fun isOurs(type: Class<*>): Boolean = type.name.startsWith("com.pdcraft.zenezing.") && !type.isEnum

    /** This app's types a [State] can hold, found through its fields, their type arguments and the cases of sealed types. */
    private fun typesInState(): Set<Class<*>> {
        val found = LinkedHashSet<Class<*>>()
        val open = ArrayDeque<Type>(listOf(State::class.java))
        while (open.isNotEmpty()) {
            when (val type = open.removeFirst()) {
                is ParameterizedType -> open.addAll(type.actualTypeArguments)
                is WildcardType -> open.addAll(type.upperBounds)
                is Class<*> ->
                    if (isOurs(type) && found.add(type) && type !in heldElsewhere) {
                        open.addAll(type.permittedSubclasses.orEmpty())
                        open.addAll(fieldsOf(type).map { it.genericType })
                    }
            }
        }
        return found
    }

    @Test
    fun EveryField_SaysWhatKeepsItValid() {
        val withFields = typesInState().filterTo(HashSet()) { !fieldsOf(it).all(::needsNoLine) }
        assertEquals(nested.keys + heldElsewhere + State::class.java, withFields, "types in the state")
        assertEquals(state.keys, fieldsOf(State::class.java).map { it.name }.toSet(), "fields of State")
        for ((type, held) in nested) {
            assertEquals(held.keys, fieldsOf(type).filterNot(::needsNoLine).map { it.name }.toSet(), "fields of ${type.simpleName}")
        }
    }

    @Test
    fun EveryInvalidValue_IsReportedOrRefused() {
        assertEquals(emptyList(), stateProblems(valid))
        for ((type, fields) in nested + (State::class.java to state)) {
            for ((name, held) in fields) {
                val field = "${type.simpleName}.$name"
                when (held) {
                    is Checked ->
                        for (broken in held.broken) {
                            assertEquals(1, stateProblems(broken).size, "$field: ${stateProblems(broken)}")
                            // The same with the valid state it was made from: the changed slice is seen.
                            assertEquals(stateProblems(broken), stateProblems(broken, before = valid), field)
                        }
                    is ByType -> assertFailsWith<IllegalArgumentException>(field) { held.build() }
                    is Needless -> assertTrue(held.why.isNotBlank(), field)
                }
            }
        }
    }

    @Test
    fun WithTheStateBefore_OnlyChangedSlicesAreChecked() {
        val broken = base("delay.mix", Float.NaN)
        assertEquals(emptyList(), stateProblems(broken.withLayers(listOf(Layer.Settings)), before = broken))
        assertEquals(1, stateProblems(broken.with(base = broken.copyBase()), before = broken).size)
    }
}
