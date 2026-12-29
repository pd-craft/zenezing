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

/** Where the snow falls, and who draws the backdrop behind it. */
internal sealed interface SnowPlace {
    /** In the scene's area: the scene draws its backdrop, then [snow], then the sleigh. */
    class InScene(val snow: @Composable () -> Unit) : SnowPlace

    /**
     * Over the whole window: the host draws the snow, and under it the backdrop at the bounds in the root that [onBackdropPlace] gets
     * (null when no backdrop shows).
     */
    class OverWindow(val onBackdropPlace: (Rect?) -> Unit) : SnowPlace
}

/**
 * The Christmas scene in the Stage view's area: backdrop and sleigh on the ledge [ledgeInset] above the pads, none below minimum room.
 * The backdrop is the drawn sky or the owner image [background] from [images] ([StagePicture]).
 * [snowPlace] says who draws the backdrop and the snow over it: the scene, or the host in the whole window.
 */
// Inputs stay separate: a holder would group unrelated ones (the look, the background, the room, the snow, the celebration, the rate).
@Suppress("LongParameterList")
@Composable
internal fun StageScene(
    look: StageLook,
    background: StageBackground,
    images: StageImages,
    ledgeInset: Dp,
    celebration: Int,
    animationRate: AnimationRate,
    snowPlace: SnowPlace,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val fits = stageSceneFits(maxHeight - ledgeInset, look.minHeight)
        if (snowPlace is SnowPlace.OverWindow) {
            val place by rememberUpdatedState(snowPlace.onBackdropPlace)
            DisposableEffect(fits) { onDispose { place(null) } }
        }
        if (fits) {
            val reported =
                when (snowPlace) {
                    is SnowPlace.InScene -> Modifier
                    is SnowPlace.OverWindow -> Modifier.onGloballyPositioned { snowPlace.onBackdropPlace(it.boundsInRoot()) }
                }
            Box(Modifier.fillMaxSize().padding(bottom = ledgeInset).then(reported)) {
                if (snowPlace is SnowPlace.InScene) {
                    StagePicture(look, background, images)
                    snowPlace.snow()
                }
                FestiveStage(look, celebration, animationRate = animationRate)
            }
        } else if (snowPlace is SnowPlace.InScene) {
            // Without room the scene is gone, but the snow still runs: only a composed snow layer ends its run.
            snowPlace.snow()
        }
    }
}
