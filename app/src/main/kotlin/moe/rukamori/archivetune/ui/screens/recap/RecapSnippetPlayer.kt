// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

// RecapSnippetPlayer.kt
//
// The recap plays a bit of your top artist's song and your top song. It does that on its own small
// player, so the real queue is never touched: the recap pauses the main player when it opens and
// hands back to it when it closes.

package moe.rukamori.archivetune.ui.screens.recap

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import moe.rukamori.archivetune.constants.AudioQuality
import moe.rukamori.archivetune.utils.YTPlayerUtils
import java.util.concurrent.ConcurrentHashMap

internal class RecapSnippetPlayer(private val context: Context, private val scope: CoroutineScope) {
    private var player: ExoPlayer? = null
    private var playingId: String? = null
    var currentSongId by mutableStateOf<String?>(null)
        private set
    private var job: Job? = null
    private var fadeJob: Job? = null
    private var prewarmJob: Job? = null
    private var released = false
    private val streamUrlCache = ConcurrentHashMap<String, String>()
    private val pool = LinkedHashMap<String, ExoPlayer>(4, 0.75f, true)
    private val prebufferJobs = mutableMapOf<String, Job>()

    private val _isMuted = mutableStateOf(false)
    val isMuted: Boolean get() = _isMuted.value

    fun setMuted(muted: Boolean) {
        if (_isMuted.value == muted) return
        _isMuted.value = muted
        val current = player ?: return
        fadeJob?.cancel()
        fadeJob = scope.launch {
            fade(current, to = if (muted) 0f else 1f, durationMs = 220L)
        }
    }

    /** Prewarms stream URLs for recap tracks on Dispatchers.IO in a single pass. */
    fun prewarm(songIds: List<String>) {
        if (released) return
        val distinctIds = songIds.distinct().filter { it.isNotBlank() && !streamUrlCache.containsKey(it) }
        if (distinctIds.isEmpty()) return
        prewarmJob?.cancel()
        prewarmJob = scope.launch(Dispatchers.IO) {
            for (songId in distinctIds) {
                if (released) break
                if (streamUrlCache.containsKey(songId)) continue
                resolveStreamUrl(songId)
            }
        }
    }

    /**
     * Pre-buffers up to [MAX_POOL_SIZE] prepared ExoPlayer instances at zero volume,
     * seeked to the highlight offset once ready, evicting the oldest unused entry if needed.
     */
    fun prebuffer(songIds: List<String>) {
        if (released) return
        val targets = songIds.distinct().filter { it.isNotBlank() }.take(MAX_POOL_SIZE)
        for (songId in targets) {
            if (songId == playingId || pool.containsKey(songId) || prebufferJobs.containsKey(songId)) {
                pool[songId] // touch LRU order if already pooled
                continue
            }
            prebufferJobs[songId] = scope.launch {
                try {
                    val streamUrl = resolveStreamUrl(songId) ?: return@launch
                    if (released || songId == playingId || pool.containsKey(songId)) return@launch
                    val exo = buildPreparedPlayer(streamUrl)
                    putInPool(songId, exo)
                    val ready = seekToHighlightWhenReady(exo)
                    if (!ready || released) {
                        if (pool.remove(songId) === exo) {
                            exo.release()
                        }
                    }
                } finally {
                    prebufferJobs.remove(songId)
                }
            }
        }
    }

