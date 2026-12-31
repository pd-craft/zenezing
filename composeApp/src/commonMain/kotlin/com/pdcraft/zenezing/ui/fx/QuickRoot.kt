package com.pdcraft.zenezing.ui.fx

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.domain.catalogue.EffectChip
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.FxCardState
import com.pdcraft.zenezing.ui.components.AppText
import com.pdcraft.zenezing.ui.components.CardShell
import com.pdcraft.zenezing.ui.components.PageActionButton
import com.pdcraft.zenezing.ui.components.TabChip
import com.pdcraft.zenezing.ui.components.TextRole
import com.pdcraft.zenezing.ui.components.hairlineFrame
import com.pdcraft.zenezing.ui.components.verticalScrollbar
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.fx_empty_tabs_prompt
import com.pdcraft.zenezing.ui.resources.fx_live_state
import com.pdcraft.zenezing.ui.resources.fx_open_list_button
import com.pdcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

private const val MAX_TAB_ROWS = 2
// The piano's view area is short and wide: its tabs stand at the left in two columns, a third of the width; the open card takes the rest.
private const val PIANO_TABS_WEIGHT = 1f
private const val PIANO_CARD_WEIGHT = 2f
// The tab strip's own columns on the piano, not the open card's CardColumns.
private const val TAB_COLUMNS = 2

/** The Quick view: the visible items as wrapping tabs, the selected one open below ([headBody] draws a head item's body). */
@OptIn(ExperimentalLayoutApi::class)
@Suppress("LongParameterList", "LongMethod") // Tab strip + bordered open card content view.
@Composable
internal fun QuickRoot(
    visibleCards: List<FxCardState>,
    activeTab: FxCardId?,
    onSelectTab: (FxCardId) -> Unit,
    onOpenPro: () -> Unit,
    headBody: @Composable (FxCardId, CardColumns) -> Unit,
    rows: List<ParameterRow>,
    valueOf: (ParameterId) -> Float,
    outputOf: (ParameterId) -> Float,
    soundingOf: (FxCardId) -> Boolean,
    pitch: PitchState,
    dispatch: (Action) -> Unit,
    onApplyChip: (EffectChip) -> Unit,
    glyphs: NumberGlyphs,
    shown: (String) -> String,
    uiLog: UiLog?,
    layout: QuickLayout,
) {
    val theme = AppTheme.values
    val columns = layout.cardColumns
    val uiWriter = rememberUiLineWriter(uiLog)
    val tabScrollState = rememberScrollState()
    val cardScrollState = rememberScrollState()
    val tabStripMaxHeight = theme.sizes.touchTarget * MAX_TAB_ROWS
    val liveState = shown(stringResource(Res.string.fx_live_state))
    val tab: @Composable (FxCardState, Modifier) -> Unit = { card, tabModifier ->
        TabChip(
            title = shown(keyedText(cardTitleKey(card.id))),
            selected = card.id == activeTab,
            on = card.on,
            sounding = rememberSounding(card.id, soundingOf),
            soundingDescription = liveState,
            onSelect = { onSelectTab(card.id) },
            modifier = Modifier.uiTarget(uiWriter, "fxTab.${card.id.key}").then(tabModifier),
        )
    }

    // The tabs: one wrapping row, or on the piano columns down the left side; either scrolls.
    val tabs: @Composable (Modifier) -> Unit = { stripModifier ->
        FlowRow(
            modifier = stripModifier.hairlineFrame().verticalScrollbar(tabScrollState).verticalScroll(tabScrollState),
            horizontalArrangement = Arrangement.Start,
            verticalArrangement = Arrangement.Top,
        ) {
            if (layout == QuickLayout.TabsBeside) {
                for (line in visibleCards.chunked(TAB_COLUMNS)) EvenLine(line, TAB_COLUMNS, tab)
            } else {
                for (card in visibleCards) tab(card, Modifier)
            }
        }
    }

    // The open card with its body, or the prompt to open the list when no tab is open; the card scrolls.
    val openCard: @Composable (Modifier) -> Unit = { cardModifier ->
        val activeCard = visibleCards.firstOrNull { it.id == activeTab }
        if (activeCard == null) {
            Column(
                modifier = cardModifier.padding(theme.spacing.medium),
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
                cardModifier
                    .verticalScrollbar(cardScrollState)
                    .verticalScroll(cardScrollState),
            ) {
                CardShell(
                    title = shown(keyedText(cardTitleKey(activeCard.id))),
                    sounding = rememberSounding(activeCard.id, soundingOf),
                    soundingDescription = liveState,
                    on = activeCard.on,
                    onToggleOn = onToggleOnOf(activeCard, dispatch),
                ) {
                    if (activeCard.id in FxCardId.HEAD_ITEMS) {
                        headBody(activeCard.id, columns)
                    } else {
                        FxCardBody(
                            model = rememberCardBody(activeCard, dispatch),
                            rows = rows,
                            valueOf = valueOf,
                            outputOf = outputOf,
                            pitch = pitch,
                            onApplyChip = onApplyChip,
                            glyphs = glyphs,
                            shown = shown,
                            uiLog = uiLog,
                            columns = columns,
                        )
                    }
                }
            }
        }
    }

    if (layout == QuickLayout.TabsBeside) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = theme.spacing.small, vertical = theme.spacing.labelGap),
            horizontalArrangement = Arrangement.spacedBy(theme.spacing.small),
        ) {
            tabs(Modifier.weight(PIANO_TABS_WEIGHT).fillMaxHeight())
            openCard(Modifier.weight(PIANO_CARD_WEIGHT).fillMaxHeight())
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = theme.spacing.small, vertical = theme.spacing.labelGap),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(theme.spacing.small),
            ) {
                tabs(Modifier.weight(1f).heightIn(max = tabStripMaxHeight))
            }
            openCard(Modifier.weight(1f).fillMaxWidth())
        }
    }
}
