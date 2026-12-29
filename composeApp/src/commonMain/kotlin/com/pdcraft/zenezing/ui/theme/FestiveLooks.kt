package com.pdcraft.zenezing.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp

// A festive gradient's lower end keeps this share of its base colour's channels: one computed shade for every knit face and the frost
// fill, close to the hand-picked lower ends it replaced, which kept 0.61 to 0.77.
private const val FESTIVE_SHADE_SHARE = 0.7f

// A theme's festive slots: a Studio theme leaves each null and nothing of it is drawn; Christmas fills them. Draw code reads the slot
// and draws what it holds, never the theme's name.

/** The darker lower end of a festive gradient whose top is [base]: its sRGB channels at [FESTIVE_SHADE_SHARE], its alpha kept. */
internal fun festiveShade(base: Color): Color =
    Color(
        red = base.red * FESTIVE_SHADE_SHARE,
        green = base.green * FESTIVE_SHADE_SHARE,
        blue = base.blue * FESTIVE_SHADE_SHARE,
        alpha = base.alpha,
    )

/** A pitch class's pad: its face, the glow at the face's centre, and its note name's colour. */
class PadSkin(val face: Color, val glow: Color, val label: Color)

// Without a pad skin the pads show their role faces (AppColors) and no pad shape; stops and centres are parts of the pad's height.

/** The pad skin slot: each pad's face by its pitch class, its rim, a glassy top band, a corner shade and the pad shapes' glowing form. */
@Suppress("LongParameterList") // Flat immutable look record, read once per layout.
class PadSkinLook(
    /** By pitch class, C first; an unpitched pad takes a natural's by its place. */
    val skins: List<PadSkin>,
    val rim: Color,
    /** A C pad's rim colour; the C's mark is its glow ([AppPadStyle.rootGlowReach]), so the root never relies on colour alone. */
    val rootRim: Color,
    /** The face glows from a centre at [faceCentreY] out to its face colour at [faceStop] of the way to the farthest corner. */
    val faceCentreY: Float,
    val faceStop: Float,
    /** The glassy top band over every face (the velocity cue), gone by [highlightEnd]. */
    val highlight: Color,
    val highlightEnd: Float,
    /** Every pad's shade toward its corners from a centre at [shadeCentreY]: clear up to [shadeStart] of the way, [shade] at the end. */
    val shade: Color,
    val shadeCentreY: Float,
    val shadeStart: Float,
    /** The pad's form glowing inside it on a hit (the Glow pad shape): its colour and its opacity at the glow's peak. */
    val emblemColor: Color,
    val emblemAlpha: Float,
)

/** The hit effect slot: on every played hit a halo, fainter as the pad's hits rise, and a sparkle burst by the hit's strength. */
@Suppress("LongParameterList") // Flat immutable look record, read once per draw cache.
class HitEffectLook(
    val haloColor: Color,
    /** The halo's opacity at the top level, at the start of the flash. */
    val haloAlpha: Float,
    /** The halo's reach from the pad centre at the top level, in pad half-sides; the lowest level reaches [haloLowReach] of it. */
    val haloReach: Float,
    val haloLowReach: Float,
    val sparkleColor: Color,
    val sparkleSize: Dp,
    /** The strongest hit's sparkle reach from the pad centre, in pad half-sides; the softest hit's is [sparkleSoftReach] of it. */
    val sparkleReach: Float,
    val sparkleSoftReach: Float,
    /** A sparkle shrinks to this share of its size by the burst's end. */
    val sparkleEndSize: Float,
)

// The sleigh's bob and its trail's places are parts of the sleigh image's width and height.

/** The stage slot: snowfall (FestiveSnow), the sleigh with its banner and trail at a celebration, and the backdrop. */
@Suppress("LongParameterList") // Flat immutable look record, read once per stage.
class StageLook(
    val snowColor: Color,
    /** Every flake's opacity; falling ones fade from it when the playing stops. */
    val snowAlpha: Float,
    /** A flake's size at scale 1 (the flakes come in sizes around it). */
    val flakeSize: Dp,
    val sleighColor: Color,
    val sleighWidth: Dp,
    /** The sleigh bobs by [sleighBob] of its height, [sleighBobCycles] times per ride. */
    val sleighBob: Float,
    val sleighBobCycles: Float,
    /** [trailDots] dots of [trailSize] in [trailColor], [trailSpacing] apart, wobbling [trailWobble] per dot, [trailWobblePhase] rad on. */
    val trailDots: Int,
    val trailSpacing: Float,
    val trailWobble: Float,
    val trailWobblePhase: Float,
    val trailColor: Color,
    val trailSize: Dp,
    /** The least room above the ledge the scene needs (the sleigh, its mound and its largest flake); less shows no scene. */
    val minHeight: Dp,
    /** The night sky's colour at the top of the scene. */
    val skyTop: Color,
    /** The night sky's colour at the ledge. */
    val skyBottom: Color,
    /** The still stars' colour. */
    val starColor: Color,
    /** A still star's radius. */
    val starRadius: Dp,
    /** A twinkle's size across. */
    val twinkleSize: Dp,
    /** The firs' green. */
    val firColor: Color,
    /** The snow cap on each fir's tip. */
    val firSnow: Color,
    /** A fir's height at scale 1 (the firs come in three heights around it). */
    val firHeight: Dp,
    /** The full moon at the top right of the sky. */
    val moon: MoonLook,
    /** The banner's ribbon colour. */
    val bannerColor: Color,
    /** The banner's shade where its ends fold and tail: black at the art's opacities over the ribbon. */
    val bannerShade: Color,
    /** The banner's text colour. */
    val bannerTextColor: Color,
    /** The banner's text: its size and weight. */
    val bannerTextStyle: TextStyle,
    /** The banner's height: its ribbon is a rounded bar this tall. */
    val bannerHeight: Dp,
    /** The gap between the banner and the sleigh. */
    val bannerGap: Dp,
)

