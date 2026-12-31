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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pdcraft.zenezing.domain.settings.ThemeMode

// The theme block (this package's files hold every colour and dimension of the app), so a theme or window-size change edits
// those files; a colour or dimension literal anywhere else is a check failure.
//
// Architecture: visual identity lives in a ThemePreset (isDark, colours, typeface + base font sizes,
// base spacing/padding, radii, control proportions, pad styling, motion, festive slots), while responsive screen-size
// adjustments live in WindowLayoutScale (Compact / Medium / Expanded). resolveTheme(preset, sizeClass)
// composes both axes without an N x 3 matrix.

/** Colour roles; every theme preset gives each role a value. */
@Suppress("LongParameterList") // Flat immutable colour-role holder; grouping roles adds indirection on every draw read.
data class AppColors(
    /**
     * Every screen's background, the one value per theme: the window, the play page behind the pads, the effect
     * panel and its cards, Settings and About, the pickers and the dialogs, and the Material surface slots.
     */
    val background: Color,
    val control: Color,
    val pressed: Color,
    val disabled: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    /** A natural note's pad, and an unpitched one. */
    val padRim: Color,
    val padFace: Color,
    /** A C pad (the layouts' root); its glow ([AppPadGeometry.rootGlowReach]) marks it, so it is not marked by colour alone. */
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
    /** Crisp border separating effect cards and secondary buttons from surrounding surfaces. */
    val cardBorder: Color,
    /** Subtle right-edge scrollbar track. */
    val scrollbarTrack: Color,
    /** Right-edge scrollbar thumb. */
    val scrollbarThumb: Color,
    /** The magic trail's dot colours, one picked at random per dot. */
    val trailDots: List<Color>,
    /**
     * The logo's mark as the first letter on the Zing button, in every state of it. The values repeat the logo's own, whose first site is
     * its drawing files: the mark's amber (`drawable/logo.xml`) on a dark theme, the ground's plum (`drawable/logo_background.xml`) on
     * the light one, where the amber would not show.
     */
    val logoLetter: Color,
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
) {
    /** The gap from the header row down to the icicle line, the view area's roof: the smallest gap. */
    val roofGap: Dp get() = labelGap
}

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
    /** The drawn circle of a small round button, inside its [touchTarget]. */
    val roundButton: Dp,
    val targetGap: Dp,
    val controlRow: Dp,
    val controlRowWithCaption: Dp,
    /** Minimum margin between the instrument and screen sides (keeps edge pads out of the back-gesture zone). */
    val sideMargin: Dp,
    /** Minimum free height for the inline portrait FX panel; below this the panel covers the area between the header and the favourites. */
    val minFxPanelHeight: Dp,
    /** Maximum width of the Settings side pane on medium/expanded screens (keeps pads playable beside it). */
    val settingsPaneMaxWidth: Dp,
    /** The diameter of the logo's circle on the About screen. */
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
    /** An effect tab's height: lower than [touchTarget]. */
    val tabHeight: Dp,
    /** How far a tab's badge sits right and down of where BadgedBox puts it. */
    val tabBadgeNudge: DpOffset,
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
    /** A C pad's rim width; the root is marked by its glow, so it never relies on colour alone. */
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
    /** The piano keys' look; every theme has one. */
    val piano: PianoLook,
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
    val knit: KnitLook? = null,
    /** The favourites' knit faces by position; null: the plain favourite look. */
    val favouriteKnits: List<KnitLook>? = null,
    /** The chosen-button frame; null: no frame (a knit theme then shows the choice by weight alone). */
    val chosenFrame: ChosenFrameStyle? = null,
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
    /** The piano keys' look, from [ThemePreset.piano]. */
    val piano: PianoLook,
    val motion: AppMotion,
    /** The festive slots ([ThemePreset]); null in a Studio theme. */
    val stage: StageLook?,
    val padSkin: PadSkinLook?,
    val hitEffect: HitEffectLook?,
    val icicles: IcicleLook?,
    val garland: GarlandLook?,
) {
    /** The height the view area's roof takes from it: the gap under the header and the icicle line's ledge; 0 in a Studio theme. */
    val roofHeight: Dp get() = if (icicles == null) 0.dp else spacing.roofGap + icicles.ledgeHeight
}

