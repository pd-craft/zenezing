package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.pdcraft.zenezing.domain.presets.PresetDocument
import com.pdcraft.zenezing.domain.presets.PresetId
import com.pdcraft.zenezing.domain.touch.PadTiling
import com.pdcraft.zenezing.domain.touch.PianoView
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.services.state.api.isBankLoading
import com.pdcraft.zenezing.ui.components.ButtonStyle
import com.pdcraft.zenezing.ui.components.GearIcon
import com.pdcraft.zenezing.ui.components.GlyphIcon
import com.pdcraft.zenezing.ui.components.LoadingSpinner
import com.pdcraft.zenezing.ui.components.PageActionButton
import com.pdcraft.zenezing.ui.components.PianoDenseIcon
import com.pdcraft.zenezing.ui.components.PianoTwoRowsIcon
import com.pdcraft.zenezing.ui.components.PianoWideIcon
import com.pdcraft.zenezing.ui.markers.UiLineWriter
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.bank_loading
import com.pdcraft.zenezing.ui.resources.instrument_pads_button
import com.pdcraft.zenezing.ui.resources.instrument_settings_button
import com.pdcraft.zenezing.ui.resources.piano_view_desc
import com.pdcraft.zenezing.ui.resources.piano_view_dense
import com.pdcraft.zenezing.ui.resources.piano_view_two_rows
import com.pdcraft.zenezing.ui.resources.piano_view_wide
import com.pdcraft.zenezing.ui.resources.view_pro
import com.pdcraft.zenezing.ui.resources.view_quick
import com.pdcraft.zenezing.ui.resources.view_stage
import com.pdcraft.zenezing.ui.resources.view_stage_after_logo
import com.pdcraft.zenezing.ui.resources.view_switch_desc
import com.pdcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Play header row: the view switch (Stage, then Quick and Pro when the Settings switches show them; the switch is hidden when only
 * Stage is left), the [favourites] slot, the piano view button when [form] has one (the glyph of its view; a tap goes to the next
 * view), the pad layout button (its caption from [padLayoutCaptionShown] of this row's own width, else its glyph), and the Settings
 * gear, and after it the bank spinner while [loadingInHeader] (no favourite plays). On the piano's strip ([form] is a [HeaderForm.Strip],
 * a drum kit's too) the pad layout button is always its glyph, the buttons take [ButtonStyle.Strip], and the view buttons and the
 * favourites, one share each (the favourites' share is the caller's weight), share the width the glyphs leave. Reads no store.
 */
@Suppress("LongParameterList", "LongMethod") // Flat header slot parameters; one row of the view switch and two buttons.
@Composable
internal fun InstrumentHeader(
    view: PlayView,
    showQuick: Boolean,
    showPro: Boolean,
    padTiling: PadTiling,
    padLayoutOpen: Boolean,
    settingsOpen: Boolean,
    onShowView: (PlayView) -> Unit,
    onTogglePadLayout: () -> Unit,
    onToggleSettings: () -> Unit,
    loadingInHeader: Boolean,
    uiLog: UiLog?,
    form: HeaderForm,
    modifier: Modifier = Modifier,
    favourites: @Composable RowScope.() -> Unit = {},
    onShowPianoView: (PianoView) -> Unit = {},
    shown: (String) -> String = { it },
) {
    val theme = AppTheme.values
    val uiWriter = rememberUiLineWriter(uiLog)
    val viewSwitchDesc = shown(stringResource(Res.string.view_switch_desc))
    val strip = form is HeaderForm.Strip
    // No view button on a row of pads, nor on a drum kit's strip.
    val viewButton = (form as? HeaderForm.Strip)?.viewButton ?: PianoViewButton.None
    val buttonStyle = if (strip) ButtonStyle.Strip else ButtonStyle.Header
    // One share per view button (Stage is always one), so the view buttons and the favourites are equally wide on the piano's strip.
    val viewShares = 1f + (if (showQuick) 1f else 0f) + (if (showPro) 1f else 0f)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // The caption rule reads this row's own width; the piano strip shows glyphs only.
        val captioned = !strip && padLayoutCaptionShown(maxWidth.value)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = theme.spacing.small, vertical = theme.spacing.small),
            horizontalArrangement = Arrangement.spacedBy(theme.sizes.targetGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showQuick || showPro) {
                Row(
                    modifier =
                        Modifier
                            .weight(viewShares)
                            .selectableGroup()
                            .semantics { contentDescription = viewSwitchDesc },
                    horizontalArrangement = Arrangement.spacedBy(theme.sizes.targetGap),
                ) {
                    ViewSegment(
                        text = shown(stringResource(Res.string.view_stage)),
                        selected = view == PlayView.Stage,
                        onClick = { onShowView(PlayView.Stage) },
                        uiWriter = uiWriter,
                        tag = "viewStage",
                        style = buttonStyle,
                        textAfterLogo = shown(stringResource(Res.string.view_stage_after_logo)),
                    )
                    if (showQuick) {
                        ViewSegment(
                            text = shown(stringResource(Res.string.view_quick)),
                            selected = view == PlayView.Quick,
                            onClick = { onShowView(PlayView.Quick) },
                            uiWriter = uiWriter,
                            tag = "viewQuick",
                            style = buttonStyle,
                        )
                    }
                    if (showPro) {
                        ViewSegment(
                            text = shown(stringResource(Res.string.view_pro)),
                            selected = view == PlayView.Pro,
                            onClick = { onShowView(PlayView.Pro) },
                            uiWriter = uiWriter,
                            tag = "viewPro",
                            style = buttonStyle,
                        )
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            favourites()
            if (viewButton is PianoViewButton.Shown) {
                val pianoView = viewButton.view
                val pianoViewDesc = shown(stringResource(Res.string.piano_view_desc, stringResource(pianoViewName(pianoView))))
                PageActionButton(
                    text = "",
                    onClick = { onShowPianoView(pianoView.next()) },
                    style = buttonStyle,
                    leading = { GlyphIcon(pianoViewIcon(pianoView)) },
                    contentDescription = pianoViewDesc,
                    modifier = Modifier.uiTarget(uiWriter, "pianoViewButton"),
                )
            }
            val padLayoutName = shown(stringResource(Res.string.instrument_pads_button))
            PageActionButton(
                text = if (captioned) padLayoutName else "",
                onClick = onTogglePadLayout,
                style = buttonStyle,
                selected = padLayoutOpen,
                leading = { PadLayoutGlyph(padTiling) },
                contentDescription = if (captioned) null else padLayoutName,
                modifier = Modifier.uiTarget(uiWriter, "padLayoutButton"),
            )
            PageActionButton(
                text = "",
                onClick = onToggleSettings,
                style = buttonStyle,
                selected = settingsOpen,
                leading = { GlyphIcon(GearIcon) },
                contentDescription = shown(stringResource(Res.string.instrument_settings_button)),
                modifier = Modifier.uiTarget(uiWriter, "settingsButton"),
            )
            if (loadingInHeader) LoadingSpinner(description = shown(stringResource(Res.string.bank_loading)))
        }
    }
}

/**
 * One view segment of the header's view switch: its [text] (with [textAfterLogo] the logo is its first letter), chosen look when
 * [selected], its [style] (the header's or the piano strip's), and its trace target [tag].
 */
@Suppress("LongParameterList") // Flat segment parameters, passed on to the button.
@Composable
private fun RowScope.ViewSegment(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    uiWriter: UiLineWriter?,
    tag: String,
    style: ButtonStyle,
    textAfterLogo: String? = null,
) {
    PageActionButton(
        text = text,
        onClick = onClick,
        style = style,
        selected = selected,
        modifier = Modifier.weight(1f).uiTarget(uiWriter, tag),
        textAfterLogo = textAfterLogo,
    )
}

/** The bank spinner sits in the header when the playing Sound is none of the pinned favourites (or none is pinned); else on its button. */
internal fun bankSpinnerInHeader(pinned: List<PresetDocument>, activeId: PresetId?, bank: BankState): Boolean =
    isBankLoading(bank) && pinned.none { it.id == activeId }

/** The glyph of the piano view [view] on its button: the keys in one row, narrow keys, or two rows. */
private fun pianoViewIcon(view: PianoView): ImageVector =
    when (view) {
        PianoView.Wide -> PianoWideIcon
        PianoView.Dense -> PianoDenseIcon
        PianoView.TwoRows -> PianoTwoRowsIcon
    }

/** The name of the piano view [view], read out for its button. */
private fun pianoViewName(view: PianoView): StringResource =
    when (view) {
        PianoView.Wide -> Res.string.piano_view_wide
        PianoView.Dense -> Res.string.piano_view_dense
        PianoView.TwoRows -> Res.string.piano_view_two_rows
    }
