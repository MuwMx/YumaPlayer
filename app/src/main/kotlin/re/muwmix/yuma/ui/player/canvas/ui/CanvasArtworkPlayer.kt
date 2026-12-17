/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:Suppress("UnstableApi")

package re.muwmix.yuma.ui.player.canvas.ui

import android.graphics.SurfaceTexture
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.ui.AspectRatioFrameLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import re.muwmix.yuma.playback.video.VideoFrameSampler
import re.muwmix.yuma.ui.player.ambient.extractAmbientTones
import re.muwmix.yuma.ui.player.canvas.playback.CanvasPlaybackController
import re.muwmix.yuma.ui.player.canvas.playback.rememberCanvasPlaybackController
import kotlin.time.Duration.Companion.milliseconds

private const val SampleSize = 32
private const val SampleIntervalMs = 1_500L

@Composable
internal fun CanvasArtworkPlayer(
    primaryUrl: String?,
    fallbackUrl: String?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT,
    onReadyChange: (Boolean) -> Unit = {},
    externalController: CanvasPlaybackController? = null,
    onFrameColors: ((List<Color>) -> Unit)? = null,
) {
    val controller = externalController
        ?: rememberCanvasPlaybackController(
            primaryUrl = primaryUrl,
            fallbackUrl = fallbackUrl,
            isPlaying = isPlaying,
            onReadyChange = onReadyChange,
        )

    if (externalController != null) {
        val currentOnReadyChange by rememberUpdatedState(onReadyChange)
        LaunchedEffect(controller.isVideoReady) {
            currentOnReadyChange(controller.isVideoReady)
        }
        DisposableEffect(controller) {
            onDispose {
                currentOnReadyChange(false)
            }
        }
    }

    val player = controller.player ?: return
    val currentPlayer by rememberUpdatedState(player)
    val currentOnFrameColors by rememberUpdatedState(onFrameColors)

    var activeSurface by remember { mutableStateOf<Surface?>(null) }
    var textureView by remember { mutableStateOf<TextureView?>(null) }
    var aspectLayout by remember { mutableStateOf<AspectRatioFrameLayout?>(null) }

    DisposableEffect(player, aspectLayout) {
        val layout = aspectLayout
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                layout?.let { applyVideoSize(it, videoSize) }
            }
        }
        layout?.let { applyVideoSize(it, player.videoSize) }
        activeSurface?.takeIf { it.isValid }?.let {
            player.setVideoSurface(it)
            controller.onSurfaceAttached()
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            activeSurface?.let { player.clearVideoSurface(it) }
            controller.onSurfaceDetached()
        }
    }

    val sampler = remember { VideoFrameSampler(SampleSize) }
    DisposableEffect(sampler) {
        onDispose { sampler.recycle() }
    }
    val pixels = remember { IntArray(SampleSize * SampleSize) }

    LaunchedEffect(controller.isVideoReady, onFrameColors != null, isPlaying) {
        if (!controller.isVideoReady || onFrameColors == null) return@LaunchedEffect
        do {
            if (sampler.read(activeSurface, textureView)) {
                val tones = withContext(Dispatchers.Default) {
                    sampler.bitmap.getPixels(pixels, 0, SampleSize, 0, 0, SampleSize, SampleSize)
                    extractAmbientTones(pixels, SampleSize, SampleSize)
                }
                currentOnFrameColors?.invoke(tones)
            }
            if (!isPlaying) break
            delay(SampleIntervalMs.milliseconds)
        } while (isActive)
    }

    val alpha by animateFloatAsState(
        targetValue = if (controller.isVideoReady) 1f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "canvasAlpha",
    )

    AndroidView(
        factory = { context ->
            val container = FrameLayout(context).apply {
                clipChildren = true
                clipToPadding = true
            }
            val aspect = AspectRatioFrameLayout(context).apply {
                this.resizeMode = resizeMode
            }
            val texture = TextureView(context).apply {
                isOpaque = false
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(
                        surfaceTexture: SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) {
                        activeSurface?.let { old ->
                            currentPlayer.clearVideoSurface(old)
                            old.release()
                        }
                        val surface = Surface(surfaceTexture)
                        activeSurface = surface
                        currentPlayer.setVideoSurface(surface)
                        controller.onSurfaceAttached()
                    }

                    override fun onSurfaceTextureSizeChanged(
                        surfaceTexture: SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) = Unit

                    override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
                        val surface = activeSurface
                        activeSurface = null
                        if (surface != null) {
                            currentPlayer.clearVideoSurface(surface)
                            surface.release()
                            controller.onSurfaceDetached()
                        }
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit
                }
            }
            aspect.addView(
                texture,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
            container.addView(
                aspect,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER,
                ),
            )
            aspectLayout = aspect
            textureView = texture
            container
        },
        update = {
            aspectLayout?.resizeMode = resizeMode
        },
        modifier = modifier.alpha(alpha),
    )
}

private fun applyVideoSize(layout: AspectRatioFrameLayout, videoSize: VideoSize) {
    if (videoSize.width > 0 && videoSize.height > 0) {
        layout.setAspectRatio((videoSize.width * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat())
    }
}
