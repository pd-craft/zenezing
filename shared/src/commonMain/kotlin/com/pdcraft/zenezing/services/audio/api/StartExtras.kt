package com.pdcraft.zenezing.services.audio.api

import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.festive.PadShapeMode
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.wire.byWireKey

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
    /** The pad layout set at start (a phone setting, so it stays); null keeps the saved one. Takes pass it, as they tap its pads. */
    val padLayout: PadLayoutMode? = null,
    /**
     * The festive pad shape set at start (a phone setting, so it stays); null keeps the saved one. Takes pass it per mode. Not in
     * [describe]: with it the longest text passes the engine's extras capacity (StartExtrasTests); a take's own record names it.
     */
    val padShape: PadShapeMode? = null,
    /** The animation rate set at start (a phone setting, so it stays); null keeps the saved one. Takes pass it; not in [describe]. */
    val animationRate: AnimationRate? = null,
    /** The festive sparkles switch set at start (a phone setting, so it stays); null keeps the saved one. Not in [describe]. */
    val sparkles: Boolean? = null,
    /** The slide effect set at start (a phone setting, so it stays); null keeps the saved one. Not in [describe]. */
    val slideEffect: SlideEffect? = null,
) {
    /** `key=value;…` under the extras' own keys: the stream log line and the trace's set-up record show it. */
    fun describe(): String =
        "$KEY_SUB_BLOCK=$subBlockFrames;$KEY_BURSTS=$bufferBursts;$KEY_TRACE=${flag(trace)};" +
            "$KEY_EFFECT_TEST=${effectTest.key};$KEY_BYPASS=${flag(effectsBypassed)};$KEY_PERFORMANCE_HINT=${flag(performanceHint)};" +
            "$KEY_AVOID_CPU0=${flag(avoidCpu0)};$KEY_PAD_LAYOUT=${padLayout?.wireKey ?: KEPT}"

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
         * The raw extras (null = absent) over [DIAGNOSTICS]; a value outside its choices keeps the default and names its key in
         * [StartExtrasParse.rejectedKeys].
         */
        @Suppress("LongParameterList") // Public named-argument factory matching Android intent extras.
        fun parse(
            subBlockFrames: Int?,
            bufferBursts: Int?,
            trace: Boolean?,
            effectTest: String?,
            effectsBypassed: Boolean?,
            performanceHint: String?,
            avoidCpu0: String? = null,
            padLayout: String? = null,
            padShape: String? = null,
            animationHz: Int? = null,
            sparkles: String? = null,
            slideEffect: String? = null,
            // Flag keys present with another extra type: their value is null, the default stays and the key is named like a refused value.
            wrongTypeKeys: List<String> = emptyList(),
        ): StartExtrasParse {
            val rejected = ArrayList<String>(wrongTypeKeys)
            val defaults = DIAGNOSTICS
            val extras =
                StartExtras(
                    subBlockFrames = parseIntChoice(KEY_SUB_BLOCK, subBlockFrames, SUB_BLOCK_CHOICES, rejected),
                    bufferBursts = parseIntChoice(KEY_BURSTS, bufferBursts, BURST_CHOICES, rejected),
                    trace = trace ?: defaults.trace,
                    effectTest = parseEffectTest(effectTest, defaults.effectTest, rejected),
                    effectsBypassed = effectsBypassed ?: defaults.effectsBypassed,
                    performanceHint = parseOnOff(KEY_PERFORMANCE_HINT, performanceHint, defaults.performanceHint, rejected),
                    avoidCpu0 = parseOnOff(KEY_AVOID_CPU0, avoidCpu0, defaults.avoidCpu0, rejected),
                    padLayout = parsePadLayout(padLayout, rejected),
                    padShape = parsePadShape(padShape, rejected),
                    animationRate = parseAnimationRate(animationHz, rejected),
                    sparkles = parseSparkles(sparkles, rejected),
                    slideEffect = parseSlideEffect(slideEffect, rejected),
                )
            return StartExtrasParse(extras, rejected)
        }

        private fun parseIntChoice(key: String, value: Int?, choices: List<Int>, rejected: MutableList<String>): Int =
            when {
                value == null -> choices[0]
                value in choices -> value
                else -> choices[0].also { rejected.add(key) }
            }

        private fun parseEffectTest(effectTest: String?, default: EffectTest, rejected: MutableList<String>): EffectTest =
            if (effectTest == null) {
                default
            } else {
                EffectTest.fromKey(effectTest) ?: default.also { rejected.add(KEY_EFFECT_TEST) }
            }

        private fun parseOnOff(key: String, value: String?, default: Boolean, rejected: MutableList<String>): Boolean =
            when (value) {
                null -> default
                PERFORMANCE_HINT_ON -> true
                PERFORMANCE_HINT_OFF -> false
                else -> default.also { rejected.add(key) }
            }

        // A wire key (PadLayoutMode.wireKey); an unknown one is refused rather than read as the 3 x 3 default.
        private fun parsePadLayout(padLayout: String?, rejected: MutableList<String>): PadLayoutMode? =
            padLayout?.let { key -> PadLayoutMode.entries.byWireKey(key) ?: null.also { rejected.add(KEY_PAD_LAYOUT) } }

        // A wire key (PadShapeMode.wireKey); an unknown one is refused rather than read as the default.
        private fun parsePadShape(padShape: String?, rejected: MutableList<String>): PadShapeMode? =
            padShape?.let { key -> PadShapeMode.entries.byWireKey(key) ?: null.also { rejected.add(KEY_PAD_SHAPE) } }

        // A rate in Hz (AnimationRate.hz); one no step has is refused rather than read as the default.
        private fun parseAnimationRate(hz: Int?, rejected: MutableList<String>): AnimationRate? =
            hz?.let { AnimationRate.ofHz(it) ?: null.also { rejected.add(KEY_ANIMATION_HZ) } }

        // A wire key (SlideEffect.wireKey); an unknown one is refused rather than read as the default.
        private fun parseSlideEffect(slideEffect: String?, rejected: MutableList<String>): SlideEffect? =
            slideEffect?.let { key ->
                SlideEffect.entries.byWireKey(key) ?: null.also { rejected.add(KEY_SLIDE_EFFECT) }
            }

        // The performance hint's texts, on or off; another text is refused rather than read as off.
        private fun parseSparkles(sparkles: String?, rejected: MutableList<String>): Boolean? =
            when (sparkles) {
                null -> null
                PERFORMANCE_HINT_ON -> true
                PERFORMANCE_HINT_OFF -> false
                else -> null.also { rejected.add(KEY_SPARKLES) }
            }

        private fun flag(on: Boolean): String = if (on) "1" else "0"
    }
}

/** What [StartExtras.parse] found: the extras in force and the keys whose value was refused. */
class StartExtrasParse(val extras: StartExtras, val rejectedKeys: List<String>)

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

    companion object {
        /** null for an unknown key. */
        fun fromKey(key: String): EffectTest? =
            when (key) {
                Off.key -> Off
                Every.key -> Every
                else -> Effect.entries.firstOrNull { it.name == key }?.let { Single(it) }
            }
    }
}
