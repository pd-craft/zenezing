package com.pdcraft.zenezing.ui.theme

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pdcraft.zenezing.domain.settings.ThemeMode

// The one theme object: every colour and dimension of the app lives here, so a theme or window-size
// change touches one file; a colour or dimension literal anywhere else is a check failure.
//
// Architecture: visual identity lives in a ThemePreset (isDark, colours, typeface + base font sizes,
// base spacing/padding, radii, control proportions, pad styling, motion, festive slots), while responsive screen-size
// adjustments live in WindowLayoutScale (Compact / Medium / Expanded). resolveTheme(preset, sizeClass)
// composes both axes without an N x 3 matrix.

/** Colour roles; every theme preset gives each role a value. */
@Suppress("LongParameterList") // Flat immutable colour-role holder; grouping roles adds indirection on every draw read.
class AppColors(
    val page: Color,
    val surface: Color,
    val control: Color,
    val pressed: Color,
    val disabled: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    /** A natural note's pad, and an unpitched one. */
    val padRim: Color,
    val padFace: Color,
    /** A C pad (the layouts' root); its rim is also heavier ([AppPadGeometry.rootRimWidth]). */
    val padRootRim: Color,
    val padRootFace: Color,
    /** A sharp's pad, darker like a piano's black keys; its note label names the sharp. */
    val padAccidentalRim: Color,
    val padAccidentalFace: Color,
    /** The note name on a pad. */
    val padLabel: Color,
    /** The hit flash ring on a pad. */
    val padFlash: Color,
    /** The slide's crosshair and its trail to the finger's travel. */
    val padGesture: Color,
    /** Behind an open pop-up: dims the instrument, which it also keeps from playing. */
    val scrim: Color,
    /** Primary accent: the chosen option's outline, primary action buttons, active-effect dots, and a slider value line's glow. */
    val accent: Color,
    /** High-contrast foreground on top of [accent] fills. */
    val onAccent: Color,
    /** Filled bar colour inside SliderRow; keeps text legible across 0..100%. */
    val sliderFill: Color,
    /** Coloured high-contrast value text inside SliderRow. */
    val sliderValue: Color,
    /** The sounding value while a slide moves it: a slider's live marker and a card's or tab's live ring. */
    val live: Color,
    /** The fill of the chosen option in every chooser (segments, tiles, tabs, radio rows); [accent] outlines it. */
    val chosen: Color,
    /** Distinct surface for the open effect card container. */
    val cardSurface: Color,
    /** Crisp border separating effect cards and secondary buttons from surrounding surfaces. */
    val cardBorder: Color,
    /** Subtle right-edge scrollbar track. */
    val scrollbarTrack: Color,
    /** Right-edge scrollbar thumb. */
    val scrollbarThumb: Color,
    /** The magic trail's dot colours, one picked at random per dot (owner 2026-12-18, wave 8 P30). */
    val trailDots: List<Color>,
)

/** Type scale in sp (caption, body, control, title, display) plus the theme's [fontFamily]. */
@Suppress("LongParameterList") // Flat immutable typography holder read when building MaterialTheme.Typography.
class AppTypeScale(
    val caption: TextUnit,
    val body: TextUnit,
    val control: TextUnit,
    val title: TextUnit,
    val display: TextUnit,
    val fontFamily: FontFamily = FontFamily.Default,
)

/** Spacing and padding tokens on the theme's density grid. */
class AppSpacing(
    val labelGap: Dp,
    val small: Dp,
    val medium: Dp,
    val large: Dp,
    /** A control row's inner vertical padding, the same in every row. */
    val rowPadding: Dp,
)

/** Corner radii for controls and pill-shaped elements. */
class AppRadii(
    val control: Dp,
    val pill: Dp,
)

/** Window width size class buckets (Material 3 adaptive breakpoints: 600 / 840 dp) used to pick layout scaling. */
enum class WindowSizeClassBucket { Compact, Medium, Expanded }

/** Layout and control-size tokens; ergonomic minimums stay invariant while visual proportions can vary per theme preset. */
@Suppress("LongParameterList") // Flat immutable token holder; grouping adds indirection on every layout read.
class AppSizes(
    val touchTarget: Dp,
    val glyph: Dp,
    val targetGap: Dp,
    val controlRow: Dp,
    val controlRowWithCaption: Dp,
    /** Minimum margin between the instrument and screen sides (keeps edge pads out of the back-gesture zone). */
    val sideMargin: Dp,
    /** Minimum free height for the inline portrait FX panel; below this the panel covers the area between the header and the favourites. */
    val minFxPanelHeight: Dp,
    /** Maximum width of the Settings side pane on medium/expanded screens (keeps pads playable beside it). */
    val settingsPaneMaxWidth: Dp,
    /** Placeholder logo size on the About screen. */
    val aboutLogo: Dp,
    /** Fixed minimum width for the right-aligned value + unit box inside a compact SliderRow. */
    val sliderValueWidth: Dp,
    /** Small active-effect dot shown on a tab when its effect is on. */
    val activeDotSize: Dp,
    /** Stroke width of the live ring (its diameter is [liveMarkSize]). */
    val liveMarkStroke: Dp,
    /** Max pointer travel between two taps to count as a double-tap reset on SliderRow. */
    val doubleTapMaxDistance: Dp,
    /** The chosen effect tab's underline. */
    val tabIndicatorHeight: Dp,
    /** Hairline border width shared between adjacent tabs and around effect cards. */
    val hairlineBorder: Dp,
    /** Compact visual height of a pill-ended SliderRow bar. */
    val sliderBarHeight: Dp,
    /** Width of a SliderRow's live marker (the sounding value while a slide moves the row). */
    val sliderLiveMarkerWidth: Dp,
    /** Diameter of the live ring on an effect card's header and tab while a slide sounds its effect. */
    val liveMarkSize: Dp,
    /** Width of the vertical scroll indicator bar. */
    val scrollbarWidth: Dp,
    /** Minimum thumb height of the vertical scroll indicator. */
    val scrollbarMinThumb: Dp,
    /** Empty space under the favourites row in the tablet portrait layout (a phone has none). */
    val bottomSlotHeight: Dp,
    /** A thumb within this of either end of the Release slider lands on Off or Hold (about 5 mm). */
    val releaseSnapWidth: Dp,
    /** The favourite Sounds row's height under the pads: one line of a name in each button, at least a touch target tall. */
    val favouritesRow: Dp,
    /** A bank-loading spinner's size, and its ring's width. */
    val loadingSpinner: Dp,
    val loadingSpinnerStroke: Dp,
)

