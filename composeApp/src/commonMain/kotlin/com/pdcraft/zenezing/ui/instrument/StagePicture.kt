package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import com.pdcraft.zenezing.domain.festive.StageBackground
import com.pdcraft.zenezing.ui.theme.StageLook
import kotlin.math.roundToInt

/** Where the chosen image stands: being decoded for this size (nothing drawn), decoded, or unreadable (the drawn backdrop shows). */
private sealed interface StageImageLoad {
    data object Decoding : StageImageLoad

    class Shown(val bitmap: ImageBitmap) : StageImageLoad

    data object Failed : StageImageLoad
}

/**
 * The Stage scene's still background: the drawn [StageBackdrop], or the owner image [background] filling the box (bottom aligned, as
 * [stageImageCrop] places it) when [images] carries it; the shell decodes it once per choice and size, off the main thread.
 */
@Composable
fun StagePicture(look: StageLook, background: StageBackground, images: StageImages?, modifier: Modifier = Modifier) {
    if (images == null || background !in images.available) {
        StageBackdrop(look, modifier)
    } else {
        BoxWithConstraints(modifier.fillMaxSize()) {
            val widthPx = constraints.maxWidth
            val heightPx = constraints.maxHeight
            // produceState keeps its value across a key change: a new choice or size shows the last picture until its own decode lands.
            val load by produceState<StageImageLoad>(StageImageLoad.Decoding, background, widthPx, heightPx) {
                if (widthPx > 0 && heightPx > 0) {
                    value = images.decode(background, widthPx, heightPx)?.let { StageImageLoad.Shown(it) } ?: StageImageLoad.Failed
                }
            }
            when (val shown = load) {
                StageImageLoad.Decoding -> Unit
                is StageImageLoad.Shown ->
                    Spacer(
                        Modifier.fillMaxSize().drawBehind {
                            drawImage(shown.bitmap, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
                        },
                    )
                StageImageLoad.Failed -> StageBackdrop(look)
            }
        }
    }
}
