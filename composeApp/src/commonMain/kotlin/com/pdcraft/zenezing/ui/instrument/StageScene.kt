package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import com.pdcraft.zenezing.domain.festive.StageBackground
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.ui.theme.StageLook

/** Whether [roomHeight] of the view area above the ledge is at least the scene's [minHeight]. */
internal fun stageSceneFits(roomHeight: Dp, minHeight: Dp): Boolean = roomHeight >= minHeight

/**
 * The Christmas scene in the Stage view's area: backdrop and sleigh on the ledge [ledgeInset] above the pads, none below minimum room.
 * The backdrop is the drawn sky or the owner image [background] from [images] ([StagePicture]).
 * [snow] is the host's snowfall (null: none here), drawn over the backdrop and under the sleigh, in the same area.
 * [onBackdropPlace] (null: the scene draws its backdrop): the host draws the backdrop under its window-wide snow, at the bounds in the
 * root the scene reports (null when no backdrop shows).
 */
// Inputs stay separate: a holder would group unrelated ones (the look, the background, the room, the snow, the celebration, the rate).
@Suppress("LongParameterList")
@Composable
fun StageScene(
    look: StageLook,
    background: StageBackground,
    images: StageImages?,
    ledgeInset: Dp,
    celebration: Int,
    animationRate: AnimationRate,
    snow: (@Composable () -> Unit)?,
    onBackdropPlace: ((Rect?) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val fits = stageSceneFits(maxHeight - ledgeInset, look.minHeight)
        if (onBackdropPlace != null) {
            val place by rememberUpdatedState(onBackdropPlace)
            DisposableEffect(fits) { onDispose { place(null) } }
        }
        if (fits) {
            val reported =
                if (onBackdropPlace == null) Modifier else Modifier.onGloballyPositioned { onBackdropPlace(it.boundsInRoot()) }
            Box(Modifier.fillMaxSize().padding(bottom = ledgeInset).then(reported)) {
                if (onBackdropPlace == null) StagePicture(look, background, images)
                if (snow != null) snow()
                FestiveStage(look, celebration, animationRate = animationRate)
            }
        } else if (snow != null) {
            // Without room the scene is gone, but the snow still runs: only a composed snow layer ends its run.
            snow()
        }
    }
}
