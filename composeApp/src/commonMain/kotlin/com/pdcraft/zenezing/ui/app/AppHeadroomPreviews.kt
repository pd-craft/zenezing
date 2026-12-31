package com.pdcraft.zenezing.ui.app

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.window.core.layout.WindowSizeClass
import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.bank.layoutNotes
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.touch.PianoShown
import com.pdcraft.zenezing.domain.touch.pianoBlackShare
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.services.state.api.ShownPiano
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.shownPadNotes
import com.pdcraft.zenezing.ui.fx.FxList
import com.pdcraft.zenezing.ui.instrument.BankPickerOverlay
import com.pdcraft.zenezing.ui.instrument.DEFAULT_VOLUME_RANGE
import com.pdcraft.zenezing.ui.instrument.FULL_VELOCITY_RANGE
import com.pdcraft.zenezing.ui.instrument.InstrumentHeader
import com.pdcraft.zenezing.ui.instrument.NO_GESTURE
import com.pdcraft.zenezing.ui.instrument.NoGestures
import com.pdcraft.zenezing.ui.instrument.PianoCanvas
import com.pdcraft.zenezing.ui.instrument.bankName
import com.pdcraft.zenezing.ui.instrument.PadCanvas
import com.pdcraft.zenezing.ui.instrument.PadDownListener
import com.pdcraft.zenezing.ui.instrument.PadLayoutPickerOverlay
import com.pdcraft.zenezing.ui.instrument.FavouritesRow
import com.pdcraft.zenezing.ui.theme.AppTheme
import com.pdcraft.zenezing.ui.theme.WindowSizeClassBucket
import com.pdcraft.zenezing.ui.theme.atHeadroom

private val PREVIEW_NO_OP_PAD = PadDownListener { _, _, _, _, _, _ -> false }

/** What a preview shows below the header: pads in the arrangement it names, or the piano's keys, whose arrangement follows from them. */
private sealed interface PreviewedInstrument {
    data class Pads(val arrangement: ScreenArrangement) : PreviewedInstrument

    data class Keys(val piano: ShownPiano.Keys) : PreviewedInstrument
}

/** The metrics of a flat window of [width] × [height]. */
private fun flatWindow(sizeClass: WindowSizeClassBucket, width: Dp, height: Dp): AdaptiveWindowMetrics =
    AdaptiveWindowMetrics(
        widthBucket = sizeClass,
        compactHeight = height.value < WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND,
        widthDp = width.value,
        heightDp = height.value,
        isTabletop = false,
    )

