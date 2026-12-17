/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.video

import android.content.Context
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import re.muwmix.yuma.constants.VideoQuality
import timber.log.Timber
import kotlin.math.abs

private const val HARD_SYNC_MS = 1_200L
private const val SETTLED_MS = 40L
private const val CATCH_UP_MS = 2_500f
private const val MAX_NUDGE = 0.12f
private const val SEEK_GIVE_UP_MS = 9_000L
private const val MAX_LEAD_MS = 3_000L
private const val MIN_BUFFER_MS = 12_000
private const val MAX_BUFFER_MS = 40_000
private const val BUFFER_TO_START_MS = 800
private const val BUFFER_TO_RESUME_MS = 1_600
private const val TARGET_BUFFER_BYTES = 12 * 1024 * 1024

private val videoHandler: Handler by lazy { Handler(HandlerThread("YouTubeVideo").apply { start() }.looper) }

@Stable
class YouTubeVideoSession internal constructor(context: Context, val videoId: String) {
    var hasFrame by mutableStateOf(false); private set
    var isStalled by mutableStateOf(false); private set
    var playingLines by mutableIntStateOf(0); private set
    var aspect by mutableFloatStateOf(0f); private set
    var failures by mutableIntStateOf(0); private set
    var sizes by mutableStateOf(emptyList<Int>()); private set
    var loaded: VideoStreams? = null; private set

    private val appContext = context.applicationContext
    private val handler = videoHandler
    private val main = Handler(Looper.getMainLooper())
    private val surfaceStack = VideoSurfaceStack()
    private var player: ExoPlayer? = null

