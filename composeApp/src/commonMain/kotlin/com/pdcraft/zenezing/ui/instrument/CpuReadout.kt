package com.pdcraft.zenezing.ui.instrument

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.domain.cpu.CpuLoad
import com.pdcraft.zenezing.ui.components.AppText
import com.pdcraft.zenezing.ui.components.TextRole
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.instrument_cpu_readout
import kotlinx.coroutines.flow.Flow
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * The play screen's CPU readout (debug and measure builds): the process's and the audio thread's CPU from [loads], each the peak of the
 * last 2 s in % of one core; nothing until the first readout. Collects only while shown.
 */
@Composable
internal fun CpuReadout(loads: Flow<CpuLoad>, modifier: Modifier = Modifier) {
    val load by loads.collectAsState(initial = null)
    val shown = load ?: return
    AppText(
        stringResource(Res.string.instrument_cpu_readout, percentText(shown.processPercent), percentText(shown.audioPercent)),
        TextRole.Caption,
        modifier,
    )
}

// Whole per cent: the readout's peaks move by more than a point.
private fun percentText(percent: Float): String = percent.roundToInt().toString()