/** A flash ring's soft glow: two wider, fainter strokes around its line, each its width and opacity. */
class FlashGlow(val nearWidth: Dp, val nearAlpha: Float, val farWidth: Dp, val farAlpha: Float)

/** Theme-owned visual styling of a pad (combined with window-size pad bounds in [AppPadGeometry]); a data class so a theme copies it. */
@Suppress("LongParameterList") // Flat immutable pad-style holder, resolved once into AppPadGeometry.
data class AppPadStyle(
    val cornerRadius: Dp,
    val rimWidth: Dp,
    val rootRimWidth: Dp,
    /** A C pad's glow: a light at [rootGlowAlpha] on its rim, fading out over at most [rootGlowReach], or [rootGlowGapShare] of the gap. */
    val rootGlowReach: Dp,
    val rootGlowAlpha: Float,
    val rootGlowGapShare: Float,
    val flashWidth: Dp,
    val flashSpread: Float,
    /** The slide's crosshair, at [gestureCrosshairAlpha] so the trail (of [gestureTrailWidth]) to the acting direction stands out. */
    val gestureLineWidth: Dp,
    val gestureCrosshairAlpha: Float,
    val gestureTrailWidth: Dp,
    /** The magic trail: its dots' radius, how far a dot flies at most, and the path length between two dots. */
    val trailDotRadius: Dp,
    val trailReach: Dp,
    val trailSpacing: Dp,
    /** Where a note label's centre sits below the pad's centre, as a part of the pad's height. */
    val labelBelowCentre: Float,
    /** The flash ring's glow; none: a plain ring. */
    val flashGlow: FlashGlow? = null,
)

/**
 * Resolved pad geometry: pads with [gap] between neighbours (half of it at the grid's edge), target minimum [minPadSide]
 * and layout cap [maxPadSide], and corners of [cornerRadius]. The hit flash ring grows from the pad's rim by up to [flashSpread] ×
 * half the pad side at strength 127, less for a softer hit.
 */
@Suppress("LongParameterList") // Flat immutable pad-geometry holder read on layout and draw.
class AppPadGeometry(
    val gap: Dp,
    val minPadSide: Dp,
    val maxPadSide: Dp,
    val cornerRadius: Dp,
    val rimWidth: Dp,
    /** A C pad's rim: heavier, so the root shows without colour. */
    val rootRimWidth: Dp,
    val rootGlowReach: Dp,
    val rootGlowAlpha: Float,
    val rootGlowGapShare: Float,
    val flashWidth: Dp,
    val flashSpread: Float,
    val flashGlow: FlashGlow?,
    val gestureLineWidth: Dp,
    val gestureCrosshairAlpha: Float,
    val gestureTrailWidth: Dp,
    val trailDotRadius: Dp,
    val trailReach: Dp,
    val trailSpacing: Dp,
    val labelBelowCentre: Float,
)

/** Animation and gesture durations; the transitions use the display frame clock, never the animation grid. */
class AppMotion(
    val padFlashMs: Int,
    val doubleTapMs: Int,
    /** Stage, Quick and Pro cross-fade. */
    val viewFadeMs: Int,
    /** A card body opens or closes. */
    val cardMs: Int,
    /** A favourite's chosen face and text colours. */
    val selectMs: Int,
    /** The curve of the transitions above. */
    val easing: Easing,
) {
    /** A tween of [durationMs] on [easing]: the spec of each transition above. */
    fun <T> spec(durationMs: Int): TweenSpec<T> = tween(durationMillis = durationMs, easing = easing)
}

