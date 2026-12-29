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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.pdcraft.zenezing.domain.presets.PresetDocument
import com.pdcraft.zenezing.domain.presets.PresetId
import com.pdcraft.zenezing.domain.touch.PadTiling
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.PlayView
import com.pdcraft.zenezing.services.state.api.isBankLoading
import com.pdcraft.zenezing.ui.components.ButtonStyle
import com.pdcraft.zenezing.ui.components.GearIcon
import com.pdcraft.zenezing.ui.components.GlyphIcon
import com.pdcraft.zenezing.ui.components.LoadingSpinner
import com.pdcraft.zenezing.ui.components.PageActionButton
import com.pdcraft.zenezing.ui.markers.UiLineWriter
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.bank_loading
import com.pdcraft.zenezing.ui.resources.instrument_pads_button
import com.pdcraft.zenezing.ui.resources.instrument_settings_button
import com.pdcraft.zenezing.ui.resources.view_pro
import com.pdcraft.zenezing.ui.resources.view_quick
import com.pdcraft.zenezing.ui.resources.view_stage
import com.pdcraft.zenezing.ui.resources.view_stage_after_logo
import com.pdcraft.zenezing.ui.resources.view_switch_desc
import com.pdcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The Play header row: the view switch (Stage, then Quick and Pro when the Settings switches show them; the switch is hidden when only
 * Stage is left), the pad layout button (its caption from [padLayoutCaptionShown] of this row's own width, else its glyph), and the
 * Settings gear, and after it the bank spinner while [loadingInHeader] (no favourite plays). Reads no store.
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
    modifier: Modifier = Modifier,
    shown: (String) -> String = { it },
) {
    val theme = AppTheme.values
    val uiWriter = rememberUiLineWriter(uiLog)
    val viewSwitchDesc = shown(stringResource(Res.string.view_switch_desc))
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // The caption rule reads this row's own width: a header of 400 dp and more shows the caption.
        val captioned = padLayoutCaptionShown(maxWidth.value)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = theme.spacing.small, vertical = theme.spacing.small),
            horizontalArrangement = Arrangement.spacedBy(theme.sizes.targetGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showQuick || showPro) {
                Row(
                    modifier =
                        Modifier
                            .weight(1f)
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
                        textAfterLogo = shown(stringResource(Res.string.view_stage_after_logo)),
                    )
                    if (showQuick) {
                        ViewSegment(
                            text = shown(stringResource(Res.string.view_quick)),
                            selected = view == PlayView.Quick,
                            onClick = { onShowView(PlayView.Quick) },
                            uiWriter = uiWriter,
                            tag = "viewQuick",
                        )
                    }
                    if (showPro) {
                        ViewSegment(
                            text = shown(stringResource(Res.string.view_pro)),
                            selected = view == PlayView.Pro,
                            onClick = { onShowView(PlayView.Pro) },
                            uiWriter = uiWriter,
                            tag = "viewPro",
                        )
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            val padLayoutName = shown(stringResource(Res.string.instrument_pads_button))
            PageActionButton(
                text = if (captioned) padLayoutName else "",
                onClick = onTogglePadLayout,
                style = ButtonStyle.Header,
                selected = padLayoutOpen,
                leading = { PadLayoutGlyph(padTiling) },
                contentDescription = if (captioned) null else padLayoutName,
                modifier = Modifier.uiTarget(uiWriter, "padLayoutButton"),
            )
            PageActionButton(
                text = "",
                onClick = onToggleSettings,
                style = ButtonStyle.Header,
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
 * [selected], and its trace target [tag].
 */
@Suppress("LongParameterList") // Flat segment parameters, passed on to the button.
@Composable
private fun RowScope.ViewSegment(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    uiWriter: UiLineWriter?,
    tag: String,
    textAfterLogo: String? = null,
) {
    PageActionButton(
        text = text,
        onClick = onClick,
        style = ButtonStyle.Header,
        selected = selected,
        modifier = Modifier.weight(1f).uiTarget(uiWriter, tag),
        textAfterLogo = textAfterLogo,
    )
}

/** The bank spinner sits in the header when the playing Sound is none of the pinned favourites (or none is pinned); else on its button. */
internal fun bankSpinnerInHeader(pinned: List<PresetDocument>, activeId: PresetId?, bank: BankState): Boolean =
    isBankLoading(bank) && pinned.none { it.id == activeId }
