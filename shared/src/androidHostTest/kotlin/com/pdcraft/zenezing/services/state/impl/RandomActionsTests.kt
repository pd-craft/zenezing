package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.bank.BANK_CELLO
import com.pdcraft.zenezing.domain.bank.BankDefinition
import com.pdcraft.zenezing.domain.bank.BankFailure
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.MacroStrengths
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.gesture.GestureDirection
import com.pdcraft.zenezing.domain.gesture.GestureRelease
import com.pdcraft.zenezing.domain.gesture.GestureSlot
import com.pdcraft.zenezing.domain.gesture.GestureSlots
import com.pdcraft.zenezing.domain.gesture.GestureTarget
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.domain.gesture.MacroPositions
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetDocument
import com.pdcraft.zenezing.domain.presets.PresetId
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.presets.PresetName
import com.pdcraft.zenezing.domain.presets.withinPinLimit
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.touch.PadConfig
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.Back
import com.pdcraft.zenezing.services.state.api.BankApplied
import com.pdcraft.zenezing.services.state.api.BankLoadFailed
import com.pdcraft.zenezing.services.state.api.BankLoaded
import com.pdcraft.zenezing.services.state.api.BankPayload
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.Celebrate
import com.pdcraft.zenezing.services.state.api.DeletePreset
import com.pdcraft.zenezing.services.state.api.DemoCause
import com.pdcraft.zenezing.services.state.api.DuplicatePreset
import com.pdcraft.zenezing.services.state.api.GestureEnded
import com.pdcraft.zenezing.services.state.api.GestureMoved
import com.pdcraft.zenezing.services.state.api.GestureStarted
import com.pdcraft.zenezing.services.state.api.GestureStopped
import com.pdcraft.zenezing.services.state.api.GestureTick
import com.pdcraft.zenezing.services.state.api.OpenLayer
import com.pdcraft.zenezing.services.state.api.PadHit
import com.pdcraft.zenezing.services.state.api.PresetsLoaded
import com.pdcraft.zenezing.services.state.api.RenamePreset
import com.pdcraft.zenezing.services.state.api.RequestId
import com.pdcraft.zenezing.services.state.api.ResetAllPresets
import com.pdcraft.zenezing.services.state.api.ResetPreset
import com.pdcraft.zenezing.services.state.api.ResetToFactory
import com.pdcraft.zenezing.services.state.api.SelectBank
import com.pdcraft.zenezing.services.state.api.SelectPreset
import com.pdcraft.zenezing.services.state.api.SetAnimationRate
import com.pdcraft.zenezing.services.state.api.SetCpuReadout
import com.pdcraft.zenezing.services.state.api.SetDemoPlaying
import com.pdcraft.zenezing.services.state.api.SetEffect
import com.pdcraft.zenezing.services.state.api.SetFineTuneCents
import com.pdcraft.zenezing.services.state.api.SetFormHits
import com.pdcraft.zenezing.services.state.api.SetFormInMs
import com.pdcraft.zenezing.services.state.api.SetFormOutMs
import com.pdcraft.zenezing.services.state.api.SetFullScreenSnow
import com.pdcraft.zenezing.services.state.api.SetFxTabVisible
import com.pdcraft.zenezing.services.state.api.SetGestureSlot
import com.pdcraft.zenezing.services.state.api.SetGestureSpan
import com.pdcraft.zenezing.services.state.api.SetLanguage
import com.pdcraft.zenezing.services.state.api.SetLayerStarts
import com.pdcraft.zenezing.services.state.api.SetMacro
import com.pdcraft.zenezing.services.state.api.SetMacroStrength
import com.pdcraft.zenezing.services.state.api.SetOctave
import com.pdcraft.zenezing.services.state.api.SetPadLayout
import com.pdcraft.zenezing.services.state.api.SetPadShape
import com.pdcraft.zenezing.services.state.api.SetParameter
import com.pdcraft.zenezing.services.state.api.SetPianoView
import com.pdcraft.zenezing.services.state.api.SetShowFxTabs
import com.pdcraft.zenezing.services.state.api.SetShowNoteLabels
import com.pdcraft.zenezing.services.state.api.SetShowPro
import com.pdcraft.zenezing.services.state.api.SetSlideEffect
import com.pdcraft.zenezing.services.state.api.SetSnowMode
import com.pdcraft.zenezing.services.state.api.SetSparkles
import com.pdcraft.zenezing.services.state.api.SetStageBackground
import com.pdcraft.zenezing.services.state.api.SetTheme
import com.pdcraft.zenezing.services.state.api.SetTranspose
import com.pdcraft.zenezing.services.state.api.SetVelocityRange
import com.pdcraft.zenezing.services.state.api.SettingsLoaded
import com.pdcraft.zenezing.services.state.api.ShowView
import com.pdcraft.zenezing.services.state.api.Sounds
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.StateImported
import kotlin.enums.enumEntries
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/** No sequence of actions, whatever they carry, puts an invalid value into the store or makes it throw as a release build runs it. */
@Suppress("FunctionName")
class RandomActionsTests {
    private val rows = ParameterCatalogue.rows

