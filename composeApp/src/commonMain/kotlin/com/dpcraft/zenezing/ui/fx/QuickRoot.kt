package com.dpcraft.zenezing.ui.fx

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.dpcraft.zenezing.domain.catalogue.EffectChip
import com.dpcraft.zenezing.domain.catalogue.FxCardId
import com.dpcraft.zenezing.domain.catalogue.ParameterId
import com.dpcraft.zenezing.domain.catalogue.ParameterRow
import com.dpcraft.zenezing.domain.pitch.PitchState
import com.dpcraft.zenezing.services.state.api.Action
import com.dpcraft.zenezing.services.state.api.FxCardState
import com.dpcraft.zenezing.ui.components.AppText
import com.dpcraft.zenezing.ui.components.CardShell
import com.dpcraft.zenezing.ui.components.PageActionButton
import com.dpcraft.zenezing.ui.components.TabChip
import com.dpcraft.zenezing.ui.components.TextRole
import com.dpcraft.zenezing.ui.components.hairlineFrame
import com.dpcraft.zenezing.ui.components.verticalScrollbar
import com.dpcraft.zenezing.ui.markers.UiLog
import com.dpcraft.zenezing.ui.markers.rememberUiLineWriter
import com.dpcraft.zenezing.ui.markers.uiTarget
import com.dpcraft.zenezing.ui.resources.Res
import com.dpcraft.zenezing.ui.resources.fx_empty_tabs_prompt
import com.dpcraft.zenezing.ui.resources.fx_live_state
import com.dpcraft.zenezing.ui.resources.fx_open_list_button
import com.dpcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

private const val MAX_TAB_ROWS = 2

/** The Quick view: the visible cards as wrapping tabs, the selected card open below. */
@OptIn(ExperimentalLayoutApi::class)
@Suppress("LongParameterList", "LongMethod") // Tab strip + bordered open card content view.
@Composable
internal fun QuickRoot(
    visibleCards: List<FxCardState>,
    activeTab: FxCardId?,
    onSelectTab: (FxCardId) -> Unit,
    onOpenPro: () -> Unit,
    rows: List<ParameterRow>,
    valueOf: (ParameterId) -> Float,
    outputOf: (ParameterId) -> Float,
    pitch: PitchState,
    dispatch: (Action) -> Unit,
    onApplyChip: (EffectChip) -> Unit,
    glyphs: NumberGlyphs,
    shown: (String) -> String,
    uiLog: UiLog?,
) {
    val theme = AppTheme.values
    val uiWriter = rememberUiLineWriter(uiLog)
    val tabScrollState = rememberScrollState()
    val cardScrollState = rememberScrollState()
    val tabStripMaxHeight = theme.sizes.touchTarget * MAX_TAB_ROWS
    val liveState = shown(stringResource(Res.string.fx_live_state))

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = theme.spacing.small, vertical = theme.spacing.labelGap),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(theme.spacing.small),
        ) {
            FlowRow(
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(max = tabStripMaxHeight)
                        .hairlineFrame()
                        .verticalScrollbar(tabScrollState)
                        .verticalScroll(tabScrollState),
                horizontalArrangement = Arrangement.Start,
                verticalArrangement = Arrangement.Top,
            ) {
                for (card in visibleCards) {
                    val isSelected = card.id == activeTab
                    TabChip(
                        title = shown(keyedText(cardTitleKey(card.id))),
                        selected = isSelected,
                        on = card.on,
                        sounding = card.sounding,
                        soundingDescription = liveState,
                        onSelect = { onSelectTab(card.id) },
                        modifier = Modifier.uiTarget(uiWriter, "fxTab.${card.id.key}"),
                    )
                }
            }
        }

        val activeCard = visibleCards.firstOrNull { it.id == activeTab }
        if (activeCard == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(theme.spacing.medium),
                verticalArrangement = Arrangement.spacedBy(theme.spacing.small, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppText(shown(stringResource(Res.string.fx_empty_tabs_prompt)), TextRole.Body)
                PageActionButton(
                    text = shown(stringResource(Res.string.fx_open_list_button)),
                    onClick = onOpenPro,
                )
            }
        } else {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScrollbar(cardScrollState)
                    .verticalScroll(cardScrollState),
            ) {
                CardShell(
                    title = shown(keyedText(cardTitleKey(activeCard.id))),
                    sounding = activeCard.sounding,
                    soundingDescription = liveState,
                    on = activeCard.on,
                    onToggleOn = onToggleOnOf(activeCard, dispatch),
                ) {
                    FxCardBody(
                        card = activeCard,
                        rows = rows,
                        valueOf = valueOf,
                        outputOf = outputOf,
                        pitch = pitch,
                        dispatch = dispatch,
                        onApplyChip = onApplyChip,
                        glyphs = glyphs,
                        shown = shown,
                        uiLog = uiLog,
                    )
                }
            }
        }
    }
}
