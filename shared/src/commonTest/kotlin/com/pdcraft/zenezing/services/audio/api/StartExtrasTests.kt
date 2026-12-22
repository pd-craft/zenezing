package com.pdcraft.zenezing.services.audio.api

import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.festive.PadShapeMode
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Suppress("FunctionName")
class StartExtrasTests {
    @Test
    fun StartExtras_NoneGivenKeepTheDiagnosticDefaults() {
        val parse = parseOnly()
        assertEquals(StartExtras.DIAGNOSTICS, parse.extras)
        assertEquals(emptyList(), parse.rejectedKeys)
        assertEquals(
            "subBlock=128;bursts=2;trace=1;effectTest=off;bypass=0;perfHint=1;avoidCpu0=1;padLayout=kept",
            parse.extras.describe(),
        )
    }

    @Test
    fun StartExtras_GivenValuesWin() {
        val parse =
            StartExtras.parse(
                subBlockFrames = 96,
                bufferBursts = 4,
                trace = false,
                effectTest = "Reverb",
                effectsBypassed = true,
                performanceHint = "on",
                avoidCpu0 = "off",
                padLayout = "harmonic_full",
            )
        val expected =
            StartExtras(
                subBlockFrames = 96,
                bufferBursts = 4,
                trace = false,
                effectTest = EffectTest.Single(Effect.Reverb),
                effectsBypassed = true,
                performanceHint = true,
                avoidCpu0 = false,
                padLayout = PadLayoutMode.HarmonicFull,
            )
        assertEquals(expected, parse.extras)
        assertEquals(
            "subBlock=96;bursts=4;trace=0;effectTest=Reverb;bypass=1;perfHint=1;avoidCpu0=0;padLayout=harmonic_full",
            parse.extras.describe(),
        )
        assertEquals(EffectTest.Every, parseOnly(effectTest = "all").extras.effectTest)
    }

    @Test
    fun StartExtras_AValueOutsideItsChoicesKeepsTheDefaultAndIsNamed() {
        val parse =
            StartExtras.parse(
                subBlockFrames = 64,
                bufferBursts = 3,
                trace = null,
                effectTest = "Flanger",
                effectsBypassed = null,
                performanceHint = null,
            )
        assertEquals(StartExtras.DIAGNOSTICS, parse.extras)
        assertEquals(setOf(StartExtras.KEY_SUB_BLOCK, StartExtras.KEY_BURSTS, StartExtras.KEY_EFFECT_TEST), parse.rejectedKeys.toSet())
    }

    @Test
    fun StartExtras_PerformanceHintIsOnOnlyForItsOnValue() {
        fun hint(value: String) = parseOnly(performanceHint = value)

        assertEquals(true, hint("on").extras.performanceHint)
        assertEquals(emptyList(), hint("on").rejectedKeys)
        assertEquals(false, hint("off").extras.performanceHint)
        assertEquals(emptyList(), hint("off").rejectedKeys)
        // `--ez perfHint true` reaches the parse as "" (the holder reads a non-text value so); "true" and "ON" are typos too.
        for (bad in listOf("true", "ON", "")) {
            assertEquals(StartExtras.DIAGNOSTICS, hint(bad).extras)
            assertEquals(listOf(StartExtras.KEY_PERFORMANCE_HINT), hint(bad).rejectedKeys)
        }
    }

    @Test
    fun StartExtras_AvoidCpu0IsOnUnlessItsOffValueIsGiven() {
        fun avoid(value: String?) = parseOnly(avoidCpu0 = value)

        assertEquals("avoidCpu0", StartExtras.KEY_AVOID_CPU0)
        assertEquals(true, StartExtras.DIAGNOSTICS.avoidCpu0)
        assertEquals(true, StartExtras.RELEASE.avoidCpu0)
        assertEquals(true, avoid("on").extras.avoidCpu0)
        assertEquals(false, avoid("off").extras.avoidCpu0)
        assertEquals(emptyList(), avoid("off").rejectedKeys)
        // The performance hint keeps its own value.
        assertEquals(true, avoid("off").extras.performanceHint)
        for (bad in listOf("false", "OFF", "")) {
            assertEquals(StartExtras.DIAGNOSTICS, avoid(bad).extras)
            assertEquals(listOf(StartExtras.KEY_AVOID_CPU0), avoid(bad).rejectedKeys)
        }
    }

    @Test
    fun StartExtras_ReleaseHasNoTrace() {
        assertEquals(false, StartExtras.RELEASE.trace)
    }

    @Test
    fun StartExtras_ThePerformanceHintIsOnByDefault() {
        assertEquals(true, StartExtras.DIAGNOSTICS.performanceHint)
        assertEquals(true, StartExtras.RELEASE.performanceHint)
    }

    @Test
    fun StartExtras_AFlagOfAnotherTypeKeepsTheDefaultAndIsNamed() {
        val parse =
            StartExtras.parse(
                subBlockFrames = null,
                bufferBursts = null,
                trace = null,
                effectTest = null,
                effectsBypassed = null,
                performanceHint = null,
                wrongTypeKeys = listOf(StartExtras.KEY_TRACE, StartExtras.KEY_BYPASS),
            )
        assertEquals(StartExtras.DIAGNOSTICS, parse.extras)
        assertEquals(setOf(StartExtras.KEY_TRACE, StartExtras.KEY_BYPASS), parse.rejectedKeys.toSet())
    }

