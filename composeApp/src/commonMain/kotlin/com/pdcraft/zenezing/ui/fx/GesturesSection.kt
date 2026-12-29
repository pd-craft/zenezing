package com.pdcraft.zenezing.ui.fx

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selectableGroup
import androidx.compose.ui.semantics.semantics
import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.MacroStrengths
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.catalogue.macroEffects
import com.pdcraft.zenezing.domain.gesture.GestureDirection
import com.pdcraft.zenezing.domain.gesture.GestureMath
import com.pdcraft.zenezing.domain.gesture.GestureRelease
import com.pdcraft.zenezing.domain.gesture.GestureSlot
import com.pdcraft.zenezing.domain.gesture.GestureSlots
import com.pdcraft.zenezing.domain.gesture.GestureTarget
import com.pdcraft.zenezing.domain.gesture.Macro
import com.pdcraft.zenezing.ui.components.AppText
import com.pdcraft.zenezing.ui.components.ChoiceTile
import com.pdcraft.zenezing.ui.components.SegmentedRow
import com.pdcraft.zenezing.ui.components.SliderRow
import com.pdcraft.zenezing.ui.components.TextRole
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.common_off
import com.pdcraft.zenezing.ui.resources.common_unit_ms
import com.pdcraft.zenezing.ui.resources.common_unit_percent
import com.pdcraft.zenezing.ui.resources.common_unit_st
import com.pdcraft.zenezing.ui.resources.fx_gestures_hint
import com.pdcraft.zenezing.ui.resources.gesture_amount_label
import com.pdcraft.zenezing.ui.resources.gesture_bend_hint
import com.pdcraft.zenezing.ui.resources.gesture_bend_label
import com.pdcraft.zenezing.ui.resources.gesture_bend_normal
import com.pdcraft.zenezing.ui.resources.gesture_bend_reverse
import com.pdcraft.zenezing.ui.resources.gesture_release_hold
import com.pdcraft.zenezing.ui.resources.gesture_release_label
import com.pdcraft.zenezing.ui.resources.gesture_slot_summary
import com.pdcraft.zenezing.ui.resources.gesture_strength_label
import com.pdcraft.zenezing.ui.resources.gesture_target_label
import com.pdcraft.zenezing.ui.resources.gesture_target_none
import com.pdcraft.zenezing.ui.resources.gesture_target_pitch_bend
import com.pdcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/** The targets a direction offers, in the order shown: the four macros, Pitch bend (keeps its way), None. */
private val TARGET_CHOICES: List<GestureTarget> =
    Macro.entries.map(GestureTarget::MacroTarget) + GestureTarget.PitchBend(reverse = false) + GestureTarget.Off

/** The Up and Down tiles' share of the width, centred over the Left and Right pair. */
private const val VERTICAL_TILE_WIDTH = 0.5f

/** Target buttons per row. */
private const val TARGET_COLUMNS = 3

/**
 * The Gestures section: a chooser of the four directions, each showing its target, the open one marked; under it the open
 * direction's set-up (target, Pitch bend's way, Amount, Release, and under a macro the strength of each effect it moves, from
 * [rows]), scrolled into view when it opens. Which direction is open is this component's own state; every change goes to
 * [onSetSlot] or [onSetStrength].
 */
@Suppress("LongParameterList") // The section's two settings (directions, strengths), each with its callback, plus the catalogue rows.
@Composable
internal fun GesturesSection(
    slots: GestureSlots,
    onSetSlot: (GestureDirection, GestureSlot) -> Unit,
    strengths: MacroStrengths,
    onSetStrength: (Effect, Float) -> Unit,
    rows: List<ParameterRow>,
    shown: (String) -> String,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf<GestureDirection?>(null) }
    val setup = remember { BringIntoViewRequester() }
    val direction = open
    Column(modifier.fillMaxWidth()) {
        DirectionChooser(slots, open = direction, onOpen = { open = it }, shown = shown)
        if (direction != null) {
            val slot = slots.of(direction)
            val target = slot.target
            val effects =
                remember(rows, target) { if (target is GestureTarget.MacroTarget) macroEffects(rows, target.macro) else emptyList() }
            // The enclosing list scrolls to the set-up; the chooser stays above it.
            LaunchedEffect(direction) { setup.bringIntoView() }
            Column(Modifier.fillMaxWidth().bringIntoViewRequester(setup)) {
                DirectionSetup(
                    direction = direction,
                    slot = slot,
                    onSet = { onSetSlot(direction, it) },
                    shown = shown,
                )
                if (effects.isNotEmpty()) StrengthSliders(effects, strengths, onSetStrength, shown)
            }
        }
    }
}

