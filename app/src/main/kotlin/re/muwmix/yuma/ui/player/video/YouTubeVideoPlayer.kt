/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.video

import android.graphics.Outline
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
import kotlinx.coroutines.delay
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

@Composable
fun FullscreenYouTubeVideoDialog(
    player: Player?,
    videoModeState: VideoModeState,
    coverUrl: String?,
    title: String,
    isPlaying: Boolean,
    resizeMode: VideoResizeMode,
    keepScreenOn: Boolean,
    onRetry: () -> Unit,
    onAction: (PlayerAction) -> Unit,
    onSwitchToSong: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val activeStream = videoModeState as? VideoModeState.Active
    var controlsVisible by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(player?.currentPosition?.coerceAtLeast(0L) ?: 0L) }
    var durationMs by remember { mutableLongStateOf(player?.duration?.coerceAtLeast(0L) ?: 0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(player) {
        while (true) {
            if (player != null && !isScrubbing) {
                positionMs = player.currentPosition.coerceAtLeast(0L)
                durationMs = player.duration.coerceAtLeast(0L)
            }
            delay(500L)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, isScrubbing) {
        if (controlsVisible && isPlaying && !isScrubbing) {
            delay(4000L)
            controlsVisible = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        val dialogView = LocalView.current
        DisposableEffect(dialogView) {
            val window = (dialogView.parent as? DialogWindowProvider)?.window
            val controller =
                window?.let { win ->
                    WindowCompat.setDecorFitsSystemWindows(win, false)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        win.attributes =
                            win.attributes.apply {
                                layoutInDisplayCutoutMode =
                                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                            }
                    }
                    WindowCompat.getInsetsController(win, dialogView).apply {
                        systemBarsBehavior =
                            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        hide(WindowInsetsCompat.Type.systemBars())
                    }
                }
            onDispose {
                controller?.show(WindowInsetsCompat.Type.systemBars())
            }
        }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(colorScheme.scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { controlsVisible = !controlsVisible },
        ) {
            YouTubeVideoPlayer(
                player = player,
                videoModeState = videoModeState,
                coverUrl = coverUrl,
                isPlaying = isPlaying,
                resizeMode = resizeMode,
                keepScreenOn = keepScreenOn,
                isVisible = true,
                onRetry = onRetry,
                onSwitchToSong = {
                    onDismiss()
                    onSwitchToSong()
                },
                onAction = onAction,
                onToggleFullscreen = null,
                cornerRadius = 0.dp,
                isFullscreen = true,
                showOverlays = controlsVisible,
                modifier = Modifier.fillMaxSize(),
            )

            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(220)),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent),
                                ),
                            ).displayCutoutPadding()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.52f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.video_exit_fullscreen),
                                tint = Color.White,
                            )
                        }
                    }
                    Text(
                        text = title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (activeStream != null) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.52f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        ) {
                            Text(
                                text = "${activeStream.qualityLabel} · ${stringResource(R.string.video_opus_audio_badge)}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(220)),
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                                ),
                            ).displayCutoutPadding()
                            .padding(horizontal = 24.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val safeDuration = durationMs.coerceAtLeast(1L)
                    val displayPos = if (isScrubbing) scrubPositionMs.toLong() else positionMs.coerceIn(0L, safeDuration)

                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.48f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = formatVideoTimeMs(displayPos),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Slider(
                                value = displayPos.toFloat(),
                                valueRange = 0f..safeDuration.toFloat(),
                                onValueChange = {
                                    isScrubbing = true
                                    scrubPositionMs = it
                                },
                                onValueChangeFinished = {
                                    val target = scrubPositionMs.toLong().coerceIn(0L, safeDuration)
                                    player?.seekTo(target)
                                    positionMs = target
                                    isScrubbing = false
                                },
                                colors =
                                    SliderDefaults.colors(
                                        thumbColor = colorScheme.primary,
                                        activeTrackColor = colorScheme.primary,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                                    ),
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = formatVideoTimeMs(durationMs),
                                color = Color.White.copy(alpha = 0.72f),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }

                    // Yuma-native M3 Expressive pill transport bar
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.56f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { onAction(PlayerAction.SkipPrevious) }) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = stringResource(R.string.video_previous),
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.primary,
                                modifier = Modifier.size(54.dp),
                            ) {
                                IconButton(
                                    onClick = { onAction(PlayerAction.PlayPause) },
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription =
                                            stringResource(if (isPlaying) R.string.video_pause else R.string.play),
                                        tint = colorScheme.onPrimary,
                                        modifier = Modifier.size(32.dp),
                                    )
                                }
                            }
                            IconButton(onClick = { onAction(PlayerAction.Next) }) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = stringResource(R.string.video_next),
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatVideoTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
}

private class RoundedCornerOutlineProvider(
    private val radiusPx: Float,
) : ViewOutlineProvider() {
    override fun getOutline(view: View, outline: Outline) {
        outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
    }
}