/** Complete visual theme definition (Compact-baseline typography, spacing, radii, pad styling, and colours). */
@Suppress("LongParameterList") // Flat immutable preset record; each new visual theme defines one instance.
class ThemePreset(
    val isDark: Boolean,
    val colors: AppColors,
    /** The control looks that differ between themes; [controlLooksFor] resolves them. */
    val controls: ControlValues,
    val type: AppTypeScale = BaseTypeScale,
    val spacing: AppSpacing = BaseSpacing,
    val radii: AppRadii = DefaultRadii,
    val sizes: AppSizes = BaseSizes,
    val padStyle: AppPadStyle = DefaultPadStyle,
    val motion: AppMotion = DefaultMotion,
    val stage: StageLook? = null,
    val padSkin: PadSkinLook? = null,
    val hitEffect: HitEffectLook? = null,
    val sliderGlow: SliderGlow? = null,
    /** The festive looks; null in a Studio theme. */
    val background: BackgroundLook? = null,
    val knit: KnitLook? = null,
    val chosenKnit: KnitLook? = null,
    /** The unchosen favourites' knit faces by position; null: the plain favourite look. */
    val favouriteKnits: List<KnitLook>? = null,
    val frost: FrostLook? = null,
    val icicles: IcicleLook? = null,
    val garland: GarlandLook? = null,
)

/** Window-size-class responsive adjustments applied on top of any [ThemePreset]. */
@Suppress("LongParameterList") // Flat immutable responsive-scale record per window size class.
private class WindowLayoutScale(
    val bodyControlDeltaSp: Float,
    val headingDeltaSp: Float,
    val spacingSmallDelta: Dp,
    val spacingLargeDelta: Dp,
    val padCornerDelta: Dp,
    val padGap: Dp,
    val minPadSide: Dp,
    val maxPadSide: Dp,
)

/** Resolved immutable theme values provided via [AppTheme.values] for a `(ThemePreset, WindowSizeClassBucket)` pair. */
@Suppress("LongParameterList") // Flat root container holding all resolved theme role groups without nested wrappers.
class AppThemeValues(
    val isDark: Boolean,
    val colors: AppColors,
    val type: AppTypeScale,
    /** One text style per text role, from [type] and [colors]. */
    val text: AppTextStyles,
    val spacing: AppSpacing,
    val radii: AppRadii,
    val sizes: AppSizes,
    /** One look per control kind, from [colors], [sizes] and [radii]. */
    val controls: AppControlLooks,
    val pad: AppPadGeometry,
    val motion: AppMotion,
    /** The festive slots ([ThemePreset]); null in a Studio theme. */
    val stage: StageLook?,
    val padSkin: PadSkinLook?,
    val hitEffect: HitEffectLook?,
    val background: BackgroundLook?,
    val icicles: IcicleLook?,
    val garland: GarlandLook?,
)

// Start palettes: dark look and light look; the visual design wave extends or replaces them with further ThemePresets.
private val DarkColors = AppColors(
    page = Color(0xFF16181D),
    surface = Color(0xFF1F2228),
    control = Color(0xFF2A2E37),
    pressed = Color(0xFF3A404D),
    disabled = Color(0xFF5A606B),
    line = Color(0xFF363B46),
    text = Color(0xFFE6E6E6),
    muted = Color(0xFF9AA0A6),
    padRim = Color(0xFF4A4D55),
    padFace = Color(0xFF2A2E37),
    padRootRim = Color(0xFF4CC9F0),
    padRootFace = Color(0xFF1F3A45),
    padAccidentalRim = Color(0xFF363B46),
    padAccidentalFace = Color(0xFF1A1C22),
    padLabel = Color(0xFFC9CDD3),
    padFlash = Color(0xFFE6E6E6),
    padGesture = Color(0xFFE6E6E6),
    scrim = Color(0x99000000),
    accent = Color(0xFF4CC9F0),
    onAccent = Color(0xFF0B1319),
    sliderFill = Color(0xFF17586E),
    sliderValue = Color(0xFF8BE5FF),
    live = Color(0xFF8BE5FF),
    chosen = Color(0xFF17586E),
    cardSurface = Color(0xFF232730),
    cardBorder = Color(0xFF4A5162),
    scrollbarTrack = Color(0x339AA0A6),
    scrollbarThumb = Color(0xCC9AA0A6),
    // Bright, strong tones (owner 2026-12-18: pale ones read as white): red, orange, yellow, green, cyan, blue, magenta.
    trailDots = listOf(
        Color(0xFFFF5252), Color(0xFFFFA040), Color(0xFFFFE040), Color(0xFF5CF08A), Color(0xFF40E8FF), Color(0xFF5C9DFF),
        Color(0xFFF05CFF),
    ),
)

private val LightColors = AppColors(
    page = Color(0xFFF3F4F6),
    surface = Color(0xFFFFFFFF),
    control = Color(0xFFE5E7EB),
    pressed = Color(0xFFD1D5DB),
    disabled = Color(0xFF9CA3AF),
    line = Color(0xFFC7CDD6),
    text = Color(0xFF181A1F),
    muted = Color(0xFF5A606B),
    padRim = Color(0xFFB5BCC7),
    padFace = Color(0xFFE5E7EB),
    padRootRim = Color(0xFF0E7490),
    padRootFace = Color(0xFFCFECF4),
    padAccidentalRim = Color(0xFF8B929E),
    padAccidentalFace = Color(0xFFBFC5CE),
    padLabel = Color(0xFF30343B),
    padFlash = Color(0xFF181A1F),
    padGesture = Color(0xFF181A1F),
    scrim = Color(0x66000000),
    accent = Color(0xFF0E7490),
    onAccent = Color(0xFFFFFFFF),
    sliderFill = Color(0xFFBAE6FD),
    sliderValue = Color(0xFF0C5C75),
    live = Color(0xFF0C5C75),
    chosen = Color(0xFFBAE6FD),
    cardSurface = Color(0xFFFAFBFD),
    cardBorder = Color(0xFF94A3B8),
    scrollbarTrack = Color(0x265A606B),
    scrollbarThumb = Color(0xB35A606B),
    // The dark themes' tones deepened so they show on the light page: red, orange, amber, green, teal, blue, magenta.
    trailDots = listOf(
        Color(0xFFD32F2F), Color(0xFFE65100), Color(0xFFD99A00), Color(0xFF2E9E4F), Color(0xFF00838F), Color(0xFF1E5FD0),
        Color(0xFFB0179E),
    ),
)