    @Test
    fun AnyActionSequence_LeavesAValidState() {
        val seen = HashSet<Class<*>>()
        val applied = HashSet<Class<*>>()
        for (seed in 0 until SEEDS) {
            val actions = HostileActions(Random(seed))
            val store = testStore(rows, checksState = false, failures = {})
            repeat(ACTIONS_PER_SEED) { step ->
                val before = store.state.value
                val action = actions.next(before)
                try {
                    // Pure, so it can run beside the store's own: a throw here is a limit a reducer forgot to clamp to.
                    val result = reduce(before, action)
                    store.dispatch(action)
                    val after = store.state.value
                    assertEquals(emptyList(), stateProblems(after))
                    // A hit may dispatch a celebration.
                    if (result !is Result.Applied && action !is PadHit) assertSame(before, after)
                    seen.add(action.javaClass)
                    if (result is Result.Applied) applied.add(action.javaClass)
                } catch (@Suppress("TooGenericExceptionCaught") e: Throwable) {
                    throw AssertionError("seed $seed, step $step, $action: $e", e)
                }
            }
        }
        val types = Action::class.java.permittedSubclasses!!.toSet<Class<*>>()
        assertEquals(emptySet(), types - seen, "action types without a generator in HostileActions")
        // Else the run proves nothing about them.
        assertEquals(setOf<Class<*>>(PadHit::class.java), types - applied, "action types that never changed the state")
    }

    private companion object {
        const val SEEDS = 20
        const val ACTIONS_PER_SEED = 1500
    }
}

/** Every action type in turn of [random], with payloads no caller should send; only what a type refuses to hold is left out. */
private class HostileActions(private val random: Random) {
    private val factoryIds = FactoryPresets.defaultLibrary().presets.map { it.id }
    private val soundIds = factoryIds + listOf("own-1", "own-2", "own-3", "\u0000", "x".repeat(LONG_TEXT)).map(::PresetId)
    private val bankIds = listOf(FIRST_BANK, BANK_CELLO, BankId("piano"), BankId("gone"), BankId("\uD800"))

    // The state's own values too, so results and pointers match often enough to change something.
    private val generators: List<(State) -> Action> =
        listOf(
            { SetParameter(ParameterId(index(ParameterCatalogue.rows.size)), float(), source()) },
            { SetEffect(entry(), on = random.nextBoolean(), source = source()) },
            { OpenLayer(entry(), source()) },
            { Back(source()) },
            { SelectBank(bankIds.random(random), source()) },
            { state -> BankLoaded(Payload(bankOf(state)), request(state)) },
            { state -> BankLoadFailed(bankOf(state), entry<BankFailure>(), request(state), source()) },
            { state -> BankApplied(request(state), source()) },
            { PadHit(PadIndex(index(PadConfig.MAX_PAD_COUNT)), source()) },
            { Celebrate(int(), source()) },
            { SetTheme(entry(), source()) },
            { SetLanguage(entry(), source()) },
            { SetVelocityRange(int(), int(), source()) },
            { SetLayerStarts(int(), int(), source()) },
            { SettingsLoaded(settings(), values()) },
            { SetFxTabVisible(entry(), visible = random.nextBoolean(), source = source()) },
            { SetShowFxTabs(random.nextBoolean(), source()) },
            { ShowView(entry(), source()) },
            { SetShowPro(random.nextBoolean(), source()) },
            { SetPadLayout(layout(), source()) },
            { SetPianoView(entry(), source()) },
            { SetShowNoteLabels(random.nextBoolean(), source()) },
            { SetGestureSpan(entry(), source()) },
            { SetPadShape(entry(), source()) },
            { SetFormInMs(int(), source()) },
            { SetFormOutMs(int(), source()) },
            { SetFormHits(int(), source()) },
            { SetSparkles(random.nextBoolean(), source()) },
            { SetSlideEffect(entry(), source()) },
            { SetAnimationRate(entry(), source()) },
            { SetCpuReadout(random.nextBoolean(), source()) },
            { SetFullScreenSnow(random.nextBoolean(), source()) },
            { SetSnowMode(entry(), source()) },
            { SetStageBackground(entry(), source()) },
            { SetTranspose(int(), source()) },
            { SetOctave(int(), source()) },
            { SetFineTuneCents(int(), source()) },
            { PresetsLoaded(library(), library()) },
            { StateImported(settings(), values(), library()) },
            { SelectPreset(soundIds.random(random), source()) },
            { state -> ResetPreset(soundOf(state), source()) },
            { ResetAllPresets(source()) },
            { ResetToFactory(source()) },
            { RenamePreset(soundIds.random(random), text(), source()) },
            { DuplicatePreset(soundIds.random(random), soundIds.random(random), source()) },
            { DeletePreset(soundIds.random(random), source()) },
            { SetGestureSlot(entry(), slot(), source()) },
            { SetMacro(entry(), float(), source()) },
            { SetMacroStrength(entry(), float(), source()) },
        )

