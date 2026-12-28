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
                subBlockFrames = StartExtra.Given(96),
                bufferBursts = StartExtra.Given(4),
                trace = StartExtra.Given(false),
                effectTest = StartExtra.Given("Reverb"),
                effectsBypassed = StartExtra.Given(true),
                performanceHint = StartExtra.Given("on"),
                avoidCpu0 = StartExtra.Given("off"),
                padLayout = StartExtra.Given("harmonic_full"),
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
                padLayout = StartExtra.Given(PadLayoutMode.HarmonicFull),
            )
        assertEquals(expected, parse.extras)
        assertEquals(
            "subBlock=96;bursts=4;trace=0;effectTest=Reverb;bypass=1;perfHint=1;avoidCpu0=0;padLayout=harmonic_full",
            parse.extras.describe(),
        )
        assertEquals(EffectTest.Every, parseOnly(effectTest = StartExtra.Given("all")).extras.effectTest)
    }

    @Test
    fun StartExtras_AValueOutsideItsChoicesKeepsTheDefaultAndIsNamed() {
        val parse =
            StartExtras.parse(
                subBlockFrames = StartExtra.Given(64),
                bufferBursts = StartExtra.Given(3),
                trace = StartExtra.Absent,
                effectTest = StartExtra.Given("Flanger"),
                effectsBypassed = StartExtra.Absent,
                performanceHint = StartExtra.Absent,
            )
        assertEquals(StartExtras.DIAGNOSTICS, parse.extras)
        assertEquals(listOf(StartExtras.KEY_SUB_BLOCK, StartExtras.KEY_BURSTS, StartExtras.KEY_EFFECT_TEST), parse.rejectedKeys)
    }

    @Test
    fun StartExtras_PerformanceHintIsOnOnlyForItsOnValue() {
        fun hint(value: String) = parseOnly(performanceHint = StartExtra.Given(value))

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
        fun avoid(value: String) = parseOnly(avoidCpu0 = StartExtra.Given(value))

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
                subBlockFrames = StartExtra.Absent,
                bufferBursts = StartExtra.Absent,
                trace = StartExtra.Absent,
                effectTest = StartExtra.Absent,
                effectsBypassed = StartExtra.Absent,
                performanceHint = StartExtra.Absent,
                wrongTypeKeys = listOf(StartExtras.KEY_TRACE, StartExtras.KEY_BYPASS),
            )
        assertEquals(StartExtras.DIAGNOSTICS, parse.extras)
        assertEquals(setOf(StartExtras.KEY_TRACE, StartExtras.KEY_BYPASS), parse.rejectedKeys.toSet())
    }

    // The app logs the keys as they come: the flags of another type first, then the refused values, a key found both ways twice.
    @Test
    fun RejectedKeys_WrongTypesFirst_ThenEveryRefusedValueInParseOrder_DuplicatesKept() {
        val bad = StartExtra.Given("?")
        val parse =
            StartExtras.parse(
                subBlockFrames = StartExtra.Given(0),
                bufferBursts = StartExtra.Given(0),
                trace = StartExtra.Absent,
                effectTest = bad,
                effectsBypassed = StartExtra.Absent,
                performanceHint = bad,
                avoidCpu0 = bad,
                padLayout = bad,
                padShape = bad,
                animationHz = StartExtra.Given(0),
                sparkles = bad,
                slideEffect = bad,
                wrongTypeKeys = listOf("trace", "bursts"),
            )
        assertEquals(StartExtras.DIAGNOSTICS, parse.extras)
        assertEquals(
            listOf("trace", "bursts", "subBlock", "bursts", "effectTest", "perfHint", "avoidCpu0") +
                listOf("padLayout", "padShape", "animHz", "sparkles", "slideEffect"),
            parse.rejectedKeys,
        )
    }

    @Test
    fun PadLayout_AWireKeySetsIt_AnUnknownOneIsRefused_NoneKeepsTheSaved() {
        assertEquals(
            StartExtra.Given(PadLayoutMode.WickiFull),
            parseOnly(padLayout = StartExtra.Given("wicki_full")).extras.padLayout,
        )
        // A wire key in other letters is unknown too.
        for (key in listOf("hex", "Wicki_Full")) {
            val unknown = parseOnly(padLayout = StartExtra.Given(key))
            assertEquals(StartExtra.Absent, unknown.extras.padLayout)
            assertEquals(listOf(StartExtras.KEY_PAD_LAYOUT), unknown.rejectedKeys)
        }
        assertEquals(StartExtra.Absent, parseOnly().extras.padLayout)
        assertTrue(parseOnly(padLayout = StartExtra.Given("grid_3x3")).extras.describe().endsWith(";padLayout=grid_3x3"))
        assertTrue(StartExtras.DIAGNOSTICS.describe().endsWith(";padLayout=kept"))
    }

    @Test
    fun PadShape_AWireKeySetsIt_AnUnknownOneIsRefused_NoneKeepsTheSaved() {
        assertEquals(StartExtra.Given(PadShapeMode.Pop), parseOnly(padShape = StartExtra.Given("pop")).extras.padShape)
        assertEquals(
            StartExtra.Given(PadShapeMode.GlowByHits),
            parseOnly(padShape = StartExtra.Given("glow_by_hits")).extras.padShape,
        )
        val unknown = parseOnly(padShape = StartExtra.Given("wobble"))
        assertEquals(StartExtra.Absent, unknown.extras.padShape)
        assertEquals(listOf(StartExtras.KEY_PAD_SHAPE), unknown.rejectedKeys)
        assertEquals(StartExtra.Absent, parseOnly().extras.padShape)
        assertEquals("padShape", StartExtras.KEY_PAD_SHAPE)
    }

    // P17 takes: the rate as Hz and the sparkles switch as on / off; a value outside them is refused and keeps the saved setting.
    @Test
    fun AnimationRate_AStepsHzSetsIt_AnyOtherIsRefused_NoneKeepsTheSaved() {
        assertEquals(
            StartExtra.Given(AnimationRate.Hz90),
            parseTake(animationHz = StartExtra.Given(90)).extras.animationRate,
        )
        assertEquals(
            StartExtra.Given(AnimationRate.Hz15),
            parseTake(animationHz = StartExtra.Given(15)).extras.animationRate,
        )
        val unknown = parseTake(animationHz = StartExtra.Given(120))
        assertEquals(StartExtra.Absent, unknown.extras.animationRate)
        assertEquals(listOf(StartExtras.KEY_ANIMATION_HZ), unknown.rejectedKeys)
        assertEquals(StartExtra.Absent, parseTake().extras.animationRate)
        assertEquals("animHz", StartExtras.KEY_ANIMATION_HZ)
    }

    @Test
    fun Sparkles_OnOrOffSetsIt_AnyOtherTextIsRefused_NoneKeepsTheSaved() {
        assertEquals(StartExtra.Given(true), parseTake(sparkles = StartExtra.Given("on")).extras.sparkles)
        assertEquals(StartExtra.Given(false), parseTake(sparkles = StartExtra.Given("off")).extras.sparkles)
        val unknown = parseTake(sparkles = StartExtra.Given("false"))
        assertEquals(StartExtra.Absent, unknown.extras.sparkles)
        assertEquals(listOf(StartExtras.KEY_SPARKLES), unknown.rejectedKeys)
        assertEquals(StartExtra.Absent, parseTake().extras.sparkles)
        assertEquals("sparkles", StartExtras.KEY_SPARKLES)
    }

    // P21 takes: the slide effect by its wire key; an unknown one is refused and keeps the saved setting.
    @Test
    fun SlideEffect_AWireKeySetsIt_AnyOtherIsRefused_NoneKeepsTheSaved() {
        assertEquals(
            StartExtra.Given(SlideEffect.MagicTrail),
            parseTake(slideEffect = StartExtra.Given("magic_trail")).extras.slideEffect,
        )
        assertEquals(StartExtra.Given(SlideEffect.Off), parseTake(slideEffect = StartExtra.Given("off")).extras.slideEffect)
        val unknown = parseTake(slideEffect = StartExtra.Given("MagicTrail"))
        assertEquals(StartExtra.Absent, unknown.extras.slideEffect)
        assertEquals(listOf(StartExtras.KEY_SLIDE_EFFECT), unknown.rejectedKeys)
        assertEquals(StartExtra.Absent, parseTake().extras.slideEffect)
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
                padLayout = StartExtra.Given(PadLayoutMode.entries.maxBy { it.wireKey.length }),
                padShape = StartExtra.Given(PadShapeMode.entries.maxBy { it.wireKey.length }),
            )
        // engine/api/zenezing_engine.h ZENEZING_OUTPUT_EXTRAS_CAPACITY (with its terminating zero): a longer text makes the output
        // refuse to open.
        assertTrue(longest.describe().length < ENGINE_EXTRAS_CAPACITY, longest.describe())
    }

    /** [StartExtras.parse] with only the given text extras present. */
    private fun parseOnly(
        effectTest: StartExtra<String> = StartExtra.Absent,
        performanceHint: StartExtra<String> = StartExtra.Absent,
        avoidCpu0: StartExtra<String> = StartExtra.Absent,
        padLayout: StartExtra<String> = StartExtra.Absent,
        padShape: StartExtra<String> = StartExtra.Absent,
    ): StartExtrasParse =
        StartExtras.parse(
            subBlockFrames = StartExtra.Absent,
            bufferBursts = StartExtra.Absent,
            trace = StartExtra.Absent,
            effectTest = effectTest,
            effectsBypassed = StartExtra.Absent,
            performanceHint = performanceHint,
            avoidCpu0 = avoidCpu0,
            padLayout = padLayout,
            padShape = padShape,
        )

    /** [StartExtras.parse] with only the given take extras present. */
    private fun parseTake(
        animationHz: StartExtra<Int> = StartExtra.Absent,
        sparkles: StartExtra<String> = StartExtra.Absent,
        slideEffect: StartExtra<String> = StartExtra.Absent,
    ): StartExtrasParse =
        StartExtras.parse(
            subBlockFrames = StartExtra.Absent,
            bufferBursts = StartExtra.Absent,
            trace = StartExtra.Absent,
            effectTest = StartExtra.Absent,
            effectsBypassed = StartExtra.Absent,
            performanceHint = StartExtra.Absent,
            animationHz = animationHz,
            sparkles = sparkles,
            slideEffect = slideEffect,
        )

    private companion object {
        const val ENGINE_EXTRAS_CAPACITY = 128
    }
}
