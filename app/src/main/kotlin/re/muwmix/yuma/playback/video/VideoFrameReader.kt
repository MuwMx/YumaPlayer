/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.video

import android.graphics.Bitmap
import android.os.Handler
import android.os.HandlerThread
import android.view.PixelCopy
import android.view.Surface
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

internal object VideoFrameReader {
    private val handler: Handler by lazy {
        Handler(HandlerThread("VideoFrames").apply { start() }.looper)
    }

    suspend fun read(surface: Surface, into: Bitmap): Boolean = suspendCancellableCoroutine { done ->
        handler.post {
            if (!surface.isValid || into.isRecycled) {
                if (done.isActive) done.resume(false)
                return@post
            }
            val asked = runCatching {
                PixelCopy.request(
                    surface,
                    into,
                    { result -> if (done.isActive) done.resume(result == PixelCopy.SUCCESS) },
                    handler,
                )
            }.isSuccess
            if (!asked && done.isActive) done.resume(false)
        }
    }
}

internal class VideoFrameSampler(size: Int = 72) {
    val bitmap: Bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    private var lastSurface: Surface? = null
    private var misses = 0
    private var skipRemaining = 0

    suspend fun read(surface: Surface?): Boolean {
        if (bitmap.isRecycled || surface == null || !surface.isValid) return false
        if (surface !== lastSurface) {
            lastSurface = surface
            misses = 0
            skipRemaining = 0
        }
        if (skipRemaining > 0) {
            skipRemaining--
            return false
        }
        if (VideoFrameReader.read(surface, bitmap)) {
            misses = 0
            return true
        }
        misses++
        // Back off when PixelCopy cannot read the decoder surface to avoid repeated GPU stalls.
        if (misses >= BackoffAfter) {
            skipRemaining = (misses - BackoffAfter + 1).coerceAtMost(MaxSkipTicks)
        }
        return false
    }

    fun recycle() {
        if (!bitmap.isRecycled) bitmap.recycle()
    }

    private companion object {
        const val BackoffAfter = 3
        const val MaxSkipTicks = 12
    }
}
