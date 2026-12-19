/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.video

import android.graphics.Bitmap
import android.os.Handler
import android.os.HandlerThread
import android.view.PixelCopy
import android.view.Surface
import android.view.TextureView
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

internal object VideoFrameReader {
    private val lock = Any()
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var activeUsers = 0

    fun acquire() {
        synchronized(lock) { activeUsers++ }
    }

    fun release() {
        val threadToQuit = synchronized(lock) {
            if (activeUsers > 0) activeUsers--
            if (activeUsers == 0) {
                val current = thread
                thread = null
                handler = null
                current
            } else {
                null
            }
        }
        threadToQuit?.quitSafely()
    }

    private fun getOrCreateHandler(): Handler = synchronized(lock) {
        handler?.takeIf { thread?.isAlive == true } ?: run {
            val newThread = HandlerThread("VideoFrames").apply { start() }
            val newHandler = Handler(newThread.looper)
            thread = newThread
            handler = newHandler
            newHandler
        }
    }

    suspend fun read(surface: Surface, into: Bitmap): Boolean = suspendCancellableCoroutine { done ->
        val currentHandler = getOrCreateHandler()
        currentHandler.post {
            if (!surface.isValid || into.isRecycled) {
                if (done.isActive) done.resume(false)
                return@post
            }
            val asked = runCatching {
                PixelCopy.request(
                    surface,
                    into,
                    { result -> if (done.isActive) done.resume(result == PixelCopy.SUCCESS) },
                    currentHandler,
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
    private var useFallback = false
    private var released = false

    init {
        VideoFrameReader.acquire()
    }

    suspend fun read(surface: Surface?, fallbackView: TextureView? = null): Boolean {
        if (bitmap.isRecycled) return false
        if (surface !== lastSurface) {
            lastSurface = surface
            misses = 0
            skipRemaining = 0
            useFallback = false
        }
        if (useFallback) {
            return readFallback(fallbackView)
        }
        if (surface == null || !surface.isValid) return false
        if (skipRemaining > 0) {
            skipRemaining--
            return false
        }
        if (VideoFrameReader.read(surface, bitmap)) {
            misses = 0
            return true
        }
        misses++
        if (fallbackView != null && misses >= GiveUpAfter) {
            useFallback = true
            return readFallback(fallbackView)
        }
        // Back off when PixelCopy cannot read the decoder surface to avoid repeated GPU stalls.
        if (misses >= BackoffAfter) {
            skipRemaining = (misses - BackoffAfter + 1).coerceAtMost(MaxSkipTicks)
        }
        return false
    }

    private fun readFallback(view: TextureView?): Boolean =
        view != null && view.isAvailable && runCatching { view.getBitmap(bitmap) }.isSuccess

    fun recycle() {
        if (!released) {
            released = true
            VideoFrameReader.release()
        }
        if (!bitmap.isRecycled) bitmap.recycle()
    }

    private companion object {
        const val BackoffAfter = 3
        const val MaxSkipTicks = 12
        const val GiveUpAfter = 4
    }
}
