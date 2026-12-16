/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import re.muwmix.yuma.R
import re.muwmix.yuma.playback.video.YouTubeVideoModeState
import re.muwmix.yuma.playback.video.YouTubeVideoSessions
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.glass.glassRoot
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.state.QueueUiState
import re.muwmix.yuma.ui.theme.LocalArchiveTuneFontFamily

private const val MODE_AUTO_CAP = 1080
private const val MODE_FILL_MAX_LOSS = 0.3f
private const val SEEK_STEP_MS = 10_000L
private const val PANE_DIM = 0.18f
private const val PANE_FADE_SHARE = 0.55f

@Composable
internal fun VideoModeLayout(
    state: VideoModeState,
    uiState: PlayerUiState,
    queueState: QueueUiState,
    resolved: ResolvedTrackVideo,
    glass: GlassState,
    ambient: VideoAmbientState,
    positionProvider: () -> Long,
    controls: () -> Float,
    fit: () -> Float,
    onSeek: (Long) -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onQueueAction: (PlayerAction) -> Unit,
    onExitFullscreen: () -> Unit,
) {
    val context = LocalContext.current
    val autoCap = remember(context) { YouTubeVideoModeState.computeAutoCap(context).coerceAtLeast(MODE_AUTO_CAP) }
    val omv = resolved.omv
    val streams = resolved.streams
    val session = YouTubeVideoSessions.showing?.takeIf { it.videoId == omv?.targetVideoId }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(Brush.horizontalGradient(listOf(ambient.backLeft.value, ambient.backRight.value)))
            },
    ) {
        val frame = remember(maxWidth, maxHeight) { VideoFrame(maxWidth, maxHeight) }
        val density = LocalDensity.current
        val slidePx = with(density) { frame.videoSlide.toPx() }
        val paneShift = with(density) { frame.paneWidth.toPx() } / 2f
        val regularMounted by remember { derivedStateOf { state.pane.value < 0.999f || state.paneDragging } }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .videoGestures(
                    state = state,
                    frame = frame,
                    onCollapse = onExitFullscreen,
                    onSeek = { forward ->
                        val duration = uiState.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                        val to = (positionProvider() + if (forward) SEEK_STEP_MS else -SEEK_STEP_MS).coerceIn(0L, duration)
                        onSeek(to)
                        state.flashSeek(forward)
                    },
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = -slidePx * state.pane.value }
                    .glassRoot(glass, isActive = { state.paneMounted })
                    .drawWithContent {
                        drawContent()
                        val p = state.pane.value
                        if (p < 0.002f) return@drawWithContent
                        drawRect(Color.Black.copy(alpha = PANE_DIM * p))
                        val fadeEnd = size.width
                        val fadeStart = fadeEnd - paneShift * 2f * PANE_FADE_SHARE
                        val edge = ambient.backRight.value
                        drawRect(
                            Brush.horizontalGradient(
                                0f to edge.copy(alpha = 0f),
                                1f to edge.copy(alpha = p),
                                startX = fadeStart,
                                endX = fadeEnd,
                            ),
                            topLeft = Offset(fadeStart, 0f),
                        )
                    },
            ) {
                if (omv != null && streams != null) {
                    YouTubeVideoSurface(
                        videoId = omv.targetVideoId,
                        streams = streams,
                        positionMap = omv.positionMap,
                        lyricsOffsetMs = uiState.lyricsSyncOffset.toLong(),
                        isPlaying = uiState.isPlaying,
                        isOverlayVisible = false,
                        slideOffset = { 1f },
                        queueFractionProvider = { 0f },
                        lyricsFractionProvider = { 0f },
                        autoCap = autoCap,
                        maxLossProvider = { (1f - fit()) * MODE_FILL_MAX_LOSS },
                        onAmbient = ambient::follow,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            val loading = ((omv == null && uiState.trackUrl.isNotBlank()) ||
                (omv != null && streams == null && resolved.isEnabled) ||
                (session != null && (!session.hasFrame || session.isStalled))) && (session?.failures ?: 0) == 0
            VideoLoadingIndicator(
                loading = loading && uiState.isPlaying,
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer { translationX = -paneShift * state.pane.value },
            )
            if (omv == null) {
                Text(
                    text = stringResource(R.string.video_mode_no_video),
                    color = Color.White.copy(alpha = 0.75f),
                    fontFamily = LocalArchiveTuneFontFamily.current,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 40.dp)
                        .graphicsLayer {
                            alpha = 1f - controls()
                            translationX = -paneShift * state.pane.value
                        },
                )
            }

            val paneBackdropVisible by remember { derivedStateOf { state.paneMounted && state.pane.value > 0.001f } }
            val paneContentVisible by remember {
                derivedStateOf { state.paneMounted && (state.pane.value > 0.001f || state.paneDragging) }
            }
            if (paneBackdropVisible) {
                VideoPaneBackdrop(glass = glass, frame = frame, state = state, tint = ambient.pane)
            }
            if (paneContentVisible) {
                VideoPaneContent(
                    frame = frame,
                    state = state,
                    lyricsSyncOffset = uiState.lyricsSyncOffset,
                    queueState = queueState,
                    onQueueAction = onQueueAction,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val c = controls()
                        if (c < 0.002f) return@drawBehind
                        drawRect(Color.Black.copy(alpha = 0.2f * c))
                        drawRect(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.4f * c),
                                0.3f to Color.Transparent,
                                0.6f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.55f * c),
                            ),
                        )
                    },
            )

            if (regularMounted) {
                VideoRegularLyrics(
                    trackId = uiState.trackUrl,
                    lyricsSyncOffset = uiState.lyricsSyncOffset,
                    isPlaying = uiState.isPlaying,
                    frame = frame,
                    state = state,
                    controls = controls,
                    positionProvider = positionProvider,
                )
            }

            VideoSeekFlash(frame = frame, state = state)
            VideoTopBar(
                title = uiState.title,
                artist = uiState.artist,
                thumbnailUrl = uiState.coverUrl,
                frame = frame,
                state = state,
                controls = controls,
                onClose = onExitFullscreen,
                onExitFullScreen = onExitFullscreen,
            )
            VideoTransport(
                state = state,
                controls = controls,
                isPlaying = uiState.isPlaying,
                onPrevious = onPrevious,
                onPlayPause = onPlayPause,
                onNext = onNext,
            )
            VideoSeekRow(
                frame = frame,
                state = state,
                controls = controls,
                trackKey = uiState.trackUrl,
                accentColor = Color(uiState.vibrantColor),
                durationMs = uiState.durationMs,
                isPlaying = uiState.isPlaying,
                positionProvider = positionProvider,
                onSeek = onSeek,
                onChevron = { state.menuOpen = true },
            )
            VideoPaneHandle(frame = frame, state = state)
        }
    }
}