    /** Starts [songId] from a mid-track highlight, fading in. Anything already playing crossfades out. */
    fun play(songId: String, fadeInMs: Long = 700L) {
        if (released || songId == playingId) return
        playingId = songId
        currentSongId = songId
        val previous = player
        player = null
        job?.cancel()
        fadeJob?.cancel()
        previous?.let { retire(it, 500L) }

        prebufferJobs.remove(songId)?.cancel()
        val pooled = pool.remove(songId)

        job = scope.launch {
            val exo = if (pooled != null) {
                pooled
            } else {
                val streamUrl = resolveStreamUrl(songId) ?: return@launch
                if (released || playingId != songId) return@launch
                buildPreparedPlayer(streamUrl)
            }
            player = exo
            if (exo.playbackState != Player.STATE_READY) {
                val ready = seekToHighlightWhenReady(exo)
                if (!ready) return@launch
            }
            if (released || playingId != songId) return@launch
            exo.volume = 0f
            exo.playWhenReady = true
            withTimeoutOrNull(4_000L) {
                while (!exo.isPlaying) delay(40L)
            } ?: return@launch
            if (!isMuted) {
                fadeJob = scope.launch { fade(exo, to = 1f, durationMs = fadeInMs) }
            }
        }
    }

    /** Fades whatever is playing out and releases pooled players. */
    fun stop(fadeOutMs: Long = 900L) {
        playingId = null
        currentSongId = null
        job?.cancel()
        fadeJob?.cancel()
        clearPool()
        val current = player ?: return
        player = null
        retire(current, fadeOutMs)
    }

    // its own coroutine, so a play() right after can't cancel the fade and leak the player
    private fun retire(p: ExoPlayer, fadeOutMs: Long) {
        scope.launch {
            try {
                fade(p, to = 0f, durationMs = fadeOutMs)
            } finally {
                p.release()
            }
        }
    }

    fun release() {
        released = true
        playingId = null
        currentSongId = null
        prewarmJob?.cancel()
        job?.cancel()
        fadeJob?.cancel()
        clearPool()
        streamUrlCache.clear()
        player?.release()
        player = null
    }

    private suspend fun resolveStreamUrl(songId: String): String? {
        streamUrlCache[songId]?.let { return it }
        val url = withContext(Dispatchers.IO) {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            try {
                YTPlayerUtils.playerResponseForPlayback(
                    videoId = songId,
                    audioQuality = AudioQuality.AUTO,
                    connectivityManager = cm,
                ).getOrNull()?.streamUrl
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }
        }
        if (!url.isNullOrBlank()) {
            streamUrlCache[songId] = url
        }
        return url
    }

    private fun buildPreparedPlayer(streamUrl: String): ExoPlayer {
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
        return ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(http))
            .build()
            .apply {
                // no focus request: the main player is already paused, and taking focus
                // from it would stop it from resuming when the recap hands back
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    false,
                )
                volume = 0f
                repeatMode = Player.REPEAT_MODE_OFF
                setMediaItem(MediaItem.fromUri(streamUrl))
                playWhenReady = false
                prepare()
            }
    }

    private suspend fun seekToHighlightWhenReady(exo: ExoPlayer): Boolean {
        val ready = withTimeoutOrNull(8_000L) {
            while (exo.playbackState != Player.STATE_READY) delay(40L)
            true
        } ?: false
        if (!ready) return false
        val duration = exo.duration
        if (duration > 0L) {
            val ratio = if (duration < 60_000L) 0.20f else 0.35f
            exo.seekTo((duration * ratio).toLong())
        }
        return true
    }

    private fun putInPool(songId: String, exo: ExoPlayer) {
        pool[songId] = exo
        while (pool.size > MAX_POOL_SIZE) {
            val eldest = pool.entries.firstOrNull() ?: break
            pool.remove(eldest.key)
            eldest.value.release()
        }
    }

    private fun clearPool() {
        prebufferJobs.values.forEach { it.cancel() }
        prebufferJobs.clear()
        pool.values.forEach { it.release() }
        pool.clear()
    }

    private companion object {
        const val MAX_POOL_SIZE = 3
    }

    private suspend fun fade(p: ExoPlayer, to: Float, durationMs: Long) {
        val from = p.volume
        val steps = (durationMs / 16L).coerceAtLeast(1L)
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            // ears hear loudness logarithmically: a squared ramp sounds even
            val eased = if (to > from) t * t else 1f - (1f - t) * (1f - t)
            p.volume = from + (to - from) * eased
            delay(16L)
        }
        p.volume = to
    }
}