private val BaseTypeScale = AppTypeScale(caption = 12.sp, body = 14.sp, control = 16.sp, title = 20.sp, display = 28.sp)
private val BaseSpacing = AppSpacing(labelGap = 4.dp, small = 8.dp, medium = 16.dp, large = 24.dp, rowPadding = 4.dp)
private val DefaultRadii = AppRadii(control = 12.dp, pill = 24.dp)
private val DefaultMotion =
    AppMotion(padFlashMs = 220, doubleTapMs = 350, viewFadeMs = 200, cardMs = 250, selectMs = 150, easing = FastOutSlowInEasing)
private val DefaultPadStyle =
    AppPadStyle(
        cornerRadius = 12.dp, rimWidth = 2.dp, rootRimWidth = 1.dp, flashWidth = 4.dp, flashSpread = 0.3f,
        // The crosshair fainter than the trail, so the direction that acts stands out.
        gestureLineWidth = 1.dp, gestureCrosshairAlpha = 0.4f, gestureTrailWidth = 2.dp,
        // A glory around the thin C rim, as deep inside as outside, at most three quarters of the pad gap (owner 2026-12-18, wave 8 P23).
        rootGlowReach = 12.dp, rootGlowAlpha = 0.55f, rootGlowGapShare = 0.75f,
        trailDotRadius = 1.dp, trailReach = 64.dp, trailSpacing = 16.dp,
        // In the pad's lower third.
        labelBelowCentre = 0.25f,
    )

private val BaseSizes = AppSizes(
    touchTarget = 48.dp,
    glyph = 24.dp,
    targetGap = 8.dp,
    controlRow = 48.dp,
    controlRowWithCaption = 64.dp,
    sideMargin = 16.dp,
    minFxPanelHeight = 200.dp,
    settingsPaneMaxWidth = 420.dp,
    aboutLogo = 72.dp,
    sliderValueWidth = 88.dp,
    activeDotSize = 6.dp,
    liveMarkStroke = 2.dp,
    doubleTapMaxDistance = 36.dp,
    tabIndicatorHeight = 3.dp,
    hairlineBorder = 1.dp,
    sliderBarHeight = 36.dp,
    sliderLiveMarkerWidth = 3.dp,
    liveMarkSize = 10.dp,
    scrollbarWidth = 4.dp,
    scrollbarMinThumb = 24.dp,
    bottomSlotHeight = 44.dp,
    releaseSnapWidth = 32.dp,
    favouritesRow = 64.dp,
    loadingSpinner = 20.dp,
    loadingSpinnerStroke = 2.dp,
)

// Studio's control values: a control takes its own value here only where one theme value can carry it; the chosen look and the pressed
// colour stay the same in every theme (owner 2026-12-18).
private val StudioStepperWidth = 2.dp

private val DarkControlValues = ControlValues(
    sliderDragFill = DarkColors.control,
    stepperBorder = BorderStroke(StudioStepperWidth, DarkColors.line),
    switchTrack = Color(0xFF36343B),
    chosenWeight = FontWeight.Normal,
    tileOverline = DarkColors.text,
    tileBorder = BorderStroke(BaseSizes.hairlineBorder, DarkColors.line),
    readoutColor = DarkColors.text,
    readoutWeight = FontWeight.Normal,
)

private val LightControlValues = ControlValues(
    sliderDragFill = LightColors.control,
    stepperBorder = BorderStroke(StudioStepperWidth, LightColors.line),
    switchTrack = Color(0xFFE6E0E9),
    chosenWeight = FontWeight.Normal,
    tileOverline = LightColors.text,
    tileBorder = BorderStroke(BaseSizes.hairlineBorder, LightColors.line),
    readoutColor = LightColors.text,
    readoutWeight = FontWeight.Normal,
)

private val DarkPreset = ThemePreset(isDark = true, colors = DarkColors, controls = DarkControlValues)
private val LightPreset = ThemePreset(isDark = false, colors = LightColors, controls = LightControlValues)

// Christmas's festive slots. The sparkle look is shared by the hit's burst and the sleigh's trail.
private val ChristmasSparkleColor = Color(0xFFFFF4C2)
private val ChristmasSparkleSize = 3.dp

// The festive colours several slots share: gold (the pad rim, the banner, the garland's anchor), its dark ink, the icy white (the firs'
// snow, the icicles) and the snow white (the stage's flakes).
private val ChristmasGold = Color(0xFFF2C14E)
private val ChristmasGoldInk = Color(0xFF2A1A00)
private val ChristmasIce = Color(0xFFEAF6FF)
private val ChristmasSnow = Color(0xFFF2F7FF)

