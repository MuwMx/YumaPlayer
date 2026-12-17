/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import android.graphics.SurfaceTexture
import android.os.SystemClock
import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.innertube.musicvideo.CounterpartPositionMap
import re.muwmix.yuma.playback.video.DriveYouTubeVideo
import re.muwmix.yuma.playback.video.LetterboxStabilizer
import re.muwmix.yuma.playback.video.VideoFrameSampler
import re.muwmix.yuma.playback.video.VideoStreams
import re.muwmix.yuma.playback.video.analyzeVideoFrame
import re.muwmix.yuma.playback.video.rememberYouTubeVideoSession
import re.muwmix.yuma.playback.video.videoCropTransform
import re.muwmix.yuma.ui.player.ambient.LocalAmbientColors
import re.muwmix.yuma.ui.player.player_0.LocalCanvasGlassState
import re.muwmix.yuma.ui.utils.LocalGlobalVisibility

private const val SAMPLE_SIZE = 72
private const val SAMPLE_INTERVAL_MS = 1500L
private const val CROP_ANIM_MS = 700

@Composable
internal fun YouTubeVideoSurface(
    videoId: String,
    streams: VideoStreams,
    positionMap: CounterpartPositionMap?,
    lyricsOffsetMs: Long,
    isPlaying: Boolean,
    isOverlayVisible: Boolean,
    slideOffset: () -> Float,
    queueFractionProvider: () -> Float,
    lyricsFractionProvider: () -> Float,
    autoCap: Int,
    modifier: Modifier = Modifier,
    liveBackgroundEnabled: Boolean = false,
    maxLossProvider: (() -> Float)? = null,
    onAmbient: ((seamLeft: Color, seamRight: Color) -> Unit)? = null,
) {
    val session = rememberYouTubeVideoSession(videoId)

    DriveYouTubeVideo(
        session = session,
        initialStreams = streams,
        positionMap = positionMap,
        lyricsOffsetMs = lyricsOffsetMs,
        isPlaying = isPlaying,
        autoCap = autoCap,
    )

    val sampler = remember { VideoFrameSampler(SAMPLE_SIZE) }
    DisposableEffect(sampler) {
        onDispose { sampler.recycle() }
    }

    val pixels = remember { IntArray(SAMPLE_SIZE * SAMPLE_SIZE) }
    val insetX = remember(videoId) { Animatable(0f) }
    val insetY = remember(videoId) { Animatable(0f) }
    val stabilizerX = remember(videoId) { LetterboxStabilizer() }
    val stabilizerY = remember(videoId) { LetterboxStabilizer() }
    val ambientColors = LocalAmbientColors.current
    val canvasGlassState = LocalCanvasGlassState.current
    DisposableEffect(canvasGlassState) {
        onDispose { canvasGlassState?.discard() }
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    val isGlobalVisibleState by rememberUpdatedState(LocalGlobalVisibility.current)
    val isPlayingState by rememberUpdatedState(isPlaying)
    val isLiveBgEnabledState by rememberUpdatedState(liveBackgroundEnabled)
    val currentOnAmbient by rememberUpdatedState(onAmbient)

    LaunchedEffect(liveBackgroundEnabled) {
        if (!liveBackgroundEnabled) {
            ambientColors?.endLive()
        }
    }

    val isSamplingActive by remember(session, slideOffset) {
        derivedStateOf {
            isGlobalVisibleState &&
                isPlayingState &&
                session.hasFrame &&
                slideOffset() > 0.95f
        }
    }

    LaunchedEffect(session, sampler, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                while (isActive) {
                    if (!isSamplingActive) {
                        if (!isPlayingState || !isGlobalVisibleState || slideOffset() <= 0.95f) {
                            ambientColors?.endLive()
                        }
                        snapshotFlow { isSamplingActive }.first { it }
                    }
                    if (sampler.read(session.frameSurface) && isSamplingActive) {
                        val collectAmbient = isLiveBgEnabledState || currentOnAmbient != null
                        val (reading, tones) = withContext(Dispatchers.Default) {
                            sampler.bitmap.getPixels(pixels, 0, SAMPLE_SIZE, 0, 0, SAMPLE_SIZE, SAMPLE_SIZE)
                            analyzeVideoFrame(
                                pixels = pixels,
                                width = SAMPLE_SIZE,
                                height = SAMPLE_SIZE,
                                insetX = stabilizerX.inset,
                                insetY = stabilizerY.inset,
                                collectAmbient = collectAmbient,
                            )
                        }
                        val nowMs = SystemClock.elapsedRealtime()
                        if (stabilizerX.offer(reading.horizontal, nowMs)) {
                            launch {
                                insetX.animateTo(stabilizerX.inset, tween(CROP_ANIM_MS, easing = FastOutSlowInEasing))
                            }
                        }
                        if (stabilizerY.offer(reading.vertical, nowMs)) {
                            launch {
                                insetY.animateTo(stabilizerY.inset, tween(CROP_ANIM_MS, easing = FastOutSlowInEasing))
                            }
                        }
                        if (collectAmbient) {
                            if (isLiveBgEnabledState) {
                                ambientColors?.live(listOf(tones.seamLeft, tones.seamRight, tones.deep, tones.accent))
                            }
                            currentOnAmbient?.invoke(tones.seamLeft, tones.seamRight)
                        }
                    }
                    delay(SAMPLE_INTERVAL_MS)
                }
            } finally {
                ambientColors?.endLive()
            }
        }
    }

    key(videoId) {
        var attachedTexture by remember { mutableStateOf<SurfaceTexture?>(null) }
        DisposableEffect(session, attachedTexture) {
            val texture = attachedTexture ?: return@DisposableEffect onDispose {}
            session.attach(texture)
            onDispose {
                session.detach(texture) {}
            }
        }

        Box(modifier = modifier.fillMaxSize().clipToBounds()) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        isOpaque = false
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                                attachedTexture = surface
                            }

                            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit

                            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                                if (attachedTexture === surface) attachedTexture = null
                                session.detach(surface) { surface.release() }
                                return false
                            }

                            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val transform = videoCropTransform(
                            viewWidth = size.width,
                            viewHeight = size.height,
                            videoAspect = session.aspect,
                            insetX = insetX.value,
                            insetY = insetY.value,
                            maxLoss = maxLossProvider?.invoke() ?: 1f,
                        )
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = transform.scaleX
                        scaleY = transform.scaleY
                        translationX = transform.translationX
                        translationY = transform.translationY
                    },
            )
        }
    }
}
