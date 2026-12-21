package com.pdcraft.zenezing.ui.instrument

import androidx.compose.ui.graphics.ImageBitmap
import com.pdcraft.zenezing.domain.festive.StageBackground

/** The owner's Stage images this build carries and their decoder: the shell's, off the main thread. */
interface StageImages {
    /** The image backgrounds in this build, in Settings order; empty when the build carries none. */
    val available: List<StageBackground>

    /** [background] scaled to fill [widthPx] × [heightPx] as [stageImageCrop] places it; null when it cannot be read or decoded. */
    suspend fun decode(background: StageBackground, widthPx: Int, heightPx: Int): ImageBitmap?
}