private val ChristmasPadSkin = PadSkinLook(
    // The round 2 colour chart (owner 2026-12-17): C to B, the sharps a deeper shade of the natural below.
    skins = listOf(
        PadSkin(face = Color(0xFF8F1D2E), glow = Color(0xFFB03045), label = Color(0xFFFFFFFF)),
        PadSkin(face = Color(0xFF5C1220), glow = Color(0xFF76202F), label = Color(0xFFFFFFFF)),
        PadSkin(face = Color(0xFF17616F), glow = Color(0xFF237482), label = Color(0xFFFFFFFF)),
        PadSkin(face = Color(0xFF0E3F49), glow = Color(0xFF18535F), label = Color(0xFFFFFFFF)),
        PadSkin(face = Color(0xFFB8801F), glow = Color(0xFFD29A36), label = ChristmasGoldInk),
        PadSkin(face = Color(0xFF1C5C3B), glow = Color(0xFF2A7350), label = Color(0xFFFFFFFF)),
        PadSkin(face = Color(0xFF123D27), glow = Color(0xFF1D5237), label = Color(0xFFFFFFFF)),
        PadSkin(face = Color(0xFF9E1F4E), glow = Color(0xFFC03468), label = Color(0xFFFFFFFF)),
        PadSkin(face = Color(0xFF651333), glow = Color(0xFF801F45), label = Color(0xFFFFFFFF)),
        PadSkin(face = Color(0xFFB96A18), glow = Color(0xFFD5852C), label = Color(0xFF2A1200)),
        PadSkin(face = Color(0xFF7E440E), glow = Color(0xFF975518), label = Color(0xFFFFFFFF)),
        PadSkin(face = Color(0xFF36681F), glow = Color(0xFF4A8530), label = Color(0xFFFFFFFF)),
    ),
    rim = Color(0x1FFFFFFF),
    rootRim = ChristmasGold,
    // The colour chart's gradients: the face glows from near the top, the glassy band fades by under half the height, and the corner
    // shade centres a little above the middle.
    faceCentreY = 0.3f,
    faceStop = 0.7f,
    highlight = Color(0x24FFFFFF),
    highlightEnd = 0.45f,
    // One shade on every pad, the darker corners octave 3 had before (owner 2026-12-18).
    shade = Color(0x80000000),
    shadeCentreY = 0.45f,
    shadeStart = 0.1f,
    emblemColor = Color(0xFFFFE7A8),
    emblemAlpha = 0.8f,
)

private val ChristmasHitEffect = HitEffectLook(
    haloColor = Color(0xFFFFC94D),
    haloAlpha = 0.85f,
    haloReach = 1.6f,
    haloLowReach = 0.55f,
    sparkleColor = ChristmasSparkleColor,
    sparkleSize = ChristmasSparkleSize,
    sparkleReach = 2.16f,
    sparkleSoftReach = 0.4f,
    sparkleEndSize = 0.4f,
)

private val ChristmasStage = StageLook(
    snowColor = ChristmasSnow,
    snowAlpha = 0.35f,
    flakeSize = 14.dp,
    sleighColor = Color(0xFFE5483D),
    sleighWidth = 150.dp,
    sleighBob = 0.04f,
    sleighBobCycles = 3f,
    trailDots = 10,
    trailSpacing = 0.09f,
    trailWobble = 0.03f,
    trailWobblePhase = 0.9f,
    trailColor = ChristmasSparkleColor,
    trailSize = ChristmasSparkleSize,
    // The sleigh 46.5 dp (its art at 150 dp wide), its mound 31.5 dp and its largest flake 21 dp take 99 dp; the 31 dp margin
    // is unproven on a phone.
    minHeight = 130.dp,
    // The still backdrop. The firs' green is this look's own (a fir is no pad's face). The sky is 40 % opaque so the
    // window's snow layer behind it shows through.
    skyTop = Color(0x660B1A33),
    skyBottom = Color(0x661E3358),
    starColor = ChristmasSparkleColor,
    starRadius = 1.2.dp,
    twinkleSize = 7.dp,
    firColor = Color(0xFF123D27),
    firSnow = ChristmasIce,
    firHeight = 56.dp,
    bannerColor = ChristmasGold,
    bannerShade = Color(0xFF000000),
    bannerTextColor = ChristmasGoldInk,
    bannerTextStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bannerHeight = 26.dp,
    bannerGap = 6.dp,
)

// The flash ring thinner and further than the Studio one, halo-like, with its glow on (owner 2026-12-17).
private val ChristmasPadStyle =
    DefaultPadStyle.copy(
        flashWidth = 2.dp,
        flashSpread = 0.45f,
        flashGlow = FlashGlow(nearWidth = 6.dp, nearAlpha = 0.3f, farWidth = 12.dp, farAlpha = 0.12f),
    )

// Ice light on the value line: a near-white core in an icy blue glow (owner 2026-12-18, the frost slider picture of round 1).
private val FrostSliderGlow = SliderGlow(
    glow = Color(0xFF7FDBFF),
    glowAlpha = 0.85f,
    reach = 22.dp,
    core = Color(0xFFF2FCFF),
    coreReach = 4.dp,
)

// Christmas's control looks: the festive values.
private val ChristmasControlValues = ControlValues(
    sliderDragFill = DarkColors.pressed,
    stepperBorder = BorderStroke(BaseSizes.hairlineBorder, DarkColors.cardBorder),
    switchTrack = DarkColors.control,
    chosenWeight = FontWeight.SemiBold,
    tileOverline = DarkColors.muted,
    tileBorder = BorderStroke(BaseSizes.hairlineBorder, DarkColors.cardBorder),
    readoutColor = DarkColors.sliderValue,
    readoutWeight = FontWeight.SemiBold,
)