// The Studio palettes, dark and light; the Christmas colours copy the dark one.
private val DarkColors = AppColors(
    background = Color(0xFF1F2228),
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
    cardBorder = Color(0xFF4A5162),
    scrollbarTrack = Color(0x339AA0A6),
    scrollbarThumb = Color(0xCC9AA0A6),
    // Bright, strong tones (pale ones read as white): red, orange, yellow, green, cyan, blue, magenta.
    trailDots = listOf(
        Color(0xFFFF5252), Color(0xFFFFA040), Color(0xFFFFE040), Color(0xFF5CF08A), Color(0xFF40E8FF), Color(0xFF5C9DFF),
        Color(0xFFF05CFF),
    ),
    logoLetter = Color(0xFFFFC24A),
)

private val LightColors = AppColors(
    background = Color(0xFFFFFFFF),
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
    cardBorder = Color(0xFF94A3B8),
    scrollbarTrack = Color(0x265A606B),
    scrollbarThumb = Color(0xB35A606B),
    // The dark themes' tones deepened so they show on the light page: red, orange, amber, green, teal, blue, magenta.
    trailDots = listOf(
        Color(0xFFD32F2F), Color(0xFFE65100), Color(0xFFD99A00), Color(0xFF2E9E4F), Color(0xFF00838F), Color(0xFF1E5FD0),
        Color(0xFFB0179E),
    ),
    logoLetter = Color(0xFF4A1942),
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
        // A glory around the thin C rim, as deep inside as outside, at most three quarters of the pad gap.
        rootGlowReach = 12.dp, rootGlowAlpha = 0.55f, rootGlowGapShare = 0.75f,
        trailDotRadius = 1.dp, trailReach = 64.dp, trailSpacing = 16.dp,
        // In the pad's lower third.
        labelBelowCentre = 0.25f,
    )

