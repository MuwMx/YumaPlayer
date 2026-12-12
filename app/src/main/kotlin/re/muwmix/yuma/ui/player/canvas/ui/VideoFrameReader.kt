/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.canvas.ui

import android.graphics.Bitmap
import android.os.Handler
import android.os.HandlerThread
import android.view.PixelCopy
import android.view.Surface
import android.view.TextureView
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

private const val GiveUpAfter = 4

internal object VideoFrameReader {
    private val thread by lazy {
        HandlerThread("VideoFrames").apply { start() }
    }

    private val handler by lazy {
        Handler(thread.looper)
    }

    suspend fun read(surface: Surface, into: Bitmap): Boolean {
        if (!surface.isValid || into.isRecycled) return false
        return suspendCancellableCoroutine { done ->
            runCatching {
                PixelCopy.request(
                    surface,
                    into,
                    { result ->
                        if (done.isActive) {
                            done.resume(result == PixelCopy.SUCCESS)
                        }
                    },
                    handler,
                )
            }.onFailure {
                if (done.isActive) {
                    done.resume(false)
                }
            }
        }
    }
}

internal class VideoFrameSampler(size: Int) {
    val bitmap: Bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    private var consecutiveMisses = 0
    private var useFallback = false

    suspend fun sample(surface: Surface?, view: TextureView?): Boolean {
        if (bitmap.isRecycled) return false
        if (!useFallback && surface != null && surface.isValid) {
            if (VideoFrameReader.read(surface, bitmap)) {
                consecutiveMisses = 0
                return true
            }
            consecutiveMisses++
            if (consecutiveMisses >= GiveUpAfter) {
                useFallback = true
            }
        }
        if (useFallback) {
            return view != null && view.isAvailable && runCatching { view.getBitmap(bitmap) }.isSuccess
        }
        return false
    }

    fun recycle() {
        if (!bitmap.isRecycled) {
            bitmap.recycle()
        }
    }
}