// Christmas's knit, background, frost bar, icicle line and garland; the colours await the owner's colour pass (owner 2026-12-17).
private val ChristmasBackground = BackgroundLook(
    // The window's start colour is the same page top: androidApp res/values/colors.xml start_background; keep the two equal.
    top = Color(0xFF0A1626),
    middle = Color(0xFF0C2232),
    middleAt = 0.55f,
    bottom = Color(0xFF0E2E35),
)

private val ChristmasKnit = KnitLook(
    top = Color(0xFF2A4668),
    bottom = Color(0xFF1D334F),
    content = Color(0xFFF2F6FB),
    stitch = Color(0xFFEFE2C4),
    stitchAlpha = 0.3f,
    stitchWidth = 8.dp,
    stitchHeight = 6.dp,
    stitchInset = 4.dp,
    stitchLineWidth = 1.4.dp,
    edge = Color(0x4DDCEBFF),
    edgeWidth = 1.5.dp,
)

private val ChristmasChosenKnit = KnitLook(
    top = Color(0xFFF7D36B),
    bottom = Color(0xFFDCA63A),
    content = ChristmasGoldInk,
    stitch = Color(0xFFA8322A),
    stitchAlpha = 0.45f,
    stitchWidth = 8.dp,
    stitchHeight = 6.dp,
    stitchInset = 4.dp,
    stitchLineWidth = 1.5.dp,
    edge = Color(0xFFFFEAA6),
    edgeWidth = 2.dp,
)

// The unchosen favourites by position, each its own colour (owner 2026-12-18): the mockup's pine and crimson, and the teal and raspberry
// faces of the pad chart. The chosen favourite is gold whatever its position.
private val ChristmasFavouriteKnits = listOf(
    ChristmasKnit.copy(top = Color(0xFF24573F), bottom = Color(0xFF1A4330)),
    ChristmasKnit.copy(top = Color(0xFF7A2330), bottom = Color(0xFF5E1A25)),
    ChristmasKnit.copy(top = Color(0xFF17616F), bottom = Color(0xFF0E3F49)),
    ChristmasKnit.copy(top = Color(0xFF9E1F4E), bottom = Color(0xFF651333)),
)

private val ChristmasFrost = FrostLook(
    fillTop = Color(0xFF226477),
    fillMiddle = Color(0xFF1C5869),
    fillMiddleAt = 0.4f,
    fillBottom = Color(0xFF164A59),
    flake = Color(0xFFFFFFFF),
    flakeAlphaMin = 0.12f,
    flakeAlphaMax = 0.32f,
    speck = Color(0xFFFFFFFF),
    speckAlphaMin = 0.2f,
    speckAlphaMax = 0.5f,
    speckRadiusMin = 0.6.dp,
    speckRadiusMax = 1.5.dp,
    flakeMin = 2.dp,
    flakeMax = 22.dp,
    starBelow = 7.dp,
    plateBelow = 13.dp,
    flakeKeep = 0.33f,
    emptyShare = 0.4f,
    specks = 26,
    tries = 420,
    flakeSpacing = 2.dp,
    nameClearance = 110.dp,
)

private val ChristmasIcicles = IcicleLook(
    color = ChristmasIce,
    ledgeAlpha = 0.85f,
    ledgeHeight = 4.5.dp,
    lineHeight = 18.dp,
    bumpSpacing = 14.dp,
    maxLength = 28.dp,
    edgeShare = 0.3f,
    streak = Color(0xFFFFFFFF),
    streakAlpha = 0.45f,
    streakWidth = 0.6.dp,
)

private val ChristmasGarland = GarlandLook(
    wire = Color(0xFF2C4A36),
    wireWidth = 1.6.dp,
    lights = listOf(Color(0xFFFF5A5A), Color(0xFFFFD24A), Color(0xFF5EE08A), Color(0xFF5CC8FF)),
    bulbsPerArc = 7,
    sag = 16.dp,
    bulbRadiusX = 2.8.dp,
    bulbRadiusY = 4.dp,
    glowRadius = 11.dp,
    anchor = ChristmasGold,
    anchorRadius = 2.6.dp,
    above = 16.dp,
    dimBulbAlpha = 0.45f,
    litGlowAlpha = 0.3f,
)

// Christmas: the festive look on the dark base (owner 2026-12-17).
private val ChristmasPreset =
    ThemePreset(
        isDark = true,
        colors = DarkColors,
        controls = ChristmasControlValues,
        padStyle = ChristmasPadStyle,
        stage = ChristmasStage,
        padSkin = ChristmasPadSkin,
        hitEffect = ChristmasHitEffect,
        sliderGlow = FrostSliderGlow,
        background = ChristmasBackground,
        knit = ChristmasKnit,
        chosenKnit = ChristmasChosenKnit,
        favouriteKnits = ChristmasFavouriteKnits,
        frost = ChristmasFrost,
        icicles = ChristmasIcicles,
        garland = ChristmasGarland,
    )

