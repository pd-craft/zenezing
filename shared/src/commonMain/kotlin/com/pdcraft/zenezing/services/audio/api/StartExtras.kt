package com.pdcraft.zenezing.services.audio.api

import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.festive.PadShapeMode
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.wire.WireKeyed

/** The start extras in force: parsed once by the engine holder in debug and measure builds; release runs [RELEASE]. */
data class StartExtras(
    val subBlockFrames: Int,
    val bufferBursts: Int,
    val trace: Boolean,
    val effectTest: EffectTest,
    val effectsBypassed: Boolean,
    /** Oboe's CPU performance hint on the stream, on by default (the engine's io/oboe/audio_output.cpp says what it does). */
    val performanceHint: Boolean,
    /** The audio thread leaves cpu0 where enough equal cores remain, on by default (the rule: engine/io/audio_cores.h). */
    val avoidCpu0: Boolean,
    /** The pad layout set at start (a phone setting, so it stays); Absent keeps the saved one. Takes pass it, as they tap its pads. */
    val padLayout: StartExtra<PadLayoutMode> = StartExtra.Absent,
    /**
     * The festive pad shape set at start (a phone setting, so it stays); Absent keeps the saved one. Takes pass it per mode. Not in
     * [describe]: with it the longest text passes the engine's extras capacity (StartExtrasTests); a take's own record names it.
     */
    val padShape: StartExtra<PadShapeMode> = StartExtra.Absent,
    /** The animation rate set at start (a phone setting, so it stays); Absent keeps the saved one. Takes pass it; not in [describe]. */
    val animationRate: StartExtra<AnimationRate> = StartExtra.Absent,
    /** The festive sparkles switch set at start (a phone setting, so it stays); Absent keeps the saved one. Not in [describe]. */
    val sparkles: StartExtra<Boolean> = StartExtra.Absent,
    /** The slide effect set at start (a phone setting, so it stays); Absent keeps the saved one. Not in [describe]. */
    val slideEffect: StartExtra<SlideEffect> = StartExtra.Absent,
) {
    /** `key=value;…` under the extras' own keys: the stream log line and the trace's set-up record show it. */
    fun describe(): String {
        val padLayoutKey =
            when (val layout = padLayout) {
                StartExtra.Absent -> KEPT
                is StartExtra.Given -> layout.value.wireKey
            }
        return "$KEY_SUB_BLOCK=$subBlockFrames;$KEY_BURSTS=$bufferBursts;$KEY_TRACE=${flag(trace)};" +
            "$KEY_EFFECT_TEST=${effectTest.key};$KEY_BYPASS=${flag(effectsBypassed)};$KEY_PERFORMANCE_HINT=${flag(performanceHint)};" +
            "$KEY_AVOID_CPU0=${flag(avoidCpu0)};$KEY_PAD_LAYOUT=$padLayoutKey"
    }

    companion object {
        // Extra names, as `adb shell am start` passes them (--ei subBlock 96, --ei bursts 4, --ez trace false, --es effectTest Reverb,
        // --ez bypass true, --es perfHint on, --es avoidCpu0 off, --es padLayout wicki_full, --es padShape pop,
        // --ei animHz 90, --es sparkles off, --es slideEffect magic_trail).
        const val KEY_SUB_BLOCK = "subBlock"
        const val KEY_BURSTS = "bursts"
        const val KEY_TRACE = "trace"
        const val KEY_EFFECT_TEST = "effectTest"
        const val KEY_BYPASS = "bypass"
        const val KEY_PERFORMANCE_HINT = "perfHint"
        const val KEY_AVOID_CPU0 = "avoidCpu0"
        const val KEY_PAD_LAYOUT = "padLayout"
        const val KEY_PAD_SHAPE = "padShape"
        const val KEY_ANIMATION_HZ = "animHz"
        const val KEY_SPARKLES = "sparkles"
        const val KEY_SLIDE_EFFECT = "slideEffect"

        /**
         * The take state: a state file (`StateFileCodec`) as standard base64 (--es state <base64>). Not parsed here, never in
         * [describe] or sent to the engine: the engine holder reads and imports it. String-bound: the take tools pass it.
         */
        const val KEY_STATE = "state"

        /** [describe]'s pad layout when no extra set one. */
        const val KEPT = "kept"

        // Values of the performance-hint and avoid-cpu0 extras: a text, so a mistyped value is refused rather than read as off.
        const val PERFORMANCE_HINT_ON = "on"
        const val PERFORMANCE_HINT_OFF = "off"

        /** Sub-block sizes in frames, the default first; 128 is also the engine's longest (engine/core/engine.h kMaxSubBlockFrames). */
        val SUB_BLOCK_CHOICES = listOf(128, 96)

        /** Output buffer in bursts, the default first; the app never grows it. */
        val BURST_CHOICES = listOf(2, 4)

        /** Debug and measure builds: the trace is on unless an extra turns it off. */
        val DIAGNOSTICS =
            StartExtras(
                subBlockFrames = SUB_BLOCK_CHOICES[0],
                bufferBursts = BURST_CHOICES[0],
                trace = true,
                effectTest = EffectTest.Off,
                effectsBypassed = false,
                // Pixel 7, measure build, every effect on (2026-12-12): render 1.00 -> 0.56 ms per 2 ms callback, xruns 3 -> 0.
                performanceHint = true,
                avoidCpu0 = true,
            )

        /** Release: no extras are read and no trace is written. */
        val RELEASE = DIAGNOSTICS.copy(trace = false)

        /**
         * The raw extras (Absent = not given) over [DIAGNOSTICS]; a value outside its choices keeps the default and names its key in
         * [StartExtrasParse.rejectedKeys].
         */
        @Suppress("LongParameterList") // Public named-argument factory matching Android intent extras.
        fun parse(
            subBlockFrames: StartExtra<Int>,
            bufferBursts: StartExtra<Int>,
            trace: StartExtra<Boolean>,
            effectTest: StartExtra<String>,
            effectsBypassed: StartExtra<Boolean>,
            performanceHint: StartExtra<String>,
            avoidCpu0: StartExtra<String> = StartExtra.Absent,
            padLayout: StartExtra<String> = StartExtra.Absent,
            padShape: StartExtra<String> = StartExtra.Absent,
            animationHz: StartExtra<Int> = StartExtra.Absent,
            sparkles: StartExtra<String> = StartExtra.Absent,
            slideEffect: StartExtra<String> = StartExtra.Absent,
            // Flag keys present with another extra type: their value is Absent, the default stays and the key is named like
            // a refused value.
            wrongTypeKeys: List<String> = emptyList(),
        ): StartExtrasParse {
            val rejected = ArrayList<String>(wrongTypeKeys)
            val reject: (String) -> Unit = { rejected.add(it) }
            val defaults = DIAGNOSTICS
            val extras =
                StartExtras(
                    subBlockFrames = parseIntChoice(KEY_SUB_BLOCK, subBlockFrames, SUB_BLOCK_CHOICES, reject),
                    bufferBursts = parseIntChoice(KEY_BURSTS, bufferBursts, BURST_CHOICES, reject),
                    trace = trace.orDefault(defaults.trace),
                    effectTest = parseEffectTest(effectTest, defaults.effectTest, reject),
                    effectsBypassed = effectsBypassed.orDefault(defaults.effectsBypassed),
                    performanceHint = parseOnOff(KEY_PERFORMANCE_HINT, performanceHint, reject).orDefault(defaults.performanceHint),
                    avoidCpu0 = parseOnOff(KEY_AVOID_CPU0, avoidCpu0, reject).orDefault(defaults.avoidCpu0),
                    padLayout = parseWireKey(KEY_PAD_LAYOUT, padLayout, PadLayoutMode.entries, reject),
                    padShape = parseWireKey(KEY_PAD_SHAPE, padShape, PadShapeMode.entries, reject),
                    animationRate = parseAnimationRate(animationHz, reject),
                    sparkles = parseOnOff(KEY_SPARKLES, sparkles, reject),
                    slideEffect = parseWireKey(KEY_SLIDE_EFFECT, slideEffect, SlideEffect.entries, reject),
                )
            return StartExtrasParse(extras, rejected)
        }

        private fun parseIntChoice(key: String, value: StartExtra<Int>, choices: List<Int>, reject: (String) -> Unit): Int =
            when (value) {
                StartExtra.Absent -> choices[0]
                is StartExtra.Given -> if (value.value in choices) value.value else choices[0].also { reject(key) }
            }

        private fun parseEffectTest(effectTest: StartExtra<String>, default: EffectTest, reject: (String) -> Unit): EffectTest =
            when (effectTest) {
                StartExtra.Absent -> default
                is StartExtra.Given ->
                    when (val key = effectTest.value) {
                        EffectTest.Off.key -> EffectTest.Off
                        EffectTest.Every.key -> EffectTest.Every
                        else ->
                            Effect.entries.firstOrNull { it.name == key }?.let { EffectTest.Single(it) }
                                ?: default.also { reject(KEY_EFFECT_TEST) }
                    }
            }

        // The on / off texts (performance hint, avoid-cpu0, sparkles): another text is refused rather than read as off.
        private fun parseOnOff(key: String, value: StartExtra<String>, reject: (String) -> Unit): StartExtra<Boolean> =
            when (value) {
                StartExtra.Absent -> StartExtra.Absent
                is StartExtra.Given ->
                    when (value.value) {
                        PERFORMANCE_HINT_ON -> StartExtra.Given(true)
                        PERFORMANCE_HINT_OFF -> StartExtra.Given(false)
                        else -> StartExtra.Absent.also { reject(key) }
                    }
            }

        // A wire key (the entry's wireKey); an unknown one is refused rather than read as the default, so the saved setting stays.
        private fun <E : WireKeyed> parseWireKey(
            key: String,
            value: StartExtra<String>,
            entries: List<E>,
            reject: (String) -> Unit,
        ): StartExtra<E> =
            when (value) {
                StartExtra.Absent -> StartExtra.Absent
                is StartExtra.Given ->
                    entries.firstOrNull { it.wireKey == value.value }?.let { StartExtra.Given(it) }
                        ?: StartExtra.Absent.also { reject(key) }
            }

        // A rate in Hz (AnimationRate.hz); one no step has is refused rather than read as the default.
        private fun parseAnimationRate(hz: StartExtra<Int>, reject: (String) -> Unit): StartExtra<AnimationRate> =
            when (hz) {
                StartExtra.Absent -> StartExtra.Absent
                is StartExtra.Given ->
                    AnimationRate.entries.firstOrNull { it.hz == hz.value }?.let { StartExtra.Given(it) }
                        ?: StartExtra.Absent.also { reject(KEY_ANIMATION_HZ) }
            }

        private fun flag(on: Boolean): String = if (on) "1" else "0"
    }
}

/** What [StartExtras.parse] found: the extras in force and the keys whose value was refused. */
class StartExtrasParse(val extras: StartExtras, val rejectedKeys: List<String>)

/** A start extra as the intent holds it, or a setting it gives: [Absent] when none is given, else [Given] with its value. */
sealed interface StartExtra<out T> {
    data object Absent : StartExtra<Nothing>

    data class Given<out T>(val value: T) : StartExtra<T>
}

/** Runs [use] with the value when one is given. */
fun <T> StartExtra<T>.ifGiven(use: (T) -> Unit) {
    if (this is StartExtra.Given) use(value)
}

/** The value when one is given, else [default]. */
private fun <T> StartExtra<T>.orDefault(default: T): T =
    when (this) {
        StartExtra.Absent -> default
        is StartExtra.Given -> value
    }

/** The effect-test extra: which effects' rows start at their test value (catalogue EffectTestRows). */
sealed interface EffectTest {
    val key: String

    data object Off : EffectTest {
        override val key = "off"
    }

    data object Every : EffectTest {
        override val key = "all"
    }

    data class Single(val effect: Effect) : EffectTest {
        override val key: String get() = effect.name
    }
}