/**
 * The Stage sky's full moon: a disk of [radius], [face] at its centre and [rim] at its edge, in a halo of [glow] at [glowAlpha] at the
 * rim that fades out over [glowReach] past it; its centre [centreFromRight] from the sky's right edge (a picture, not mirrored, as the
 * stars) and [centreFromTop] below its top.
 */
@Suppress("LongParameterList") // Flat immutable look record, read once per backdrop size.
class MoonLook(
    val face: Color,
    val rim: Color,
    val radius: Dp,
    val glow: Color,
    val glowAlpha: Float,
    val glowReach: Dp,
    val centreFromRight: Dp,
    val centreFromTop: Dp,
)

/**
 * A button's knit face: wool over the fill, a seam along its top and its bottom edge, and an edge line. From its edge inwards a seam is a
 * [band] whose inner side is a row of teeth, a gap in the face colour, then a row of stitches; the bottom seam mirrors the top one.
 */
@Suppress("LongParameterList") // Flat immutable look record, read once per button size.
data class KnitLook(
    /** The face's colour at its top; it darkens to [bottom] at its lower edge. */
    val top: Color,
    val content: Color,
    val band: Color,
    /** The band's depth from its edge of the face to the notches between its teeth. */
    val bandDepth: Dp,
    /** How far a tooth reaches past the notches; one tooth per stitch. */
    val toothDepth: Dp,
    /** The face-coloured gap from the notches to the stitch row's tiles. */
    val stitchGap: Dp,
    val stitch: Color,
    val stitchWidth: Dp,
    val stitchHeight: Dp,
    val stitchLineWidth: Dp,
    val edge: Color,
    val edgeWidth: Dp,
) {
    /** The face's lower end, computed from [top] by the one festive shade rule. */
    val bottom: Color get() = festiveShade(top)
}

/** A frost slider's bar: a frosted fill to the value line, flakes and specks in the empty glass. */
@Suppress("LongParameterList") // Flat immutable look record, read once per bar size.
class FrostLook(
    /** The frosted fill's colour at the bar's top; it darkens to [fillBottom] at its bottom. */
    val fillTop: Color,
    val flake: Color,
    val flakeAlphaMin: Float,
    val flakeAlphaMax: Float,
    val speck: Color,
    val speckAlphaMin: Float,
    val speckAlphaMax: Float,
    val speckRadiusMin: Dp,
    val speckRadiusMax: Dp,
    val flakeMin: Dp,
    val flakeMax: Dp,
    /** A frost flake narrower than this is a star. */
    val starBelow: Dp,
    /** A frost flake narrower than this is a star or a plate by layout index; from here on it is a dendrite. */
    val plateBelow: Dp,
    /** The keep chance of a flake at the track's far end; it falls toward the free share. */
    val flakeKeep: Float,
    /** The share of the track's start left free of flakes. */
    val emptyShare: Float,
    val specks: Int,
    /** Candidate flake positions tried before the layout stops. */
    val tries: Int,
    /** The least gap between two flakes' edges. */
    val flakeSpacing: Dp,
    val nameClearance: Dp,
) {
    /** The fill's bottom, computed from [fillTop] by the one festive shade rule. */
    val fillBottom: Color get() = festiveShade(fillTop)
}

/** The icicle line: a wavy ledge along the bar's top, icicles hanging from it, and a streak down each one. */
@Suppress("LongParameterList") // Flat immutable look record, read once per line size.
class IcicleLook(
    val color: Color,
    val ledgeAlpha: Float,
    val ledgeHeight: Dp,
    val lineHeight: Dp,
    val bumpSpacing: Dp,
    val maxLength: Dp,
    /** The share of the width at each edge where icicles run longer. */
    val edgeShare: Float,
    val streak: Color,
    val streakAlpha: Float,
    val streakWidth: Dp,
)

/** The garland: a wire through one arc of bulbs per pad column, the bulbs cycling through [lights] and lit after each snow run starts. */
@Suppress("LongParameterList") // Flat immutable look record, read once per garland size.
class GarlandLook(
    val wire: Color,
    val wireWidth: Dp,
    val lights: List<Color>,
    val bulbsPerArc: Int,
    val sag: Dp,
    val bulbRadiusX: Dp,
    val bulbRadiusY: Dp,
    val glowRadius: Dp,
    val anchor: Color,
    val anchorRadius: Dp,
    /** The gap from the top pad row's edge up to the garland's ground line. */
    val above: Dp,
    val dimBulbAlpha: Float,
    val litGlowAlpha: Float,
)