private val CompactScale = WindowLayoutScale(
    bodyControlDeltaSp = 0f,
    headingDeltaSp = 0f,
    spacingSmallDelta = 0.dp,
    spacingLargeDelta = 0.dp,
    padCornerDelta = 0.dp,
    padGap = 8.dp,
    minPadSide = 48.dp,
    maxPadSide = 140.dp,
)

private val MediumScale = WindowLayoutScale(
    bodyControlDeltaSp = 1f,
    headingDeltaSp = 2f,
    spacingSmallDelta = 2.dp,
    spacingLargeDelta = 4.dp,
    padCornerDelta = 2.dp,
    padGap = 12.dp,
    minPadSide = 64.dp,
    maxPadSide = 160.dp,
)

private val ExpandedScale = WindowLayoutScale(
    bodyControlDeltaSp = 2f,
    headingDeltaSp = 4f,
    spacingSmallDelta = 4.dp,
    spacingLargeDelta = 8.dp,
    padCornerDelta = 4.dp,
    padGap = 16.dp,
    minPadSide = 72.dp,
    maxPadSide = 180.dp,
)

private fun scaleFor(sizeClass: WindowSizeClassBucket): WindowLayoutScale =
    when (sizeClass) {
        WindowSizeClassBucket.Compact -> CompactScale
        WindowSizeClassBucket.Medium -> MediumScale
        WindowSizeClassBucket.Expanded -> ExpandedScale
    }

/** Picks the [ThemePreset] for [themeMode]. */
fun themePresetFor(themeMode: ThemeMode): ThemePreset =
    when (themeMode) {
        ThemeMode.Dark -> DarkPreset
        ThemeMode.Light -> LightPreset
        ThemeMode.Christmas -> ChristmasPreset
    }

/** Composes any visual [preset] with the responsive [sizeClass] scale into concrete [AppThemeValues]. */
@Suppress("LongMethod") // Flat resolver: one line per theme slot it copies.
fun resolveTheme(preset: ThemePreset, sizeClass: WindowSizeClassBucket): AppThemeValues {
    val s = scaleFor(sizeClass)
    val type =
        AppTypeScale(
            caption = preset.type.caption,
            body = (preset.type.body.value + s.bodyControlDeltaSp).sp,
            control = (preset.type.control.value + s.bodyControlDeltaSp).sp,
            title = (preset.type.title.value + s.headingDeltaSp).sp,
            display = (preset.type.display.value + s.headingDeltaSp).sp,
            fontFamily = preset.type.fontFamily,
        )
    return AppThemeValues(
        isDark = preset.isDark,
        colors = preset.colors,
        type = type,
        text = textStylesFor(type, preset.colors, preset.controls.readoutColor, preset.controls.readoutWeight),
        spacing = AppSpacing(
            labelGap = preset.spacing.labelGap + s.spacingSmallDelta,
            small = preset.spacing.small + s.spacingSmallDelta,
            medium = preset.spacing.medium + s.spacingLargeDelta,
            large = preset.spacing.large + s.spacingLargeDelta,
            rowPadding = preset.spacing.rowPadding + s.spacingSmallDelta,
        ),
        radii = preset.radii,
        sizes = preset.sizes,
        controls =
            controlLooksFor(
                preset.colors,
                preset.sizes,
                preset.radii,
                preset.sliderGlow,
                preset.frost,
                preset.controls,
                preset.knit,
                preset.chosenKnit,
                preset.favouriteKnits,
            ),
        pad = AppPadGeometry(
            gap = s.padGap,
            minPadSide = s.minPadSide,
            maxPadSide = s.maxPadSide,
            cornerRadius = preset.padStyle.cornerRadius + s.padCornerDelta,
            rimWidth = preset.padStyle.rimWidth,
            rootRimWidth = preset.padStyle.rootRimWidth,
            rootGlowReach = preset.padStyle.rootGlowReach,
            rootGlowAlpha = preset.padStyle.rootGlowAlpha,
            rootGlowGapShare = preset.padStyle.rootGlowGapShare,
            flashWidth = preset.padStyle.flashWidth,
            flashSpread = preset.padStyle.flashSpread,
            flashGlow = preset.padStyle.flashGlow,
            gestureLineWidth = preset.padStyle.gestureLineWidth,
            gestureCrosshairAlpha = preset.padStyle.gestureCrosshairAlpha,
            gestureTrailWidth = preset.padStyle.gestureTrailWidth,
            trailDotRadius = preset.padStyle.trailDotRadius,
            trailReach = preset.padStyle.trailReach,
            trailSpacing = preset.padStyle.trailSpacing,
            labelBelowCentre = preset.padStyle.labelBelowCentre,
        ),
        motion = preset.motion,
        stage = preset.stage,
        padSkin = preset.padSkin,
        hitEffect = preset.hitEffect,
        background = preset.background,
        icicles = preset.icicles,
        garland = preset.garland,
    )
}

// Pre-resolved table for built-in ThemeMode x WindowSizeClassBucket pairs so recompositions allocate nothing.
private val ResolvedBuiltInThemes: Map<Pair<ThemeMode, WindowSizeClassBucket>, AppThemeValues> =
    buildMap {
        for (mode in ThemeMode.entries) {
            val preset = themePresetFor(mode)
            for (bucket in WindowSizeClassBucket.entries) {
                put(mode to bucket, resolveTheme(preset, bucket))
            }
        }
    }