@Composable
private fun DirectionChooser(
    slots: GestureSlots,
    open: GestureDirection?,
    onOpen: (GestureDirection) -> Unit,
    shown: (String) -> String,
    modifier: Modifier = Modifier,
) {
    val spacing = AppTheme.values.spacing
    Column(
        modifier.fillMaxWidth().padding(spacing.medium).semantics { selectableGroup() },
        verticalArrangement = Arrangement.spacedBy(spacing.small),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppText(shown(stringResource(Res.string.fx_gestures_hint)), TextRole.Hint)
        val tile: @Composable (GestureDirection, Modifier) -> Unit =
            { d, m -> DirectionTile(d, slots.of(d), d == open, { onOpen(d) }, shown, m) }
        tile(GestureDirection.Up, Modifier.fillMaxWidth(fraction = VERTICAL_TILE_WIDTH))
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.small)) {
            tile(GestureDirection.Left, Modifier.weight(1f))
            tile(GestureDirection.Right, Modifier.weight(1f))
        }
        tile(GestureDirection.Down, Modifier.fillMaxWidth(fraction = VERTICAL_TILE_WIDTH))
    }
}

@Suppress("LongParameterList") // A tile's direction, slot and open mark, its tap, the shown hook and the modifier.
@Composable
private fun DirectionTile(
    direction: GestureDirection,
    slot: GestureSlot,
    selected: Boolean,
    onClick: () -> Unit,
    shown: (String) -> String,
    modifier: Modifier = Modifier,
) {
    // The open direction is the chosen one; the set-up under the chooser names it too.
    ChoiceTile(
        title = shown(targetText(slot.target)),
        selected = selected,
        onSelect = onClick,
        modifier = modifier,
        overline = shown(keyedText(directionKey(direction))),
        caption =
            if (slot.target != GestureTarget.Off) {
                shown(stringResource(Res.string.gesture_slot_summary, amountText(slot), releaseText(slot.release)))
            } else {
                null
            },
    )
}

