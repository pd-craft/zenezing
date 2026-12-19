package com.dpcraft.zenezing.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.dpcraft.zenezing.ui.theme.AppTheme
import com.dpcraft.zenezing.ui.theme.AppThemeValues

/**
 * An effect card: a head and its [body] in the card box. The head shows the [title], the live mark while a slide sounds the effect
 * away from its saved values ([sounding], spoken as [soundingDescription]), the Visible eye when [onToggleVisible] is set, the On/Off
 * switch (the saved state) when [onToggleOn] is set, and a chevron when [onToggleExpand] is set.
 * - [onToggleExpand] null: an open card; the head sits in the box above the body (the selected tab's card).
 * - [onToggleExpand] set: a row in a list; a tap on the head opens or closes it ([expanded]), the box below it when open.
 */
@Suppress("LongParameterList") // Flat head parts: each optional part is its value and its callback, null when the card lacks it.
@Composable
fun CardShell(
    title: String,
    sounding: Boolean,
    soundingDescription: String,
    modifier: Modifier = Modifier,
    on: Boolean = false,
    onToggleOn: ((Boolean) -> Unit)? = null,
    visible: Boolean = true,
    visibleDescription: String = "",
    onToggleVisible: (() -> Unit)? = null,
    expanded: Boolean = true,
    expandDescription: String = "",
    onToggleExpand: (() -> Unit)? = null,
    body: @Composable () -> Unit,
) {
    val theme = AppTheme.values
    // One call site of the body for both forms (a slot called from two branches loses its state): the box holds head and body, or
    // only the body under the head.
    Column(if (onToggleExpand == null) modifier.cardBox(theme) else modifier.fillMaxWidth()) {
        // An open card shows its head only to carry its On/Off switch: the tab above it already names it.
        if (onToggleExpand != null || onToggleOn != null) CardHead(
            title, sounding, soundingDescription, on, onToggleOn, visible, visibleDescription, onToggleVisible,
            expanded = if (onToggleExpand != null) expanded else null,
            modifier =
                if (onToggleExpand != null) {
                    Modifier.clickable(role = Role.Button, onClickLabel = expandDescription, onClick = onToggleExpand)
                } else {
                    Modifier
                },
        )
        val motion = theme.motion
        AnimatedVisibility(
            visible = onToggleExpand == null || expanded,
            enter = expandVertically(motion.spec(motion.cardMs)) + fadeIn(motion.spec(motion.cardMs)),
            exit = shrinkVertically(motion.spec(motion.cardMs)) + fadeOut(motion.spec(motion.cardMs)),
        ) {
            Column(if (onToggleExpand == null) Modifier else Modifier.cardBox(theme)) { body() }
        }
    }
}

private fun Modifier.cardBox(theme: AppThemeValues): Modifier {
    val look = theme.controls
    return fillMaxWidth()
        .padding(horizontal = theme.spacing.small, vertical = theme.spacing.labelGap)
        .clip(look.shape)
        .background(look.cardFill)
        .border(look.border, look.shape)
}

@Suppress("LongParameterList") // The head's parts, passed through from CardShell.
@Composable
private fun CardHead(
    title: String,
    sounding: Boolean,
    soundingDescription: String,
    on: Boolean,
    onToggleOn: ((Boolean) -> Unit)?,
    visible: Boolean,
    visibleDescription: String,
    onToggleVisible: (() -> Unit)?,
    // Null: the card cannot close, so the head shows no chevron.
    expanded: Boolean?,
    modifier: Modifier = Modifier,
) {
    val theme = AppTheme.values
    val tint = theme.colors.text
    val mutedTint = theme.colors.muted
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = theme.sizes.controlRow)
                .padding(start = theme.spacing.medium, end = theme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(theme.sizes.targetGap),
    ) {
        Text(
            text = title,
            style = theme.text.heading,
            maxLines = 1,
            modifier = Modifier.weight(1f).semantics { if (sounding) stateDescription = soundingDescription },
        )
        if (sounding) Box(Modifier.liveMark(theme.controls.liveMark, shown = true))
        if (onToggleVisible != null) {
            Box(
                modifier =
                    Modifier
                        .size(theme.sizes.touchTarget)
                        .clickable(role = Role.Switch, onClick = onToggleVisible)
                        .semantics { contentDescription = visibleDescription },
                contentAlignment = Alignment.Center,
            ) {
                val eyeTint = if (visible) tint else mutedTint
                GlyphIcon(art = if (visible) EyeIcon else EyeOffIcon, tint = eyeTint)
            }
        }
        if (onToggleOn != null) {
            Box(
                modifier =
                    Modifier
                        .heightIn(min = theme.sizes.touchTarget)
                        .toggleable(value = on, role = Role.Switch, onValueChange = onToggleOn),
                contentAlignment = Alignment.Center,
            ) {
                Switch(checked = on, onCheckedChange = null, colors = appSwitchColors())
            }
        }
        if (expanded != null) {
            Box(Modifier.size(theme.sizes.touchTarget), contentAlignment = Alignment.Center) {
                GlyphIcon(art = if (expanded) ChevronDownIcon else ChevronRightIcon, tint = mutedTint)
            }
        }
    }
}
