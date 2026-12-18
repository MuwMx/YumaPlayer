/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.flow.StateFlow
import re.muwmix.yuma.constants.FloatingToolbarHorizontalPadding
import re.muwmix.yuma.playback.video.YouTubeVideoSessions
import re.muwmix.yuma.ui.component.LikeBurstState
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.player.player_0.scoped.FullPlayerVisualState
import re.muwmix.yuma.ui.player.player_0.scoped.SheetVerticalDragGestureHandler
import re.muwmix.yuma.ui.player.player_0.sett.PlayerMenuScreen
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.state.QueueUiState
import re.muwmix.yuma.ui.state.UpdateState

@Composable
internal fun UnifiedPlayerSheetLayers(
    state: PlayerUiState,
    queueState: QueueUiState,
    updateState: UpdateState,
    likeBurst: LikeBurstState? = null,
    miniHorizontalInset: Dp = FloatingToolbarHorizontalPadding,
    expansionFractionProvider: () -> Float,
    lyricsFractionProvider: () -> Float,
    queueFractionProvider: () -> Float,
    isPreparingLyricsProvider: () -> Boolean = { false },
    isPreparingQueueProvider: () -> Boolean = { false },
    playbackProgress: StateFlow<Long>,
    fullPlayerVisualState: FullPlayerVisualState,
    onAction: (PlayerAction) -> Unit,
    onCloseLyricsClick: () -> Unit,
    onCloseQueueClick: () -> Unit = {},
    onMoreQueueClick: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onMoreLyricsClick: () -> Unit,
    onSearchLyricsClick: () -> Unit,
    onCollapseClick: () -> Unit,
    onExpandClick: () -> Unit,
    onSeek: (Float) -> Unit,
    onBackgroundStyleChanged: (Boolean) -> Unit,
    onImmersiveChanged: (Boolean) -> Unit,
    onOpenSettingsMenu: (PlayerMenuScreen) -> Unit,
    modifier: Modifier = Modifier,
    onSeekStarted: () -> Unit,
    dragHandler: SheetVerticalDragGestureHandler? = null,
    onBadgeClick: () -> Unit = {},
    canvasState: PlayerCanvasState = rememberPlayerCanvasState(state.trackUrl, state.title, state.artist),
    onMoreButtonBoundsChanged: (Rect) -> Unit = {},
) {
    val density = LocalDensity.current.density

    val isVideoActive by remember {
        derivedStateOf {
            val session = YouTubeVideoSessions.showing
            session != null &&
                session.hasFrame &&
                session.failures == 0 &&
                expansionFractionProvider() > 0.95f
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val f = expansionFractionProvider().coerceIn(0f, 1f)
                    val bgProgress = FastOutSlowInEasing.transform(((f - 0.08f) / 0.42f).coerceIn(0f, 1f))
                    alpha = bgProgress
                }
        ) {
            PlayerBackgroundLayers(
                state = state,
                canvasState = canvasState,
                expansionFractionProvider = expansionFractionProvider,
                lyricsFractionProvider = lyricsFractionProvider,
                queueFractionProvider = queueFractionProvider,
                isVideoActive = isVideoActive,
                onColorsExtracted = { vibrant, darkMuted, gradient ->
                    onAction(PlayerAction.UpdateColors(vibrant, darkMuted, gradient))
                },
                likeBurst = likeBurst,
                onAction = onAction,
            )
        }

        val isMiniPlayerVisible by remember {
            derivedStateOf { expansionFractionProvider() < 0.05f }
        }

        val showMiniPlayer by remember {
            derivedStateOf { expansionFractionProvider() < 1f }
        }

        if (showMiniPlayer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val fraction = expansionFractionProvider()
                        alpha = (1f - (fraction / 0.35f)).coerceIn(0f, 1f)
                    }
                    .padding(horizontal = miniHorizontalInset)
            ) {
                MiniPlayerContentInternal(
                    state = state,
                    expansionFractionProvider = expansionFractionProvider,
                    playbackProgress = playbackProgress,
                    onAction = onAction,
                    onMediaAreaClick = onExpandClick,
                    isVisible = isMiniPlayerVisible
                )
            }
        }

        val hasTrack by remember(state.title) {
            derivedStateOf { state.title.isNotEmpty() }
        }

        if (hasTrack) {
            val isFullPlayerPlaced = remember {
                derivedStateOf { expansionFractionProvider() > 0.005f }
            }

            var contentEverShown by remember { mutableStateOf(false) }
            if (!contentEverShown && isFullPlayerPlaced.value) {
                SideEffect { contentEverShown = true }
            }

            val isFullPlayerVisible by remember {
                derivedStateOf {
                    expansionFractionProvider() > 0.005f && maxOf(lyricsFractionProvider(), queueFractionProvider()) < 1f
                }
            }

            if (contentEverShown || isFullPlayerPlaced.value) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) {
                                if (isFullPlayerPlaced.value) {
                                    placeable.place(0, 0)
                                }
                            }
                        }
                        .graphicsLayer {
                            val lyricsFraction = lyricsFractionProvider().coerceIn(0f, 1f)
                            val expansionFraction = expansionFractionProvider().coerceIn(0f, 1f)
                            val controlsProgress = FastOutSlowInEasing.transform(
                                ((expansionFraction - 0.25f) / 0.55f).coerceIn(0f, 1f)
                            )

                            alpha = controlsProgress * (1f - lyricsFraction)
                            translationY = (1f - controlsProgress) * (32f * density) -
                                    (200f * density * lyricsFraction)
                        }
                ) {
                    FullPlayer(
                        state = state,
                        canvasState = canvasState,
                        playbackProgress = playbackProgress,
                        updateState = updateState,
                        slideOffset = expansionFractionProvider,
                        onCollapseClick = onCollapseClick,
                        onAction = onAction,
                        onSeek = onSeek,
                        onBackgroundStyleChanged = onBackgroundStyleChanged,
                        onOpenSettingsMenu = onOpenSettingsMenu,
                        onOpenQueue = onOpenQueue,
                        onSeekStarted = onSeekStarted,
                        lyricsFractionProvider = lyricsFractionProvider,
                        queueFractionProvider = queueFractionProvider,
                        isVisible = isFullPlayerVisible,
                        likeBurst = likeBurst,
                        onBadgeClick = onBadgeClick,
                        onMoreButtonBoundsChanged = onMoreButtonBoundsChanged,
                    )
                }
            }


            val isLyricsMounted by remember {
                derivedStateOf { lyricsFractionProvider() > 0.001f || isPreparingLyricsProvider() }
            }

            if (isLyricsMounted) {
                PlayerLyricsLayer(
                    state = state,
                    lyricsFractionProvider = lyricsFractionProvider,
                    playbackProgress = playbackProgress,
                    onAction = onAction,
                    onCloseLyricsClick = onCloseLyricsClick,
                    onMoreLyricsClick = onMoreLyricsClick,
                    onSearchLyricsClick = onSearchLyricsClick,
                    onSeek = onSeek,
                    onSeekStarted = onSeekStarted,
                    dragHandler = dragHandler,
                )
            }

            val isQueueMounted by remember {
                derivedStateOf { queueFractionProvider() > 0.001f || isPreparingQueueProvider() }
            }

            if (isQueueMounted) {
                PlayerQueueLayer(
                    state = state,
                    queueState = queueState,
                    queueFractionProvider = queueFractionProvider,
                    onAction = onAction,
                    onCloseQueueClick = onCloseQueueClick,
                    onMoreQueueClick = onMoreQueueClick,
                    dragHandler = dragHandler,
                )
            }
        }
    }
}
