package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.ui.components.PlayIcon
import com.pdcraft.zenezing.ui.components.RoundIconButton
import com.pdcraft.zenezing.ui.components.StopIcon
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.demo_play
import com.pdcraft.zenezing.ui.resources.demo_stop
import com.pdcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The demo song's button on the Stage's picture: play, or stop while [playing]. It stands in the lower start corner: the moon and the
 * cabin of the backgrounds are on the other side, and the thumb over the pads reaches it. None where the area is too low for it under
 * the longest icicles. [onTouchDown] hears a finger's down on it, [onSetPlaying] the tap.
 */
@Composable
internal fun DemoButton(
    playing: Boolean,
    onSetPlaying: (Boolean) -> Unit,
    onTouchDown: (() -> Unit)?,
    uiLog: UiLog?,
    modifier: Modifier = Modifier,
) {
    val theme = AppTheme.values
    // Christmas: on the scene's lower edge (StageScene's ledgeInset); else a target's gap off the pads.
    val abovePads = theme.garland?.above ?: theme.sizes.targetGap
    BoxWithConstraints(modifier.fillMaxSize().padding(bottom = abovePads)) {
        val underIcicles = theme.icicles?.let { maxHeight - it.maxLength } ?: maxHeight
        if (underIcicles >= theme.sizes.touchTarget) {
            RoundIconButton(
                art = if (playing) StopIcon else PlayIcon,
                description = stringResource(if (playing) Res.string.demo_stop else Res.string.demo_play),
                onClick = { onSetPlaying(!playing) },
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = theme.spacing.small)
                        .uiTarget(rememberUiLineWriter(uiLog), "demoButton"),
                onTouchDown = onTouchDown,
            )
        }
    }
}
