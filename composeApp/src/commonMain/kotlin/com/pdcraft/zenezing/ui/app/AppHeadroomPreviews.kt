package com.pdcraft.zenezing.ui.app

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import com.pdcraft.zenezing.domain.bank.FIRST_BANK
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.shownPadNotes
import com.pdcraft.zenezing.ui.fx.FxList
import com.pdcraft.zenezing.ui.instrument.BankPickerOverlay
import com.pdcraft.zenezing.ui.instrument.InstrumentHeader
import com.pdcraft.zenezing.ui.instrument.bankName
import com.pdcraft.zenezing.ui.instrument.PadCanvas
import com.pdcraft.zenezing.ui.instrument.PadDownListener
import com.pdcraft.zenezing.ui.instrument.PadLayoutPickerOverlay
import com.pdcraft.zenezing.ui.instrument.FavouritesRow
import com.pdcraft.zenezing.ui.theme.AppTheme
import com.pdcraft.zenezing.ui.theme.WindowSizeClassBucket
import com.pdcraft.zenezing.ui.theme.atHeadroom

private val PREVIEW_NO_OP_PAD = PadDownListener { _, _, _, _, _, _ -> false }

@Suppress("LongMethod") // Preview wiring every AppScaffold slot at the text headroom (`TextHeadroom.kt`).
@Composable
private fun HeadroomScaffoldPreview(
    sizeClass: WindowSizeClassBucket,
    arrangement: ScreenArrangement,
    view: PlayView,
    pickerOpen: Boolean = false,
    padLayoutOpen: Boolean = false,
) {
    val state = State.initial(ParameterCatalogue.rows)
    val currentBank = FIRST_BANK
    val currentBankName = bankName(currentBank)
    val factoryLibrary = FactoryPresets.defaultLibrary()
    AppTheme(sizeClass = sizeClass) {
        BoxWithConstraints {
            AppScaffold(
                arrangement = arrangement,
                safeWidth = maxWidth,
                safeHeight = maxHeight,
                viewOpen = view != PlayView.Stage,
                instrumentScale = instrumentScale(view),
                header = {
                    InstrumentHeader(
                        view = view,
                        showQuick = true,
                        showPro = true,
                        padTiling = state.settings.padLayout.tiling,
                        padLayoutOpen = padLayoutOpen,
                        settingsOpen = false,
                        onShowView = {},
                        onTogglePadLayout = {},
                        onToggleSettings = {},
                        loadingInHeader = false,
                        uiLog = null,
                        shown = ::atHeadroom,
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
                        )
                    }
                },
                favourites = { columns ->
                    FavouritesRow(
                        pinnedPresets = factoryLibrary.pinnedPresets(),
                        activeId = factoryLibrary.activeId,
                        onSelect = {},
                        uiLog = null,
                        columns = columns,
                        loading = false,
                        shown = ::atHeadroom,
                    )
                },
                instrument = {
                    PadCanvas(
                        onPadDown = PREVIEW_NO_OP_PAD,
                        traceFlash = null,
                        uiLog = null,
                        mode = state.settings.padLayout,
                        padNotes = shownPadNotes(state),
                        showNoteLabels = state.settings.showNoteLabels,
                        sparkles = state.settings.sparkles,
                    )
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
        arrangement = ScreenArrangement.PhonePortraitFullScreenFx,
        view = PlayView.Quick,
    )
}

/** Narrowest phone portrait (360 × 800 dp) with inline FX panel above the grid at the text headroom (`TextHeadroom.kt`). */
@Preview(widthDp = 360, heightDp = 800)
@Composable
private fun NarrowPhoneInlineFxHeadroomPreview() {
    HeadroomScaffoldPreview(
        sizeClass = WindowSizeClassBucket.Compact,
        arrangement = ScreenArrangement.PhonePortrait,
        view = PlayView.Quick,
    )
}

/** Compact phone portrait with open bank picker at the text headroom (`TextHeadroom.kt`). */
@Preview(widthDp = 360, heightDp = 800)
@Composable
private fun NarrowPhoneBankPickerHeadroomPreview() {
    HeadroomScaffoldPreview(
        sizeClass = WindowSizeClassBucket.Compact,
        arrangement = ScreenArrangement.PhonePortrait,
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
        arrangement = ScreenArrangement.PhonePortrait,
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
        arrangement = ScreenArrangement.PhoneLandscape,
        view = PlayView.Quick,
    )
}

/** Medium width portrait (tablet / unfolded) at the text headroom (`TextHeadroom.kt`). */
@Preview(widthDp = 700, heightDp = 960)
@Composable
private fun MediumPortraitHeadroomPreview() {
    HeadroomScaffoldPreview(
        sizeClass = WindowSizeClassBucket.Medium,
        arrangement = ScreenArrangement.LargePortrait,
        view = PlayView.Quick,
    )
}

/** Expanded width landscape (tablet) at the text headroom (`TextHeadroom.kt`). */
@Preview(widthDp = 1280, heightDp = 800)
@Composable
private fun ExpandedLandscapeHeadroomPreview() {
    HeadroomScaffoldPreview(
        sizeClass = WindowSizeClassBucket.Expanded,
        arrangement = ScreenArrangement.ExpandedLandscape,
        view = PlayView.Quick,
    )
}