    // Picked more often: a glide needs a start, a move, a lift and a tick with little between them; a demo starts only in the few steps
    // while a bank plays on the grid.
    private val frequent: List<(State) -> Action> =
        listOf(
            { point().let { (x, y) -> GestureStarted(pointer(), x, y, source()) } },
            { point().let { (x, y) -> GestureMoved(pointer(), x, y, source()) } },
            { if (random.nextBoolean()) GestureEnded(pointer(), source()) else GestureStopped(source()) },
            { GestureTick(long(), source()) },
            { SetDemoPlaying(on = random.nextBoolean(), cause = entry<DemoCause>()) },
        )

    fun next(state: State): Action = (if (random.nextInt(FREQUENT_SHARE) == 0) frequent else generators).random(random)(state)

    private fun float(): Float =
        when (random.nextInt(FLOAT_KINDS)) {
            0 -> FLOATS.random(random)
            1 -> random.nextFloat()
            else -> (random.nextFloat() - HALF) * SPREAD
        }

    // Both far out together often enough that a move from one such point to another overflows on both axes.
    private fun point(): Pair<Float, Float> =
        if (random.nextInt(FLOAT_KINDS) == 0) FAR.random(random) to FAR.random(random) else float() to float()

    private fun int(): Int = if (random.nextInt(FLOAT_KINDS) == 0) INTS.random(random) else random.nextInt(-SMALL, SMALL)

    private fun long(): Long = if (random.nextInt(FLOAT_KINDS) == 0) LONGS.random(random) else random.nextLong(SECOND_NS)

    private fun index(size: Int): Int = if (random.nextInt(FLOAT_KINDS) == 0) (INTS + size).random(random) else random.nextInt(size)

    private fun pointer(): Long = random.nextLong(2)

    private fun text(): String = TEXTS.random(random)

    private fun source(): ActionSource = entry()

    private inline fun <reified T : Enum<T>> entry(): T = enumEntries<T>().random(random)

    // The grid half of the time: a demo starts on no other layout.
    private fun layout(): PadLayoutMode = if (random.nextBoolean()) PadLayoutMode.Grid3x3 else entry()

    private fun request(state: State): RequestId = if (random.nextBoolean()) state.bank.request else RequestId(long())

    private fun soundOf(state: State): PresetId =
        (state.presets.sounds as? Sounds.Loaded)?.library?.activeId?.takeIf { random.nextBoolean() } ?: soundIds.random(random)

    private fun bankOf(state: State): BankId =
        (state.bank as? BankState.Requested)?.bankId?.takeIf { random.nextBoolean() } ?: bankIds.random(random)

    // Half of the maps all finite: one bad value refuses the whole load, a Sound or an action.
    private fun values(): Map<String, Float> {
        val any = ParameterCatalogue.rows.filter { random.nextBoolean() }.associate { it.key to float() } + ("gone.row" to float())
        return if (random.nextBoolean()) any else any.filterValues { it.isFinite() }
    }