@Suppress("LongMethod") // Preview wiring every AppScaffold slot at the text headroom (`TextHeadroom.kt`).
@Composable
private fun HeadroomScaffoldPreview(
    sizeClass: WindowSizeClassBucket,
    instrument: PreviewedInstrument,
    view: PlayView,
    pickerOpen: Boolean = false,
    padLayoutOpen: Boolean = false,
) {
    val state = State.initial(ParameterCatalogue.rows)
    val piano =
        when (instrument) {
            is PreviewedInstrument.Pads -> ShownPiano.None
            is PreviewedInstrument.Keys -> instrument.piano
        }
    val form = playForm(piano, state.settings.pianoView, sizeClass)
    val stripFavourites = form.favourites == FavouritesPlace.Strip
    val padLayout = if (piano is ShownPiano.Keys) PadLayoutMode.Piano else state.settings.padLayout
    val currentBank = FIRST_BANK
    val currentBankName = bankName(currentBank)
    val factoryLibrary = FactoryPresets.defaultLibrary()
    val favouritesRow: @Composable (columns: Int, modifier: Modifier) -> Unit = { columns, rowModifier ->
        FavouritesRow(
            pinnedPresets = factoryLibrary.pinnedPresets(),
            activeId = factoryLibrary.activeId,
            onSelect = {},
            uiLog = null,
            columns = columns,
            loading = false,
            compact = stripFavourites,
            modifier = rowModifier,
            shown = ::atHeadroom,
        )
    }
    AppTheme(sizeClass = sizeClass) {
        BoxWithConstraints {
            AppScaffold(
                arrangement =
                    when (instrument) {
                        is PreviewedInstrument.Pads -> instrument.arrangement
                        is PreviewedInstrument.Keys ->
                            themedArrangement(flatWindow(sizeClass, maxWidth, maxHeight), piano, view, ownFavouritesRow = !stripFavourites)
                    },
                safeWidth = maxWidth,
                safeHeight = maxHeight,
                viewOpen = view != PlayView.Stage,
                instrumentScale = instrumentScale(view),
                header = {
                    InstrumentHeader(
                        view = view,
                        showQuick = true,
                        showPro = true,
                        padTiling = padLayout.tiling,
                        padLayoutOpen = padLayoutOpen,
                        settingsOpen = false,
                        onShowView = {},
                        onTogglePadLayout = {},
                        onToggleSettings = {},
                        loadingInHeader = false,
                        uiLog = null,
                        shown = ::atHeadroom,
                        favourites = {
                            if (stripFavourites) {
                                val pinnedCount = factoryLibrary.pinnedPresets().size.toFloat()
                                favouritesRow(PresetLibrary.MAX_PINNED_PRESETS, Modifier.weight(pinnedCount))
                            }
                        },
                        form = form.header,
                    )
                },
                viewArea = {
                    if (view != PlayView.Stage) {
                        FxList(
                            state = state,
                            dispatch = {},
                            view = view,
                            shown = ::atHeadroom,
                            currentBankName = currentBankName,
                            onOpenInstrument = {},
                            uiLog = null,
                            quickLayout = form.quick,
                        )
                    }
                },
                favourites = if (stripFavourites) null else { columns -> favouritesRow(columns, Modifier) },
                instrument = {
                    when (piano) {
                        ShownPiano.None ->
                            PadCanvas(
                                onPadDown = PREVIEW_NO_OP_PAD,
                                traceFlash = null,
                                uiLog = null,
                                mode = state.settings.padLayout,
                                padNotes = shownPadNotes(state),
                                showNoteLabels = state.settings.showNoteLabels,
                                sparkles = state.settings.sparkles,
                            )
                        is ShownPiano.Keys ->
                            PianoCanvas(
                                onPadDown = PREVIEW_NO_OP_PAD,
                                traceFlash = null,
                                uiLog = null,
                                shown = piano.shown,
                                blackShare = pianoBlackShare(piano.shown, piano.viewOpen),
                                padNotes = layoutNotes(PadLayoutMode.Piano),
                                showNoteLabels = state.settings.showNoteLabels,
                                velocityRange = FULL_VELOCITY_RANGE,
                                volumeRange = DEFAULT_VOLUME_RANGE,
                                gestures = NoGestures,
                                gesture = NO_GESTURE,
                                gestureSpan = GestureSpan.DEFAULT,
                                animationRate = AnimationRate.DEFAULT,
                                slideEffect = SlideEffect.DEFAULT,
                                modifier = Modifier.fillMaxSize(),
                            )
                    }
                },
                overlay = {
                    if (pickerOpen) {
                        BankPickerOverlay(
                            currentBank = currentBank,
                            anchorOffset = IntOffset.Zero,
                            onPick = {},
                            onDismiss = {},
                            uiLog = null,
                            shown = ::atHeadroom,
                        )
                    }
                    if (padLayoutOpen) {
                        PadLayoutPickerOverlay(
                            showNoteLabels = state.settings.showNoteLabels,
                            anchorOffset = IntOffset.Zero,
                            layouts = {
                                PadLayoutChoices(
                                    current = state.settings.padLayout,
                                    uiLog = null,
                                    onPick = {},
                                    shown = ::atHeadroom,
                                )
                            },
                            onShowNoteLabels = {},
                            onDismiss = {},
                            uiLog = null,
                            shown = ::atHeadroom,
                        )
                    }
                },
            )
        }
    }
}

