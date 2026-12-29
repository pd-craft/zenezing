package com.pdcraft.zenezing.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.pdcraft.zenezing.ui.theme.AppTheme

/**
 * Shared discrete stepper row (`-` / formatted value / `+`, target and gap sizes of `AppSizes`) used for Pitch Transpose and Octave.
 */
@Suppress("LongParameterList") // Flat UI parameters avoid per-recomposition holder allocations.
@Composable
internal fun StepperRow(
    label: String,
    valueText: String,
    decreaseSymbol: String,
    increaseSymbol: String,
    decreaseDescription: String,
    increaseDescription: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = AppTheme.values
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = theme.sizes.controlRow)
                .padding(horizontal = theme.spacing.medium, vertical = theme.spacing.rowPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(theme.sizes.targetGap),
    ) {
        Text(
            text = label,
            style = theme.text.label,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        StepperButton(
            symbol = decreaseSymbol,
            description = decreaseDescription,
            enabled = canDecrease,
            onClick = onDecrease,
        )
        Text(
            text = valueText,
            style = theme.text.readout,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.widthIn(min = theme.sizes.sliderValueWidth),
        )
        StepperButton(
            symbol = increaseSymbol,
            description = increaseDescription,
            enabled = canIncrease,
            onClick = onIncrease,
        )
    }
}

@Composable
private fun StepperButton(
    symbol: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val theme = AppTheme.values
    val look = theme.controls
    Box(
        modifier =
            Modifier
                .size(theme.sizes.touchTarget)
                .clip(look.shape)
                .background(if (enabled) theme.colors.control else theme.colors.background)
                .border(if (enabled) look.stepperBorder else BorderStroke(look.stepperBorder.width, theme.colors.disabled), look.shape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            style = theme.text.symbol,
            color = if (enabled) theme.colors.text else theme.colors.disabled,
            maxLines = 1,
        )
    }
}