private val BaseSizes = AppSizes(
    touchTarget = 48.dp,
    glyph = 24.dp,
    roundButton = 40.dp,
    targetGap = 8.dp,
    controlRow = 48.dp,
    controlRowWithCaption = 64.dp,
    sideMargin = 16.dp,
    minFxPanelHeight = 200.dp,
    settingsPaneMaxWidth = 420.dp,
    aboutLogo = 96.dp,
    sliderValueWidth = 88.dp,
    activeDotSize = 4.5.dp,
    liveMarkStroke = 2.dp,
    doubleTapMaxDistance = 36.dp,
    tabIndicatorHeight = 3.dp,
    tabHeight = 40.dp,
    tabBadgeNudge = DpOffset(1.dp, 3.dp),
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
// colour stay the same in every theme.
private val StudioStepperWidth = 2.dp

private val DarkControlValues = ControlValues(
    sliderDragFill = DarkColors.control,
    stepperBorder = BorderStroke(StudioStepperWidth, DarkColors.line),
    switchTrack = Color(0xFF36343B),
    chosenWeight = FontWeight.Normal,
    tileOverline = DarkColors.text,
    tileBorder = BorderStroke(BaseSizes.hairlineBorder, DarkColors.line),
    tabUnchosenLabel = DarkColors.muted,
    tabChosenFill = DarkColors.background,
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
    tabUnchosenLabel = LightColors.muted,
    tabChosenFill = LightColors.background,
    readoutColor = LightColors.text,
    readoutWeight = FontWeight.Normal,
)

// The piano keys' shape, the same in every theme: a corner, the gap between two keys, the edge, the note names' place, and the
// longest key, 320 dp, the keys' length in landscape on a Pixel 7. A softest hit still lights its key to a third.
private val PianoEdgeWidth = 1.dp
private val PianoLabelInset = 8.dp
private const val PIANO_SOFTEST_LIT = 0.35f
private val PianoCorner = 7.dp
private val PianoGap = 2.dp
private val PianoLongestKey = 320.dp

// Studio Dark's keys; the lit face is the accent, as in Light.
private val DarkPianoLook = PianoLook(
    whiteFace = Color(0xFFD9DCE1),
    cFace = Color(0xFFBFE9F7),
    blackFace = Color(0xFF14161B),
    edge = Color(0xFF0E1014),
    whiteLabel = Color(0xFF30343B),
    blackLabel = Color(0xFFC9CDD3),
    lit = DarkColors.accent,
    softestLit = PIANO_SOFTEST_LIT,
    edgeWidth = PianoEdgeWidth,
    labelInset = PianoLabelInset,
    corner = PianoCorner,
    gap = PianoGap,
    longestKey = PianoLongestKey,
)

// Studio Light's keys: the lit face is the accent; the edge and the labels take the nearest Light roles.
private val LightPianoLook = PianoLook(
    whiteFace = Color(0xFFFFFFFF),
    cFace = LightColors.padRootFace,
    blackFace = Color(0xFF30343B),
    edge = LightColors.padRim,
    whiteLabel = LightColors.padLabel,
    blackLabel = LightColors.padFace,
    lit = LightColors.accent,
    softestLit = PIANO_SOFTEST_LIT,
    edgeWidth = PianoEdgeWidth,
    labelInset = PianoLabelInset,
    corner = PianoCorner,
    gap = PianoGap,
    longestKey = PianoLongestKey,
)

private val DarkPreset = ThemePreset(isDark = true, colors = DarkColors, controls = DarkControlValues, piano = DarkPianoLook)
private val LightPreset = ThemePreset(isDark = false, colors = LightColors, controls = LightControlValues, piano = LightPianoLook)

// Christmas's festive slots. The sparkle look is shared by the hit's burst and the sleigh's trail.
private val ChristmasSparkleColor = Color(0xFFFFF4C2)
private val ChristmasSparkleSize = 3.dp

/**
 * The Christmas palette (few colours, each one constant used everywhere): every button, the
 * Settings page and the effect pages take their colours from these entries, from a neutral (snow over navy) or from the one festive
 * shade ([festiveShade]); the pads and the Stage scene keep their own charts and share an entry only where they use its value.
 */
internal object ChristmasPalette {
    /** Every screen's background, the dark blue behind the pads; the window's start colour is the same value
     * (androidApp res/values/colors.xml start_background): keep the two equal. */
    val navy = Color(0xFF0D2533)
    val pine = Color(0xFF24573F)
    /** The one red: the rightmost favourite's raspberry. */
    val red = Color(0xFF9E1F4E)
    val teal = Color(0xFF17616F)
    /**
     * The header's and the Saxello favourite's seam band, a darker wheat: 3.45:1 on the teal face's top, above the 3:1 a graphic needs
     * (WCAG 1.4.11), below the 4:1 of the other yarns.
     */
    val beige = Color(0xFFC9B385)
    /** Also the pads' root rim, the Stage banner and the garland's anchor. */
    val gold = Color(0xFFF2C14E)
    /** Also the Stage's flakes. */
    val snow = Color(0xFFF2F7FF)
    /** The frost glow's ice blue and the accent of the choosers, values and live marks: kept so these stay blue. */
    val iceBlue = Color(0xFF8BE5FF)
}

// The festive colours of the pads and the Stage only: gold's dark ink (gold pads' names, the banner's text) and the icy white (the
// firs' snow, the icicles).
private val ChristmasGoldInk = Color(0xFF2A1A00)
private val ChristmasIce = Color(0xFFEAF6FF)

private val ChristmasPadSkin = PadSkinLook(
    // The colour chart: C to B, the sharps a deeper shade of the natural below.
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
    rootRim = ChristmasPalette.gold,
    // The colour chart's gradients: the face glows from near the top, the glassy band fades by under half the height, and the corner
    // shade centres a little above the middle.
    faceCentreY = 0.3f,
    faceStop = 0.7f,
    highlight = Color(0x24FFFFFF),
    highlightEnd = 0.45f,
    // One shade on every pad, the same darker corners in every octave.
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

// The full moon (the Moon is full on 24 December 2026). Its top (centre − radius) stays below the longest icicles
// hanging into the sky (ChristmasIcicles.maxLength); the halo reaches past the sky's top and right edge and is cut there.
private val ChristmasMoon = MoonLook(
    face = Color(0xFFFFFAE6),
    rim = Color(0xFFF0E2B6),
    radius = 15.dp,
    glow = Color(0xFFFFF2C8),
    glowAlpha = 0.65f,
    glowReach = 48.dp,
    centreFromRight = 56.dp,
    centreFromTop = 50.dp,
)

// Snow mixed into each sky colour at this share: the night sky a shade lighter, so the black sleigh shows more.
private const val CHRISTMAS_SKY_SNOW_SHARE = 0.12f

// A colour with snow mixed into its RGB at [share], its alpha kept: a sky stays translucent over the snow layer behind it.
private fun snowOver(base: Color, share: Float): Color =
    Color(
        red = base.red + (ChristmasPalette.snow.red - base.red) * share,
        green = base.green + (ChristmasPalette.snow.green - base.green) * share,
        blue = base.blue + (ChristmasPalette.snow.blue - base.blue) * share,
        alpha = base.alpha,
    )

private val ChristmasStage = StageLook(
    snowColor = ChristmasPalette.snow,
    snowAlpha = 0.35f,
    flakeSize = 14.dp,
    sleighColor = ArtInk,
    sleighWidth = 120.dp,
    sleighBob = 0.04f,
    sleighBobCycles = 3f,
    trailDots = 10,
    trailSpacing = 0.09f,
    trailWobble = 0.03f,
    trailWobblePhase = 0.9f,
    trailColor = ChristmasSparkleColor,
    trailSize = ChristmasSparkleSize,
    // The sleigh 37.2 dp (its art at 120 dp wide), its mound 31.5 dp and its largest flake 21 dp take 89.7 dp; the 40.3 dp margin
    // is unproven on a phone.
    minHeight = 130.dp,
    // The still backdrop. The firs' green is this look's own (a fir is no pad's face). The sky is 40 % opaque so the
    // window's snow layer behind it shows through.
    skyTop = snowOver(Color(0x660B1A33), CHRISTMAS_SKY_SNOW_SHARE),
    skyBottom = snowOver(Color(0x661E3358), CHRISTMAS_SKY_SNOW_SHARE),
    starColor = ChristmasSparkleColor,
    starRadius = 1.2.dp,
    twinkleSize = 7.dp,
    firColor = Color(0xFF123D27),
    firSnow = ChristmasIce,
    firHeight = 56.dp,
    moon = ChristmasMoon,
    bannerColor = ChristmasPalette.gold,
    bannerShade = Color(0xFF000000),
    bannerTextColor = ChristmasGoldInk,
    bannerTextStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bannerHeight = 26.dp,
    bannerGap = 6.dp,
)

// The flash ring thinner and further than the Studio one, halo-like, with its glow on.
private val ChristmasPadStyle =
    DefaultPadStyle.copy(
        flashWidth = 2.dp,
        flashSpread = 0.45f,
        flashGlow = FlashGlow(nearWidth = 6.dp, nearAlpha = 0.3f, farWidth = 12.dp, farAlpha = 0.12f),
    )

// Ice light on the value line: a near-white core in an icy blue glow.
private val FrostSliderGlow = SliderGlow(
    glow = ChristmasPalette.iceBlue,
    glowAlpha = 0.85f,
    reach = 22.dp,
    core = ChristmasPalette.snow,
    coreReach = 4.dp,
)

// A Christmas grey: snow over the navy background at [share], so no neutral is a colour of its own.
private fun christmasNeutral(share: Float): Color = snowOver(ChristmasPalette.navy, share)

// Christmas's roles from its palette, the navy the one background of every screen. The pad roles and the trail dots
// stay the Studio Dark ones (the pads keep their look), and so does the scrim: a black dimming, darker than the navy, so a picker or
// a dialog stands apart from the page under it.
private val ChristmasColors = DarkColors.copy(
    background = ChristmasPalette.navy,
    control = christmasNeutral(share = 0.1f),
    pressed = christmasNeutral(share = 0.18f),
    disabled = christmasNeutral(share = 0.35f),
    line = christmasNeutral(share = 0.15f),
    text = ChristmasPalette.snow,
    muted = christmasNeutral(share = 0.6f),
    accent = ChristmasPalette.iceBlue,
    onAccent = ChristmasPalette.navy,
    sliderFill = ChristmasPalette.teal,
    sliderValue = ChristmasPalette.iceBlue,
    live = ChristmasPalette.iceBlue,
    chosen = ChristmasPalette.teal,
    cardBorder = christmasNeutral(share = 0.25f),
    // Translucent like the Studio ones: they lie over the list they scroll.
    scrollbarTrack = ChristmasPalette.snow.copy(alpha = 0.12f),
    scrollbarThumb = ChristmasPalette.snow.copy(alpha = 0.5f),
)

// The unchosen Quick tab's name, lighter than [ChristmasColors.muted] so it reads: 8.2:1 on the navy.
private const val CHRISTMAS_TAB_UNCHOSEN_LABEL_SHARE = 0.72f

// The chosen Quick tab's fill, a navy lighter than the page: the snow name on it 11.0:1.
private const val CHRISTMAS_TAB_CHOSEN_FILL_SHARE = 0.10f

// Christmas's control looks: the festive values.
private val ChristmasControlValues = ControlValues(
    sliderDragFill = ChristmasColors.pressed,
    stepperBorder = BorderStroke(BaseSizes.hairlineBorder, ChristmasColors.cardBorder),
    switchTrack = ChristmasColors.control,
    chosenWeight = FontWeight.SemiBold,
    tileOverline = ChristmasColors.muted,
    tileBorder = BorderStroke(BaseSizes.hairlineBorder, ChristmasColors.cardBorder),
    tabUnchosenLabel = christmasNeutral(share = CHRISTMAS_TAB_UNCHOSEN_LABEL_SHARE),
    tabChosenFill = christmasNeutral(share = CHRISTMAS_TAB_CHOSEN_FILL_SHARE),
    readoutColor = ChristmasColors.sliderValue,
    readoutWeight = FontWeight.SemiBold,
)

// The one button knit: the teal favourite's, worn by every button, so the page buttons match the header. The navy knit's red seam
// read too dark on the header. The seam's depths and its 11 px tooth pitch are scaled to dp from a 91 x 72 px sample, where a
// 48 dp button is about 64 px tall.
private val ChristmasKnit = KnitLook(
    top = ChristmasPalette.teal,
    content = ChristmasPalette.snow,
    band = ChristmasPalette.beige,
    bandDepth = 4.dp,
    toothDepth = 3.dp,
    stitchGap = 2.dp,
    stitch = ChristmasPalette.gold,
    stitchWidth = 8.dp,
    stitchHeight = 5.dp,
    stitchLineWidth = 1.4.dp,
    edge = ChristmasPalette.snow.copy(alpha = 0.3f),
    edgeWidth = 1.5.dp,
)

// The favourites by position, each its own palette colour: pine, gold, teal and red. Each has its own jumper seam, each yarn at
// least 4:1 against both face colours but the end bands, which swap the end faces' colours: pine red and gold, gold pine and red
// (pine 5.0:1 on its top, 2.5:1 on its shaded lower end; red 4.5:1 and 2.25:1 there), teal beige and gold, red pine and gold.
private val ChristmasFavouriteKnits = listOf(
    ChristmasKnit.copy(top = ChristmasPalette.pine, band = ChristmasPalette.red, stitch = ChristmasPalette.gold),
    ChristmasKnit.copy(
        top = ChristmasPalette.gold,
        content = ChristmasPalette.navy,
        band = ChristmasPalette.pine,
        stitch = ChristmasPalette.red,
    ),
    ChristmasKnit,
    ChristmasKnit.copy(top = ChristmasPalette.red, band = ChristmasPalette.pine, stitch = ChristmasPalette.gold),
)

// The chosen button's frame flashes, then stays as a ring while chosen. Its flash glows over three times as far as
// the pads' flash ring and brighter, fading smoothly (two flat glow strokes read as steps),
// and the lasting ring stays near full opacity with a faint glow (a half-opacity ring lacked contrast).
// The chosen frame is snow round a header button and round a favourite: it shows on the
// teal header faces and on the red favourite. Its flash lasts longer than the pads' ring.
private val ChristmasChosenFrame = ChosenFrameStyle(
    width = 2.5.dp,
    glowReach = 20.dp,
    glowAlpha = 0.8f,
    settledAlpha = 0.9f,
    settledGlowAlpha = 0.4f,
    flashMs = 400,
    headerColor = ChristmasPalette.snow,
    favouriteColor = ChristmasPalette.snow,
)

private val ChristmasFrost = FrostLook(
    fillTop = ChristmasPalette.teal,
    flake = ChristmasPalette.snow,
    flakeAlphaMin = 0.12f,
    flakeAlphaMax = 0.32f,
    speck = ChristmasPalette.snow,
    speckAlphaMin = 0.2f,
    speckAlphaMax = 0.5f,
    speckRadiusMin = 0.6.dp,
    speckRadiusMax = 1.5.dp,
    flakeMin = 2.dp,
    flakeMax = 22.dp,
    starBelow = 7.dp,
    plateBelow = 13.dp,
    // Somewhat fewer flakes, evenly spread to the bar's end: about 23 on a 900 dp bar.
    flakeKeep = 0.16f,
    // Flakes from about a tenth of the track on: a typical slider's first one lands a little past the free share.
    emptyShare = 0.08f,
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
    anchor = ChristmasPalette.gold,
    anchorRadius = 2.6.dp,
    above = 16.dp,
    dimBulbAlpha = 0.45f,
    litGlowAlpha = 0.3f,
)

// Christmas's piano keys in the Christmas mock-up's colours; the lit face is that mock-up's accent, gold.
private val ChristmasPianoLook = PianoLook(
    whiteFace = ChristmasIce,
    cFace = Color(0xFFFFE9B0),
    blackFace = Color(0xFF0A1C28),
    edge = ChristmasPalette.navy,
    whiteLabel = ChristmasPalette.navy,
    blackLabel = ChristmasPalette.snow,
    lit = ChristmasPalette.gold,
    softestLit = PIANO_SOFTEST_LIT,
    edgeWidth = PianoEdgeWidth,
    labelInset = PianoLabelInset,
    corner = PianoCorner,
    gap = PianoGap,
    longestKey = PianoLongestKey,
)

// Christmas: the festive look on the dark base.
private val ChristmasPreset =
    ThemePreset(
        isDark = true,
        colors = ChristmasColors,
        controls = ChristmasControlValues,
        piano = ChristmasPianoLook,
        padStyle = ChristmasPadStyle,
        stage = ChristmasStage,
        padSkin = ChristmasPadSkin,
        hitEffect = ChristmasHitEffect,
        sliderGlow = FrostSliderGlow,
        knit = ChristmasKnit,
        favouriteKnits = ChristmasFavouriteKnits,
        chosenFrame = ChristmasChosenFrame,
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
internal fun themePresetFor(themeMode: ThemeMode): ThemePreset =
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
                preset.favouriteKnits,
                preset.chosenFrame,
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
        piano = preset.piano,
        motion = preset.motion,
        stage = preset.stage,
        padSkin = preset.padSkin,
        hitEffect = preset.hitEffect,
        icicles = preset.icicles,
        garland = preset.garland,
    )
}

// Pre-resolved table for built-in ThemeMode x WindowSizeClassBucket pairs: a lookup reads it, nothing is resolved per call.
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
internal fun themeValuesFor(sizeClass: WindowSizeClassBucket, themeMode: ThemeMode = ThemeMode.Dark): AppThemeValues =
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
internal fun AppTheme(
    sizeClass: WindowSizeClassBucket = WindowSizeClassBucket.Compact,
    themeMode: ThemeMode = ThemeMode.Dark,
    windowLook: WindowLook? = null,
    content: @Composable () -> Unit,
) {
    val theme = themeValuesFor(sizeClass, themeMode)
    val currentWindowLook by rememberUpdatedState(windowLook)
    // Applied in the composition's apply phase, so the first frame already has the theme's bars; again only on a change.
    DisposableEffect(theme.isDark, theme.colors.background) {
        currentWindowLook?.apply(theme.isDark, theme.colors.background)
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
                // The page surface under every screen, filling the window in the theme's background.
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) { content() }
            }
        }
    }
}

/**
 * Material's colour scheme with every slot the app's Material components read taken from an [AppColors] role, so no stock colour shows
 * in any theme; the error slots keep Material's (the app shows no error state).
 */
internal fun materialColorScheme(c: AppColors, isDark: Boolean): ColorScheme =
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
        background = c.background,
        onBackground = c.text,
        surface = c.background,
        onSurface = c.text,
        surfaceVariant = c.control,
        onSurfaceVariant = c.muted,
        surfaceTint = c.accent,
        inverseSurface = c.text,
        inverseOnSurface = c.background,
        outline = c.line,
        outlineVariant = c.cardBorder,
        scrim = c.scrim,
        surfaceBright = c.control,
        surfaceContainer = c.background,
        // The dialog's container (M3 DialogTokens.ContainerColor): on the background like every other screen.
        surfaceContainerHigh = c.background,
        surfaceContainerHighest = c.control,
        surfaceContainerLow = c.background,
        surfaceContainerLowest = c.background,
        surfaceDim = c.background,
    )

/** Read access to the theme values from composables. */
internal object AppTheme {
    val values: AppThemeValues
        @Composable @ReadOnlyComposable get() = LocalAppTheme.current
}