    private fun slot(): GestureSlot {
        val target =
            when (random.nextInt(3)) {
                0 -> GestureTarget.Off
                1 -> GestureTarget.MacroTarget(entry())
                else -> GestureTarget.PitchBend(random.nextBoolean())
            }
        val release = listOf(GestureRelease.Off, GestureRelease.Hold, unlessRefused { GestureRelease.Glide(int()) }).random(random)
        return unlessRefused { GestureSlot(target, float(), release ?: GestureRelease.Glide(GLIDE_MS)) } ?: GestureSlot(target, 1f)
    }

    // Field by field, so one refused value does not take the others back to their defaults.
    private fun settings(): Settings {
        val start =
            Settings(
                theme = entry(),
                showFxTabs = random.nextBoolean(),
                showPro = random.nextBoolean(),
                padLayout = layout(),
                pianoView = entry(),
                demoPlayed = random.nextBoolean(),
            )
        return start
            .orIf { it.copy(maxVelocity = int()) }
            .orIf { it.copy(minVelocity = int()) }
            .orIf { it.copy(loudFrom = int()) }
            .orIf { it.copy(mediumFrom = int()) }
            .orIf { it.copy(formInMs = int()) }
            .orIf { it.copy(formOutMs = int()) }
            .orIf { it.copy(formHits = int()) }
    }

    private fun pitch(): PitchState =
        PitchState().orIf { it.copy(transpose = int()) }.orIf { it.copy(octave = int()) }.orIf { it.copy(fineTuneCents = int()) }

    // Many Sounds and pins, so a library is often at the pin limit.
    private fun library(): PresetLibrary {
        val ids = List(1 + random.nextInt(2 * soundIds.size)) { soundIds.random(random) }
        return unlessRefused { PresetLibrary(soundIds.random(random), ids.map(::sound)) }
            ?: PresetLibrary(ids.random(random), withinPinLimit(ids.distinct().map(::sound)))
    }

    private fun sound(id: PresetId): PresetDocument {
        val plain =
            PresetDocument(
                id = id,
                name = unlessRefused { PresetName.Typed(text()) } ?: unlessRefused { PresetName.Default(int()) } ?: PresetName.Factory,
                pinned = random.nextInt(PINNED_SHARE) != 0,
                bank = bankIds.random(random),
                visibleFxTabs = FxCardId.entries.filterTo(HashSet()) { random.nextBoolean() },
                pitch = pitch(),
                gestures = GestureDirection.entries.fold(GestureSlots.OFF) { slots, direction -> slots.with(direction, slot()) },
                macros = unlessRefused { MacroPositions().with(entry<Macro>(), float()) } ?: MacroPositions(),
                macroStrengths = unlessRefused { MacroStrengths.FULL.with(entry<Effect>(), float()) } ?: MacroStrengths.FULL,
            )
        return unlessRefused { plain.copy(rows = values()) } ?: plain.copy(rows = values().filterValues { it.isFinite() })
    }

    /** What [change] makes of this, or this when its type refuses that. */
    private fun <T> T.orIf(change: (T) -> T): T = unlessRefused { change(this) } ?: this

    private fun <T> unlessRefused(build: () -> T): T? =
        try {
            build()
        } catch (_: IllegalArgumentException) {
            null
        }

    private class Payload(id: BankId) : BankPayload {
        override val definition = BankDefinition(id, emptyList())
    }

    private companion object {
        const val FREQUENT_SHARE = 3
        const val FLOAT_KINDS = 4
        const val HALF = 0.5f
        const val SPREAD = 500f
        const val PINNED_SHARE = 4
        const val SMALL = 200
        const val SECOND_NS = 1_000_000_000L
        const val GLIDE_MS = 100
        const val LONG_TEXT = 1000
        val FAR = listOf(-Float.MAX_VALUE, Float.MAX_VALUE)
        val FLOATS =
            listOf(
                Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.MAX_VALUE, -Float.MAX_VALUE,
                Float.MIN_VALUE, -0f, 0f, 1f,
            )
        val INTS = listOf(Int.MIN_VALUE, -1, 0, 1, Int.MAX_VALUE)
        val LONGS = listOf(Long.MIN_VALUE, -1L, 0L, Long.MAX_VALUE)
        val TEXTS = listOf("", "   ", " Night ", "A\nB\"", "\uD83C\uDFB9".repeat(LONG_TEXT), "\uD800", "x".repeat(LONG_TEXT))
    }
}
