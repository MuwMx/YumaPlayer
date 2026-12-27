/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.player_0

import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.launch
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.player.player_0.scoped.PlayerSheetPredictiveBackHandler
import re.muwmix.yuma.ui.player.player_0.scoped.SheetVerticalDragGestureHandler
import re.muwmix.yuma.ui.state.PlayerSheetState
import re.muwmix.yuma.ui.state.PlayerUiState

internal class PlayerSheetGestures(
    val dragHandler: SheetVerticalDragGestureHandler,
    val miniDismissGestureHandler: MiniPlayerDismissGestureHandler,
)

@Composable
internal fun rememberPlayerSheetGestures(
    motionScope: PlayerSheetMotionScope,
    state: PlayerUiState,
    onAction: (PlayerAction) -> Unit,
    onCloseLyricsClick: () -> Unit,
    view: View,
    hapticFeedbackEnabled: Boolean,
): PlayerSheetGestures {
    val currentMotionScope by rememberUpdatedState(motionScope)
    val currentOnAction by rememberUpdatedState(onAction)
    val currentOnCloseLyricsClick by rememberUpdatedState(onCloseLyricsClick)

    val miniDismissGestureHandler = rememberMiniPlayerDismissGestureHandler(
        scope = motionScope.scope,
        density = motionScope.density,
        hapticView = view,
        hapticFeedbackEnabled = hapticFeedbackEnabled,
        offsetAnimatable = motionScope.offsetAnimatable,
        screenWidthPx = motionScope.screenWidthPx,
        onDismissPlaylistAndShowUndo = { currentOnAction(PlayerAction.Dismiss) }
    )

    val dragHandler = remember(
        motionScope.scope,
        motionScope.velocityTracker,
        motionScope.motionController,
        motionScope.expansionFraction,
        motionScope.translationY,
        motionScope.lyricsFraction,
        motionScope.queueFraction,
        motionScope.visualOvershootScaleY
    ) {
        SheetVerticalDragGestureHandler(
            scope = motionScope.scope,
            velocityTracker = motionScope.velocityTracker,
            densityProvider = { currentMotionScope.density },
            sheetMotionController = motionScope.motionController,
            playerContentExpansionFraction = motionScope.expansionFraction,
            currentSheetTranslationY = motionScope.translationY,
            lyricsFraction = motionScope.lyricsFraction,
            queueFraction = motionScope.queueFraction,
            expandedYProvider = { currentMotionScope.expandedY },
            collapsedYProvider = { currentMotionScope.collapsedY },
            miniHeightPxProvider = { currentMotionScope.miniHeightPx },
            screenHeightPxProvider = { currentMotionScope.screenHeightPx },
            screenWidthPxProvider = { currentMotionScope.screenWidthPx },
            currentSheetStateProvider = { currentMotionScope.currentSheetState },
            visualOvershootScaleY = motionScope.visualOvershootScaleY,
            onDraggingChange = {},
            onDraggingPlayerAreaChange = {},
            onAnimateSheet = { targetExpanded, spec, velocity ->
                val latestMotionScope = currentMotionScope
                latestMotionScope.motionController.animateTo(
                    targetExpanded = targetExpanded,
                    canExpand = true,
                    collapsedY = latestMotionScope.collapsedY,
                    animationSpec = spec ?: spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
                    initialVelocity = velocity
                )
            },
            onExpandSheetState = { currentMotionScope.currentSheetState = PlayerSheetState.EXPANDED },
            onCollapseSheetState = { currentMotionScope.currentSheetState = PlayerSheetState.COLLAPSED },
            onExpandLyrics = {
                currentOnAction(PlayerAction.Lyrics)
            },
            onCollapseLyrics = {
                currentOnCloseLyricsClick()
            },
            onExpandQueue = {
                currentMotionScope.onOpenQueue()
            },
            onCollapseQueue = {
                currentMotionScope.onCloseQueueClick()
            }
        )
    }

    BackHandler(
        enabled = state.isLyricsVisible || state.isQueueVisible
    ) {
        if (motionScope.lyricsFraction.value > 0.01f || state.isLyricsVisible) {
            motionScope.scope.launch {
                motionScope.lyricsFraction.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
            }
            currentOnCloseLyricsClick()
        }
        if (motionScope.queueFraction.value > 0.01f || state.isQueueVisible) {
            motionScope.handleCloseQueue()
        }
    }

    PlayerSheetPredictiveBackHandler(
        enabled = motionScope.currentSheetState == PlayerSheetState.EXPANDED && !state.isLyricsVisible && !state.isQueueVisible,
        currentSheetState = motionScope.currentSheetState,
        predictiveBackFractionValue = motionScope.predictiveBackProgress,
        onPredictiveBackFractionChanged = { motionScope.predictiveBackProgress = it },
        sheetCollapsedTargetY = motionScope.collapsedY,
        sheetExpandedTargetY = motionScope.expandedY,
        sheetMotionController = motionScope.motionController,
        animationDurationMs = 300,
        onSwipeEdgeChanged = {},
        onCollapse = {
            motionScope.collapse()
        },
        onExpand = {
            motionScope.expand()
        },
        registrationKey = motionScope.currentSheetState
    )

    return remember(dragHandler, miniDismissGestureHandler) {
        PlayerSheetGestures(
            dragHandler = dragHandler,
            miniDismissGestureHandler = miniDismissGestureHandler
        )
    }
}

@Composable
internal fun PlayerSheetGestures(
    motionScope: PlayerSheetMotionScope,
    state: PlayerUiState,
    onAction: (PlayerAction) -> Unit,
    onCloseLyricsClick: () -> Unit,
    view: View,
    hapticFeedbackEnabled: Boolean,
): PlayerSheetGestures = rememberPlayerSheetGestures(
    motionScope = motionScope,
    state = state,
    onAction = onAction,
    onCloseLyricsClick = onCloseLyricsClick,
    view = view,
    hapticFeedbackEnabled = hapticFeedbackEnabled,
)
