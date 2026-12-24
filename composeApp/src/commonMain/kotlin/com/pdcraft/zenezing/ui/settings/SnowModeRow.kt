package com.pdcraft.zenezing.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.domain.festive.SnowMode
import com.pdcraft.zenezing.ui.components.SegmentedRow
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.settings_snow_mode_every_hit
import com.pdcraft.zenezing.ui.resources.settings_snow_mode_hits_and_steady
import com.pdcraft.zenezing.ui.resources.settings_snow_mode_label
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The snowflakes row under Full-screen snow: whether steady snow falls too, besides a flake per played hit ([SnowMode]). */
@Composable
internal fun SnowModeRow(
    mode: SnowMode,
    onMode: (SnowMode) -> Unit,
    uiLog: UiLog?,
    shown: (String) -> String,
) {
    val modes = SnowMode.entries
    SegmentedRow(
        label = shown(stringResource(Res.string.settings_snow_mode_label)),
        items = modes.map { shown(stringResource(modeName(it))) },
        selected = mode.ordinal,
        onSelect = { onMode(modes[it]) },
        modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsSnowMode"),
    )
}

private fun modeName(mode: SnowMode): StringResource =
    when (mode) {
        SnowMode.EveryHit -> Res.string.settings_snow_mode_every_hit
        SnowMode.HitsAndBackground -> Res.string.settings_snow_mode_hits_and_steady
    }