    @Test
    fun PadLayout_AWireKeySetsIt_AnUnknownOneIsRefused_NoneKeepsTheSaved() {
        assertEquals(PadLayoutMode.WickiFull, parseOnly(padLayout = "wicki_full").extras.padLayout)
        val unknown = parseOnly(padLayout = "hex")
        assertEquals(null, unknown.extras.padLayout)
        assertEquals(listOf(StartExtras.KEY_PAD_LAYOUT), unknown.rejectedKeys)
        assertEquals(null, parseOnly().extras.padLayout)
        assertTrue(parseOnly(padLayout = "grid_3x3").extras.describe().endsWith(";padLayout=grid_3x3"))
        assertTrue(StartExtras.DIAGNOSTICS.describe().endsWith(";padLayout=kept"))
    }

    @Test
    fun PadShape_AWireKeySetsIt_AnUnknownOneIsRefused_NoneKeepsTheSaved() {
        assertEquals(PadShapeMode.Pop, parseOnly(padShape = "pop").extras.padShape)
        assertEquals(PadShapeMode.GlowByHits, parseOnly(padShape = "glow_by_hits").extras.padShape)
        val unknown = parseOnly(padShape = "wobble")
        assertEquals(null, unknown.extras.padShape)
        assertEquals(listOf(StartExtras.KEY_PAD_SHAPE), unknown.rejectedKeys)
        assertEquals(null, parseOnly().extras.padShape)
        assertEquals("padShape", StartExtras.KEY_PAD_SHAPE)
    }

    // P17 takes: the rate as Hz and the sparkles switch as on / off; a value outside them is refused and keeps the saved setting.
    @Test
    fun AnimationRate_AStepsHzSetsIt_AnyOtherIsRefused_NoneKeepsTheSaved() {
        assertEquals(AnimationRate.Hz90, parseTake(animationHz = 90).extras.animationRate)
        assertEquals(AnimationRate.Hz15, parseTake(animationHz = 15).extras.animationRate)
        val unknown = parseTake(animationHz = 120)
        assertEquals(null, unknown.extras.animationRate)
        assertEquals(listOf(StartExtras.KEY_ANIMATION_HZ), unknown.rejectedKeys)
        assertEquals(null, parseTake().extras.animationRate)
        assertEquals("animHz", StartExtras.KEY_ANIMATION_HZ)
    }

    @Test
    fun Sparkles_OnOrOffSetsIt_AnyOtherTextIsRefused_NoneKeepsTheSaved() {
        assertEquals(true, parseTake(sparkles = "on").extras.sparkles)
        assertEquals(false, parseTake(sparkles = "off").extras.sparkles)
        val unknown = parseTake(sparkles = "false")
        assertEquals(null, unknown.extras.sparkles)
        assertEquals(listOf(StartExtras.KEY_SPARKLES), unknown.rejectedKeys)
        assertEquals(null, parseTake().extras.sparkles)
        assertEquals("sparkles", StartExtras.KEY_SPARKLES)
    }

    // P21 takes: the slide effect by its wire key; an unknown one is refused and keeps the saved setting.
    @Test
    fun SlideEffect_AWireKeySetsIt_AnyOtherIsRefused_NoneKeepsTheSaved() {
        assertEquals(SlideEffect.MagicTrail, parseTake(slideEffect = "magic_trail").extras.slideEffect)
        assertEquals(SlideEffect.Off, parseTake(slideEffect = "off").extras.slideEffect)
        val unknown = parseTake(slideEffect = "MagicTrail")
        assertEquals(null, unknown.extras.slideEffect)
        assertEquals(listOf(StartExtras.KEY_SLIDE_EFFECT), unknown.rejectedKeys)
        assertEquals(null, parseTake().extras.slideEffect)
        assertEquals("slideEffect", StartExtras.KEY_SLIDE_EFFECT)
    }

    @Test
    fun Describe_TheLongestExtrasFitTheEngineOutputText() {
        val longest =
            StartExtras(
                subBlockFrames = StartExtras.SUB_BLOCK_CHOICES.max(),
                bufferBursts = StartExtras.BURST_CHOICES.max(),
                trace = true,
                effectTest = EffectTest.Single(Effect.entries.maxBy { it.name.length }),
                effectsBypassed = true,
                performanceHint = true,
                avoidCpu0 = true,
                padLayout = PadLayoutMode.entries.maxBy { it.wireKey.length },
                padShape = PadShapeMode.entries.maxBy { it.wireKey.length },
            )
        // engine/api/zenezing_engine.h ZENEZING_OUTPUT_EXTRAS_CAPACITY (with its terminating zero): a longer text makes the output
        // refuse to open.
        assertTrue(longest.describe().length < ENGINE_EXTRAS_CAPACITY, longest.describe())
    }

    /** [StartExtras.parse] with only the given text extras present. */
    private fun parseOnly(
        effectTest: String? = null,
        performanceHint: String? = null,
        avoidCpu0: String? = null,
        padLayout: String? = null,
        padShape: String? = null,
    ): StartExtrasParse =
        StartExtras.parse(
            subBlockFrames = null,
            bufferBursts = null,
            trace = null,
            effectTest = effectTest,
            effectsBypassed = null,
            performanceHint = performanceHint,
            avoidCpu0 = avoidCpu0,
            padLayout = padLayout,
            padShape = padShape,
        )

    /** [StartExtras.parse] with only the given take extras present. */
    private fun parseTake(animationHz: Int? = null, sparkles: String? = null, slideEffect: String? = null): StartExtrasParse =
        StartExtras.parse(
            subBlockFrames = null,
            bufferBursts = null,
            trace = null,
            effectTest = null,
            effectsBypassed = null,
            performanceHint = null,
            animationHz = animationHz,
            sparkles = sparkles,
            slideEffect = slideEffect,
        )

    private companion object {
        const val ENGINE_EXTRAS_CAPACITY = 128
    }
}
