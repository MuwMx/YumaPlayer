/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.video

import android.graphics.Outline
import android.view.LayoutInflater
import android.view.View
import android.view.ViewOutlineProvider
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.VideoResizeMode
import re.muwmix.yuma.playback.video.VideoModeState
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import timber.log.Timber

private const val DEFAULT_VIDEO_ASPECT_RATIO = 16f / 9f

/**
 * Single-player music video surface adapted from Metrolist's MusicVideoSurface
 * and styled with Yuma Design System (YDS 2.2) tokens.
 *
 * Attaches directly to Yuma's main [Player] (which plays a merged video+audio
 * MediaSource in Video mode and pure audio in Song mode), eliminating dual-player
 * drift polling and decoder seek/flush loops.
 */
@OptIn(UnstableApi::class)
@Composable
fun YouTubeVideoPlayer(
    player: Player?,
    videoModeState: VideoModeState,
    coverUrl: String?,
    isPlaying: Boolean,
    resizeMode: VideoResizeMode,
    keepScreenOn: Boolean,
    isVisible: Boolean,
    onRetry: () -> Unit,
    onSwitchToSong: () -> Unit,
    onAction: (PlayerAction) -> Unit,
    onToggleFullscreen: (() -> Unit)? = null,
    cornerRadius: Dp = 24.dp,
    isFullscreen: Boolean = false,
    showOverlays: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current

    val activeStream = videoModeState as? VideoModeState.Active
    val initialVideoSize = remember(player, activeStream?.streamUrl) { player?.videoSize }
    val initialReady =
        remember(player, activeStream?.streamUrl) {
            player != null &&
                activeStream != null &&
                player.playbackState == Player.STATE_READY &&
                (initialVideoSize?.width ?: 0) > 0 &&
                (initialVideoSize?.height ?: 0) > 0
        }

    var hasFirstFrame by remember(activeStream?.streamUrl) { mutableStateOf(initialReady) }
    var hasVideoDimensions by remember(activeStream?.streamUrl) {
        mutableStateOf((initialVideoSize?.width ?: 0) > 0 && (initialVideoSize?.height ?: 0) > 0)
    }
    var playbackState by remember(activeStream?.streamUrl) {
        mutableIntStateOf(player?.playbackState ?: Player.STATE_IDLE)
    }
    var videoAspectRatio by remember(activeStream?.streamUrl) {
        mutableStateOf(
            initialVideoSize
                ?.takeIf { it.width > 0 && it.height > 0 }
                ?.let { (it.width * it.pixelWidthHeightRatio) / it.height }
                ?: activeStream?.let {
                    if (it.width > 0 && it.height > 0) it.width.toFloat() / it.height.toFloat() else null
                },
        )
    }
    var playbackError by remember(activeStream?.streamUrl) { mutableStateOf<String?>(null) }
    var playerView by remember { mutableStateOf<PlayerView?>(null) }

    DisposableEffect(player, lifecycleOwner, isVisible, activeStream?.streamUrl) {
        if (player == null) {
            onDispose { playerView?.player = null }
        } else {
            val listener =
                object : Player.Listener {
                    override fun onRenderedFirstFrame() {
                        hasFirstFrame = true
                        playbackError = null
                    }

                    override fun onPlaybackStateChanged(state: Int) {
                        playbackState = state
                        if (state == Player.STATE_READY) {
                            playbackError = null
                        }
                    }

                    override fun onVideoSizeChanged(videoSize: VideoSize) {
                        if (videoSize.width > 0 && videoSize.height > 0) {
                            hasVideoDimensions = true
                            val ar = (videoSize.width * videoSize.pixelWidthHeightRatio) / videoSize.height
                            if (ar.isFinite() && ar > 0f) videoAspectRatio = ar
                        }
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        hasFirstFrame = false
                        hasVideoDimensions = false
                        playbackError = null
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Timber.tag("YouTubeVideoPlayer").w(error, "Single-player video error")
                        hasFirstFrame = false
                        playbackError = error.localizedMessage ?: "Video playback error"
                    }
                }

            val lifecycleObserver =
                LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> {
                            if (isVisible && activeStream != null) {
                                playerView?.player = player
                            }
                        }

                        Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> {
                            // Detach surface only; main player keeps playing audio in background
                            playerView?.player = null
                        }

                        else -> Unit
                    }
                }

            player.addListener(listener)
            lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
            onDispose {
                player.removeListener(listener)
                lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
                playerView?.player = null
            }
        }
    }

    val effectiveCornerRadius = if (isFullscreen) 0.dp else cornerRadius
    val outlineProvider =
        remember(effectiveCornerRadius, density) {
            RoundedCornerOutlineProvider(with(density) { effectiveCornerRadius.toPx() })
        }
    val targetResizeMode =
        when (resizeMode) {
            VideoResizeMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            VideoResizeMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        }
    val isVideoReady =
        activeStream != null &&
            (hasFirstFrame || (hasVideoDimensions && playbackState == Player.STATE_READY))
    val videoAlpha by animateFloatAsState(
        targetValue = if (isVideoReady) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "musicVideoFade",
    )
    val shape = RoundedCornerShape(effectiveCornerRadius)
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val resolvedAspectRatio = (videoAspectRatio ?: DEFAULT_VIDEO_ASPECT_RATIO).coerceIn(1f, 2.39f)

    // Inline FIT mode hugs the real video aspect ratio with rounded corners and zero black bars,
    // leaving the existing full-player background untouched behind the card.
    val cardModifier =
        if (isFullscreen) {
            Modifier
                .fillMaxSize()
                .background(colorScheme.scrim)
        } else {
            val sizeModifier =
                if (resizeMode == VideoResizeMode.FIT) {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(resolvedAspectRatio)
                } else {
                    Modifier.fillMaxSize()
                }
            sizeModifier
                .clip(shape)
                .background(colorScheme.scrim)
                .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
        }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = cardModifier,
            contentAlignment = Alignment.Center,
        ) {
            if (activeStream != null && player != null) {
                Box(
                    modifier =
                        Modifier
                            .then(
                                if (isFullscreen && resizeMode == VideoResizeMode.FIT) {
                                    Modifier
                                        .wrapContentSize()
                                        .aspectRatio(videoAspectRatio ?: DEFAULT_VIDEO_ASPECT_RATIO)
                                } else {
                                    Modifier.fillMaxSize()
                                },
                            ).clip(shape),
                ) {
                    // Keep AndroidView at alpha = 1f so TextureView never stalls on MIUI/MediaTek;
                    // cover art overlay fades out above it once the first frame renders.
                    AndroidView(
                        factory = { ctx ->
                            (LayoutInflater.from(ctx).inflate(R.layout.music_video_player_view, null, false) as PlayerView).also {
                                playerView = it
                            }
                        },
                        update = { view ->
                            view.keepScreenOn = keepScreenOn && isPlaying && isVisible
                            if (view.resizeMode != targetResizeMode) {
                                view.resizeMode = targetResizeMode
                            }
                            if (view.outlineProvider !== outlineProvider) {
                                view.outlineProvider = outlineProvider
                                view.clipToOutline = !isFullscreen
                                view.invalidateOutline()
                            }
                            val attachPlayer =
                                player.takeIf {
                                    isVisible &&
                                        lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                                }
                            if (view.player !== attachPlayer) {
                                view.player = attachPlayer
                            }
                        },
                        onRelease = { view ->
                            view.player = null
                            if (playerView === view) playerView = null
                        },
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .clip(shape),
                    )
                }
            }

            if (videoAlpha < 1f && !coverUrl.isNullOrBlank()) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .alpha(1f - videoAlpha),
                )
            }

            if (videoModeState is VideoModeState.Resolving || (activeStream != null && !isVideoReady && playbackError == null)) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(colorScheme.scrim.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = colorScheme.primary,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }

            val errorMsg = (videoModeState as? VideoModeState.Error)?.message ?: playbackError
            if (errorMsg != null) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(colorScheme.scrim.copy(alpha = 0.72f))
                            .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = stringResource(R.string.video_unavailable),
                        color = colorScheme.onSurface,
                        style = typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.primaryContainer,
                            modifier = Modifier.clickable(onClick = onRetry),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.video_retry),
                                    color = colorScheme.onPrimaryContainer,
                                    style = typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                            modifier = Modifier.clickable(onClick = onSwitchToSong),
                        ) {
                            Text(
                                text = stringResource(R.string.song_mode),
                                color = colorScheme.onSurface,
                                style = typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }

            if (isVideoReady && showOverlays && !isFullscreen) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.48f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                ) {
                    Text(
                        text = "${activeStream.qualityLabel} · ${stringResource(R.string.video_opus_audio_badge)}",
                        color = Color.White,
                        style = typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }

                if (onToggleFullscreen != null) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.48f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        modifier =
                            Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp),
                    ) {
                        IconButton(
                            onClick = onToggleFullscreen,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fullscreen,
                                contentDescription = stringResource(R.string.video_fullscreen),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private class RoundedCornerOutlineProvider(
    private val radiusPx: Float,
) : ViewOutlineProvider() {
    override fun getOutline(view: View, outline: Outline) {
        outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
    }
}