    val frameSurface: Surface? get() = surfaceStack.frameSurface
    private var streams: VideoStreams? = null
    private var quality = VideoQuality.AUTO
    private var autoCap = 1080
    private var decoderCap = AdaptiveVideoCap.maxLines
    private var wholeFileLines = 0
    private var loadedFamily: List<VideoTrack>? = null
    private var seekStartedAt = 0L
    private var seekLatencyMs = 600.0
    private var speed = 1f
    private var released = false

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY && seekStartedAt != 0L) {
                val took = SystemClock.elapsedRealtime() - seekStartedAt
                seekLatencyMs = seekLatencyMs * 0.6 + took * 0.4
                seekStartedAt = 0L
            }
            publishStall()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = publishStall()
        override fun onRenderedFirstFrame() { Timber.tag("YumaVideo").d("firstFrame id=$videoId lines=$playingLines"); main.post { hasFrame = true } }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width <= 0 || videoSize.height <= 0) return
            val ratio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
            val lines = streams?.let { s ->
                (s.tracks + s.sharpTracks).firstOrNull { it.width == videoSize.width && it.height == videoSize.height }
            }?.lines ?: videoLines(videoSize.width, videoSize.height)
            main.post { aspect = ratio; playingLines = lines }
        }

        override fun onPlayerError(error: PlaybackException) {
            Timber.tag("YumaVideo").w(error, "playerError id=$videoId code=${error.errorCodeName}")
            if (AdaptiveVideoCap.isDecoderError(error) && stepDown()) {
                main.post { hasFrame = false }
                return
            }
            main.post {
                hasFrame = false
                failures += 1
            }
        }
    }

    private val frameWatch = object : AnalyticsListener {
        override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
            if (AdaptiveVideoCap.shouldStepDownForDrops(droppedFrames, elapsedMs)) stepDown()
        }
    }

    fun load(streams: VideoStreams, quality: VideoQuality, autoCap: Int, startMs: Long) {
        if (loaded == streams) return
        loaded = streams
        sizes = streams.sizes
        Timber.tag("YumaVideo").d("load id=$videoId quality=$quality autoCap=$autoCap startMs=$startMs")
        handler.post {
            if (released) return@post
            this.streams = streams
            this.quality = quality
            this.autoCap = autoCap
            val p = player ?: buildPlayer().also { player = it }
            applyQuality(p)
            prepareSource(p, streams, startMs.coerceAtLeast(0L))
        }
    }

    fun setQuality(quality: VideoQuality, autoCap: Int) = handler.post {
        if (released || (this.quality == quality && this.autoCap == autoCap)) return@post
        this.quality = quality
        this.autoCap = autoCap
        val p = player ?: return@post
        applyQuality(p)
        val s = streams ?: return@post
        val otherFamily = s.tracksFor(capLines()) !== loadedFamily
        if (otherFamily || (wholeFileLines != 0 && s.trackFor(capLines())?.lines != wholeFileLines)) {
            prepareSource(p, s, p.currentPosition.coerceAtLeast(0L))
        }
    }

    fun sync(targetMs: Long?, songSpeed: Float, playing: Boolean) {
        val sampledAt = SystemClock.elapsedRealtime()
        handler.post { syncNow(targetMs, songSpeed, playing, sampledAt) }
    }

    fun attach(texture: SurfaceTexture) = handler.post { if (!released) surfaceStack.attach(texture, player) }

    fun detach(texture: SurfaceTexture, onFreed: () -> Unit) = handler.post {
        surfaceStack.detach(texture, player)
        main.post(onFreed)
    }

    internal fun release() = handler.post {
        released = true
        player?.removeAnalyticsListener(frameWatch)
        player?.removeListener(listener)
        player?.release()
        player = null
        surfaceStack.release()
    }

    private fun buildPlayer(): ExoPlayer {
        val loadControl = DefaultLoadControl.Builder().setBufferDurationsMs(MIN_BUFFER_MS, MAX_BUFFER_MS, BUFFER_TO_START_MS, BUFFER_TO_RESUME_MS).setTargetBufferBytes(TARGET_BUFFER_BYTES).build()
        return ExoPlayer.Builder(appContext, DefaultRenderersFactory(appContext).setEnableDecoderFallback(true))
            .setLooper(handler.looper)
            .setLoadControl(loadControl)
            .build()
            .apply {
                volume = 0f
                setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
                repeatMode = Player.REPEAT_MODE_ONE
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                surfaceStack.bindTo(this)
                addListener(listener)
                addAnalyticsListener(frameWatch)
            }
    }

    private fun capLines(): Int = minOf(decoderCap, quality.maxHeight ?: autoCap)

    private fun prepareSource(p: ExoPlayer, s: VideoStreams, positionMs: Long) {
        val cap = capLines()
        loadedFamily = s.tracksFor(cap)
        val (source, wholeLines) = VideoDash.buildMediaSource(s, cap)
        wholeFileLines = wholeLines
        seekStartedAt = SystemClock.elapsedRealtime()
        p.setMediaSource(source, positionMs)
        p.prepare()
    }

    private fun stepDown(): Boolean {
        val p = player ?: return false
        val s = streams ?: return false
        val playing = s.trackFor(capLines())?.lines ?: return false
        val smaller = AdaptiveVideoCap.nextSmallerSize(s.sizes, playing) ?: return false
        if (quality != VideoQuality.AUTO && p.playerError == null) return false
        Timber.tag("YumaVideo").w("stepDown id=$videoId from=$playing to=$smaller")
        decoderCap = smaller
        if (smaller < AdaptiveVideoCap.maxLines) AdaptiveVideoCap.maxLines = smaller
        applyQuality(p)
        if (p.playerError != null || wholeFileLines != 0 || s.tracksFor(capLines()) !== loadedFamily) {
            prepareSource(p, s, p.currentPosition.coerceAtLeast(0L))
        }
        return true
    }

    private fun applyQuality(p: ExoPlayer) {
        val s = streams ?: return
        val top = s.trackFor(capLines())
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setMaxVideoSize(top?.width ?: Int.MAX_VALUE, top?.height ?: Int.MAX_VALUE)
            .clearViewportSizeConstraints()
            .setForceHighestSupportedBitrate(quality != VideoQuality.AUTO)
            .build()
    }

    private fun syncNow(targetMs: Long?, songSpeed: Float, playing: Boolean, sampledAt: Long) {
        val p = player ?: return
        if (p.playWhenReady != playing) p.playWhenReady = playing
        val duration = p.duration
        if (targetMs == null || duration <= 0L) { setSpeed(p, songSpeed); return }
        val now = SystemClock.elapsedRealtime()
        val expected = targetMs + if (playing) ((now - sampledAt) * songSpeed).toLong() else 0L
        if (expected !in 0..duration) { setSpeed(p, songSpeed); return }
        if (p.playbackState == Player.STATE_BUFFERING) {
            if (seekStartedAt != 0L && now - seekStartedAt > SEEK_GIVE_UP_MS) seekStartedAt = 0L
            return
        }
        val drift = p.currentPosition - expected
        if (abs(drift) > HARD_SYNC_MS) {
            val lead = if (playing) (seekLatencyMs * songSpeed).toLong().coerceIn(0L, MAX_LEAD_MS) else 0L
            seekStartedAt = now
            p.seekTo((expected + lead).coerceAtMost(duration - 1L))
            setSpeed(p, songSpeed)
            return
        }
        val nudge = if (!playing || abs(drift) < SETTLED_MS) 0f else (-drift / CATCH_UP_MS).coerceIn(-MAX_NUDGE, MAX_NUDGE)
        setSpeed(p, songSpeed * (1f + nudge))
    }

    private fun setSpeed(p: ExoPlayer, value: Float) {
        if (abs(value - speed) < 0.004f) return
        speed = value
        p.setPlaybackSpeed(value)
    }

    private fun publishStall() {
        val p = player ?: return
        val stalled = p.playWhenReady && p.playbackState == Player.STATE_BUFFERING
        main.post { isStalled = stalled }
    }
}
