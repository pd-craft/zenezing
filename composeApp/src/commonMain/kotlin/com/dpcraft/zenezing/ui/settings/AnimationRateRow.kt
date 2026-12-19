package com.dpcraft.zenezing.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.dpcraft.zenezing.domain.settings.AnimationRate
import com.dpcraft.zenezing.ui.components.SliderRow
import com.dpcraft.zenezing.ui.components.stepIndexAt
import com.dpcraft.zenezing.ui.components.stepPosition
import com.dpcraft.zenezing.ui.resources.Res
import com.dpcraft.zenezing.ui.resources.common_unit_hz
import com.dpcraft.zenezing.ui.resources.settings_animation_rate_hint
import com.dpcraft.zenezing.ui.resources.settings_animation_rate_label
import org.jetbrains.compose.resources.stringResource

/**
 * The animation rate row: the rate in Hz on a slider stepped over the [AnimationRate] steps, slowest at the start, and a hint that
 * lower costs less CPU and higher is smoother.
 */
@Composable
internal fun AnimationRateRow(
    rate: AnimationRate,
    onRate: (AnimationRate) -> Unit,
    shown: (String) -> String,
    modifier: Modifier = Modifier,
) {
    val rates = AnimationRate.entries
    SliderRow(
        label = shown(stringResource(Res.string.settings_animation_rate_label)),
        valueText = shown(stringResource(Res.string.common_unit_hz, rate.hz.toString())),
        position = stepPosition(rate.ordinal, rates.size),
        onPositionChange = {
            val picked = rates[stepIndexAt(it, rates.size)]
            if (picked != rate) onRate(picked)
        },
        modifier = modifier,
        steps = rates.size,
        hint = shown(stringResource(Res.string.settings_animation_rate_hint)),
    )
}