/** Picks the resolved theme values for [sizeClass] and [themeMode]. */
fun themeValuesFor(sizeClass: WindowSizeClassBucket, themeMode: ThemeMode = ThemeMode.Dark): AppThemeValues =
    ResolvedBuiltInThemes.getValue(themeMode to sizeClass)

@Suppress("CompositionLocalAllowlist") // Single theme root provides app colours, spacing, and pad geometry via CompositionLocal.
private val LocalAppTheme = staticCompositionLocalOf { themeValuesFor(WindowSizeClassBucket.Compact, ThemeMode.Dark) }

/** The platform window's look: dark or light system bars over the [page] colour. */
fun interface WindowLook {
    fun apply(isDark: Boolean, page: Color)
}

/** Theme root: [themeMode] at [sizeClass] into `MaterialTheme`; [windowLook] gets the theme's darkness and page colour on each change. */
@Suppress("ModifierMissing") // Theme root: the page surface fills the window; no caller sizes the theme.
@Composable
fun AppTheme(
    sizeClass: WindowSizeClassBucket = WindowSizeClassBucket.Compact,
    themeMode: ThemeMode = ThemeMode.Dark,
    windowLook: WindowLook? = null,
    content: @Composable () -> Unit,
) {
    val theme = themeValuesFor(sizeClass, themeMode)
    val currentWindowLook by rememberUpdatedState(windowLook)
    // Applied in the composition's apply phase, so the first frame already has the theme's bars; again only on a change.
    DisposableEffect(theme.isDark, theme.colors.page) {
        currentWindowLook?.apply(theme.isDark, theme.colors.page)
        onDispose {}
    }
    val t = theme.type
    val colorScheme = remember(theme) { materialColorScheme(theme.colors, theme.isDark) }
    val pressed = remember(theme) { PressedIndication(theme.colors.pressed) }
    CompositionLocalProvider(LocalAppTheme provides theme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography(
                bodySmall = TextStyle(fontSize = t.caption, fontFamily = t.fontFamily),
                labelSmall = TextStyle(fontSize = t.caption, fontFamily = t.fontFamily),
                bodyMedium = TextStyle(fontSize = t.body, fontFamily = t.fontFamily),
                labelMedium = TextStyle(fontSize = t.body, fontFamily = t.fontFamily),
                bodyLarge = TextStyle(fontSize = t.control, fontFamily = t.fontFamily),
                labelLarge = TextStyle(fontSize = t.control, fontFamily = t.fontFamily),
                titleMedium = TextStyle(fontSize = t.control, fontFamily = t.fontFamily),
                titleLarge = TextStyle(fontSize = t.title, fontFamily = t.fontFamily),
                headlineSmall = TextStyle(fontSize = t.display, fontFamily = t.fontFamily),
            ),
        ) {
            // Inside MaterialTheme, which provides its own ripple: every clickable, selectable and toggleable shows the pressed role.
            CompositionLocalProvider(LocalIndication provides pressed) {
                // The page surface under every screen, filling the window; a theme with a background lets it show through.
                Surface(
                    modifier = Modifier.fillMaxSize().themeBackground(theme.background),
                    color = if (theme.background == null) MaterialTheme.colorScheme.surface else Color.Transparent,
                    // Transparent would take the window's content colour; the text keeps the surface's onSurface in every theme.
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) { content() }
            }
        }
    }
}

/** The page background's gradient, drawn behind the content; a theme without one adds no modifier. */
private fun Modifier.themeBackground(look: BackgroundLook?): Modifier =
    if (look == null) {
        this
    } else {
        drawWithCache {
            val brush =
                Brush.verticalGradient(
                    0f to look.top,
                    look.middleAt to look.middle,
                    1f to look.bottom,
                    startY = 0f,
                    endY = size.height,
                )
            onDrawBehind { drawRect(brush) }
        }
    }

/**
 * Material's colour scheme with every slot the app's Material components read taken from an [AppColors] role, so no stock colour shows
 * in any theme; the error slots keep Material's (the app shows no error state).
 */
private fun materialColorScheme(c: AppColors, isDark: Boolean): ColorScheme =
    (if (isDark) darkColorScheme() else lightColorScheme()).copy(
        primary = c.accent,
        onPrimary = c.onAccent,
        primaryContainer = c.chosen,
        onPrimaryContainer = c.text,
        inversePrimary = c.accent,
        secondary = c.accent,
        onSecondary = c.onAccent,
        secondaryContainer = c.sliderFill,
        onSecondaryContainer = c.text,
        tertiary = c.accent,
        onTertiary = c.onAccent,
        tertiaryContainer = c.chosen,
        onTertiaryContainer = c.text,
        background = c.page,
        onBackground = c.text,
        surface = c.surface,
        onSurface = c.text,
        surfaceVariant = c.control,
        onSurfaceVariant = c.muted,
        surfaceTint = c.accent,
        inverseSurface = c.text,
        inverseOnSurface = c.page,
        outline = c.line,
        outlineVariant = c.cardBorder,
        scrim = c.scrim,
        surfaceBright = c.control,
        surfaceContainer = c.surface,
        surfaceContainerHigh = c.control,
        surfaceContainerHighest = c.control,
        surfaceContainerLow = c.surface,
        surfaceContainerLowest = c.page,
        surfaceDim = c.page,
    )

/** Read access to the theme values from composables. */
object AppTheme {
    val values: AppThemeValues
        @Composable @ReadOnlyComposable get() = LocalAppTheme.current
}
