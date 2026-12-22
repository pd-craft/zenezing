package com.pdcraft.zenezing

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.pdcraft.zenezing.domain.festive.StageBackground
import com.pdcraft.zenezing.services.assets.api.AssetRead
import com.pdcraft.zenezing.services.assets.api.AssetSource
import com.pdcraft.zenezing.ui.instrument.StageImages
import com.pdcraft.zenezing.ui.instrument.stageImageCrop
import com.pdcraft.zenezing.ui.instrument.stageImageSampleSize
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * The owner's Stage images in the APK's assets (`STAGE_IMAGE_DIR/<wireKey>.jpg`, copied in by the build only when the local image dir
 * exists: `androidApp/build.gradle.kts`), decoded on [loader] to exactly the Stage's size, so no full-size bitmap stays in memory.
 */
class AndroidStageImages(
    private val assets: AssetSource,
    private val loader: CoroutineDispatcher,
    /** The image file names the build copied in (`BuildConfig.STAGE_IMAGES`). */
    files: Array<String>,
) : StageImages {
    override val available: List<StageBackground> =
        StageBackground.entries.filter { it != StageBackground.Drawn && fileName(it) in files }

    // loader thread only: the last decode (null bitmap: it failed and was logged), so a return to the Stage at the same choice and size
    // decodes nothing and a broken file logs once.
    private var last: Decoded? = null

    override suspend fun decode(background: StageBackground, widthPx: Int, heightPx: Int): ImageBitmap? =
        withContext(loader) {
            val cached = last?.takeIf { it.background == background && it.widthPx == widthPx && it.heightPx == heightPx }
            (cached ?: Decoded(background, widthPx, heightPx, decodeOrNull(background, widthPx, heightPx)).also { last = it }).bitmap
        }

    // loader thread only. Out of memory is a failed decode like an unreadable file: the null is cached, so the same choice and size
    // logs once and does not retry.
    private fun decodeOrNull(background: StageBackground, widthPx: Int, heightPx: Int): ImageBitmap? =
        try {
            decodeNow(background, widthPx, heightPx)
        } catch (outOfMemory: OutOfMemoryError) {
            Log.w(TAG, "ZENEZING stage: image ${fileName(background)} out of memory, the drawn backdrop shows", outOfMemory)
            null
        }

    // loader thread only.
    private fun decodeNow(background: StageBackground, widthPx: Int, heightPx: Int): ImageBitmap? {
        val path = "$STAGE_IMAGE_DIR/${fileName(background)}"
        val bytes = (assets.read(path) as? AssetRead.Bytes)?.bytes
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size, bounds) }
        val sample =
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                stageImageSampleSize(stageImageCrop(bounds.outWidth, bounds.outHeight, widthPx, heightPx), widthPx, heightPx)
            } else {
                0
            }
        val sampled =
            if (bytes != null && sample > 0) {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            } else {
                null
            }
        if (sampled == null) {
            Log.w(TAG, "ZENEZING stage: image $path missing or undecodable")
            return null
        }
        // The crop again in the subsampled bitmap's own pixels, then one scale to exactly the Stage's size.
        val crop = stageImageCrop(sampled.width, sampled.height, widthPx, heightPx)
        val scale = Matrix().apply { setScale(widthPx.toFloat() / crop.width, heightPx.toFloat() / crop.height) }
        val fitted = Bitmap.createBitmap(sampled, crop.left, crop.top, crop.width, crop.height, scale, true)
        if (fitted !== sampled) sampled.recycle()
        // Starts the GPU upload now, so the first frame that draws it does not.
        fitted.prepareToDraw()
        return fitted.asImageBitmap()
    }

    private class Decoded(val background: StageBackground, val widthPx: Int, val heightPx: Int, val bitmap: ImageBitmap?)

    companion object {
        /** The assets dir the build copies the local images into (`CopyStageImagesTask` in `androidApp/build.gradle.kts` names it too). */
        const val STAGE_IMAGE_DIR = "stage-images"

        private const val TAG = "ZENEZING"

        /** An image's file name: its persisted wire key, so the names in the local dir are the setting's keys. */
        fun fileName(background: StageBackground): String = "${background.wireKey}.jpg"
    }
}