/** Narrowest phone portrait (360 × 640 dp) with full-screen FX fallback at the text headroom (`TextHeadroom.kt`). */
@Preview(widthDp = 360, heightDp = 640)
@Composable
private fun NarrowPhoneFullScreenFxHeadroomPreview() {
    HeadroomScaffoldPreview(
        sizeClass = WindowSizeClassBucket.Compact,
        instrument = PreviewedInstrument.Pads(ScreenArrangement.PhonePortraitFullScreenFx),
        view = PlayView.Quick,
    )
}

/** Narrowest phone portrait (360 × 800 dp) with inline FX panel above the grid at the text headroom (`TextHeadroom.kt`). */
@Preview(widthDp = 360, heightDp = 800)
@Composable
private fun NarrowPhoneInlineFxHeadroomPreview() {
    HeadroomScaffoldPreview(
        sizeClass = WindowSizeClassBucket.Compact,
        instrument = PreviewedInstrument.Pads(ScreenArrangement.PhonePortrait),
        view = PlayView.Quick,
    )
}

/** Compact phone portrait with open bank picker at the text headroom (`TextHeadroom.kt`). */
@Preview(widthDp = 360, heightDp = 800)
@Composable
private fun NarrowPhoneBankPickerHeadroomPreview() {
    HeadroomScaffoldPreview(
        sizeClass = WindowSizeClassBucket.Compact,
        instrument = PreviewedInstrument.Pads(ScreenArrangement.PhonePortrait),
        view = PlayView.Stage,
        pickerOpen = true,
    )
}

/** Compact phone portrait with open pad layout picker at the text headroom (`TextHeadroom.kt`). */
@Preview(widthDp = 360, heightDp = 800)
@Composable
private fun NarrowPhonePadLayoutPickerHeadroomPreview() {
    HeadroomScaffoldPreview(
        sizeClass = WindowSizeClassBucket.Compact,
        instrument = PreviewedInstrument.Pads(ScreenArrangement.PhonePortrait),
        view = PlayView.Stage,
        padLayoutOpen = true,
    )
}

/** Phone landscape (compact height) at the text headroom (`TextHeadroom.kt`). */
@Preview(widthDp = 800, heightDp = 360)
@Composable
private fun PhoneLandscapeHeadroomPreview() {
    HeadroomScaffoldPreview(
        sizeClass = WindowSizeClassBucket.Medium,
        instrument = PreviewedInstrument.Pads(ScreenArrangement.PhoneLandscape),
        view = PlayView.Quick,
    )
}

/** Medium width portrait (tablet / unfolded) at the text headroom (`TextHeadroom.kt`). */
@Preview(widthDp = 700, heightDp = 960)
@Composable
private fun MediumPortraitHeadroomPreview() {
    HeadroomScaffoldPreview(
        sizeClass = WindowSizeClassBucket.Medium,
        instrument = PreviewedInstrument.Pads(ScreenArrangement.LargePortrait),
        view = PlayView.Quick,
    )
}

/** Expanded width landscape (tablet) at the text headroom (`TextHeadroom.kt`). */
@Preview(widthDp = 1280, heightDp = 800)
@Composable
private fun ExpandedLandscapeHeadroomPreview() {
    HeadroomScaffoldPreview(
        sizeClass = WindowSizeClassBucket.Expanded,
        instrument = PreviewedInstrument.Pads(ScreenArrangement.ExpandedLandscape),
        view = PlayView.Quick,
    )
}

/** Phone landscape (the Pixel 7's 814 × 383 dp): the piano's keys, the favourites in the strip, Quick open; text headroom. */
@Preview(widthDp = 814, heightDp = 383)
@Composable
private fun PianoHeadroomPreview() {
    HeadroomScaffoldPreview(
        sizeClass = WindowSizeClassBucket.Medium,
        instrument = PreviewedInstrument.Keys(ShownPiano.Keys(PianoShown.Wide, viewOpen = true)),
        view = PlayView.Quick,
    )
}