@Composable
private fun DirectionSetup(
    direction: GestureDirection,
    slot: GestureSlot,
    onSet: (GestureSlot) -> Unit,
    shown: (String) -> String,
    modifier: Modifier = Modifier,
) {
    val theme = AppTheme.values
    val target = slot.target
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(theme.spacing.small)) {
        AppText(shown(keyedText(directionKey(direction))), TextRole.Heading, Modifier.padding(horizontal = theme.spacing.medium))
        val inset = Modifier.padding(horizontal = theme.spacing.medium)
        AppText(shown(stringResource(Res.string.gesture_target_label)), TextRole.Heading, inset)
        Column(
            Modifier.fillMaxWidth().padding(horizontal = theme.spacing.medium).semantics { selectableGroup() },
            verticalArrangement = Arrangement.spacedBy(theme.sizes.targetGap),
        ) {
            for (rowStart in TARGET_CHOICES.indices step TARGET_COLUMNS) {
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(theme.sizes.targetGap),
                ) {
                    for (choice in TARGET_CHOICES.subList(rowStart, minOf(rowStart + TARGET_COLUMNS, TARGET_CHOICES.size))) {
                        val selected = sameKind(choice, target)
                        ChoiceTile(
                            title = shown(targetText(choice)),
                            selected = selected,
                            onSelect = {
                                if (!selected) {
                                    onSet(slot.copy(target = choice, amount = GestureMath.amountFor(target, choice, slot.amount)))
                                }
                            },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
        if (target is GestureTarget.PitchBend) {
            SegmentedRow(
                label = shown(stringResource(Res.string.gesture_bend_label)),
                items =
                    listOf(shown(stringResource(Res.string.gesture_bend_normal)), shown(stringResource(Res.string.gesture_bend_reverse))),
                selected = if (target.reverse) 1 else 0,
                onSelect = { onSet(slot.copy(target = GestureTarget.PitchBend(reverse = it == 1))) },
            )
            AppText(shown(stringResource(Res.string.gesture_bend_hint)), TextRole.Hint, Modifier.padding(horizontal = theme.spacing.medium))
        }
        if (target != GestureTarget.Off) {
            SliderRow(
                label = shown(stringResource(Res.string.gesture_amount_label)),
                valueText = shown(amountText(slot)),
                position = amountPosition(target, slot.amount),
                onPositionChange = { onSet(slot.copy(amount = amountAt(target, it))) },
            )
            ReleaseSlider(slot, onSet, shown)
        }
    }
}

@Composable
private fun ReleaseSlider(slot: GestureSlot, onSet: (GestureSlot) -> Unit, shown: (String) -> String) {
    val density = LocalDensity.current
    var widthDp by remember { mutableFloatStateOf(0f) }
    val snap = releaseSnap(widthDp, AppTheme.values.sizes.releaseSnapWidth.value)
    SliderRow(
        label = shown(stringResource(Res.string.gesture_release_label)),
        valueText = shown(releaseText(slot.release)),
        position = releasePosition(slot.release, snap),
        onPositionChange = { onSet(slot.copy(release = releaseAt(it, snap))) },
        readerSteps = releaseReaderSteps(snap),
        trackModifier = Modifier.onSizeChanged { widthDp = with(density) { it.width.toDp().value } },
    )
}

/** One slider per effect the direction's macro moves, under the effect's name: how much of its travel the macro may move it. */
@Composable
private fun StrengthSliders(
    effects: List<Effect>,
    strengths: MacroStrengths,
    onSetStrength: (Effect, Float) -> Unit,
    shown: (String) -> String,
) {
    val theme = AppTheme.values
    Column(
        Modifier.fillMaxWidth().padding(vertical = theme.spacing.small),
        verticalArrangement = Arrangement.spacedBy(theme.spacing.small),
    ) {
        AppText(
            shown(stringResource(Res.string.gesture_strength_label)),
            TextRole.Heading,
            Modifier.padding(horizontal = theme.spacing.medium),
        )
        for (effect in effects) {
            val percent = strengths.percent(effect)
            SliderRow(
                label = shown(keyedText(titleKey(effect))),
                valueText = shown(stringResource(Res.string.common_unit_percent, percent.toInt().toString())),
                position = strengthPosition(percent),
                onPositionChange = { onSetStrength(effect, strengthAt(it)) },
            )
        }
    }
}

/** Same target button: Pitch bend matches either way. */
private fun sameKind(choice: GestureTarget, target: GestureTarget): Boolean =
    choice == target || (choice is GestureTarget.PitchBend && target is GestureTarget.PitchBend)

@Composable
private fun targetText(target: GestureTarget): String =
    when (target) {
        GestureTarget.Off -> stringResource(Res.string.gesture_target_none)
        is GestureTarget.MacroTarget -> keyedText(macroKey(target.macro))
        is GestureTarget.PitchBend -> stringResource(Res.string.gesture_target_pitch_bend)
    }

@Composable
private fun amountText(slot: GestureSlot): String {
    val whole = slot.amount.toInt().toString()
    return if (slot.target is GestureTarget.PitchBend) {
        stringResource(Res.string.common_unit_st, whole)
    } else {
        stringResource(Res.string.common_unit_percent, whole)
    }
}

@Composable
private fun releaseText(release: GestureRelease): String =
    when (release) {
        GestureRelease.Off -> stringResource(Res.string.common_off)
        GestureRelease.Hold -> stringResource(Res.string.gesture_release_hold)
        is GestureRelease.Glide -> stringResource(Res.string.common_unit_ms, release.ms.toString())
    }

/** Resource key of a direction's name: `Up` → `gesture_direction_up`. */
internal fun directionKey(direction: GestureDirection): String = "gesture_direction_${direction.key}"

/** Resource key of a macro's name: `Space` → `macro_space`. */
internal fun macroKey(macro: Macro): String = "macro_${macro.key}"
