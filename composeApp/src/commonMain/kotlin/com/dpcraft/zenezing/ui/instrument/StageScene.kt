package com.dpcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.dpcraft.zenezing.domain.settings.AnimationRate
import com.dpcraft.zenezing.ui.theme.StageLook

/** Whether [roomHeight] of the view area above the ledge is at least the scene's [minHeight]. */
internal fun stageSceneFits(roomHeight: Dp, minHeight: Dp): Boolean = roomHeight >= minHeight

/**
 * The Christmas scene in the Stage view's area: backdrop and sleigh on the ledge [ledgeInset] above the pads, none below minimum room.
 * [snow] is the host's snowfall (null: none here), drawn over the backdrop and under the sleigh, in the same area.
 */
// Inputs stay separate: a holder would group unrelated ones (the look, the room, the snow, the celebration, the rate).
@Suppress("LongParameterList")
@Composable
fun StageScene(
    look: StageLook,
    ledgeInset: Dp,
    celebration: Int,
    animationRate: AnimationRate,
    snow: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (stageSceneFits(maxHeight - ledgeInset, look.minHeight)) {
            Box(Modifier.fillMaxSize().padding(bottom = ledgeInset)) {
                StageBackdrop(look)
                if (snow != null) snow()
                FestiveStage(look, celebration, animationRate = animationRate)
            }
        } else if (snow != null) {
            // Without room the scene is gone, but the snow still runs: only a composed snow layer ends its run.
            snow()
        }
    }
}
