/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.constants.FloatingToolbarHorizontalPadding
import re.muwmix.yuma.ui.player.host.PlayerDockGeometry
import re.muwmix.yuma.ui.player.player_0.scoped.FullPlayerVisualState
import re.muwmix.yuma.ui.player.player_0.scoped.SheetMotionController
import re.muwmix.yuma.ui.player.player_0.scoped.SheetVisualState
import re.muwmix.yuma.ui.player.player_0.scoped.rememberFullPlayerVisualState
import re.muwmix.yuma.ui.player.player_0.scoped.rememberSheetVisualState
import re.muwmix.yuma.ui.state.PlayerSheetState
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.theme.YdsInsets

private val TapSheetAnimationSpec: AnimationSpec<Float> = spring(
    dampingRatio = 0.94f,
    stiffness = 120f,
)

@Stable
internal class PlayerSheetMotionScope(
    val density: Density,
    val screenHeightDp: Dp,
    val screenHeightPx: Float,
    val screenWidthDp: Dp,
    val screenWidthPx: Float,
    val miniHeightPx: Float,
    val expandedY: Float,
    val collapsedY: Float,
    val scope: CoroutineScope,
    val mutatorMutex: MutatorMutex,
    val velocityTracker: VelocityTracker,
    val translationY: Animatable<Float, AnimationVector1D>,
    val expansionFraction: Animatable<Float, AnimationVector1D>,
    val visualOvershootScaleY: Animatable<Float, AnimationVector1D>,
    val offsetAnimatable: Animatable<Float, AnimationVector1D>,
    val lyricsFraction: Animatable<Float, AnimationVector1D>,
    val queueFraction: Animatable<Float, AnimationVector1D>,
    val lyricsFractionProvider: () -> Float,
    val queueFractionProvider: () -> Float,
    val isPreparingLyricsProvider: () -> Boolean,
    val isPreparingQueueProvider: () -> Boolean,
    val motionController: SheetMotionController,
    val sheetVisualState: SheetVisualState,
    val fullPlayerVisualState: FullPlayerVisualState,
    private val currentSheetStateState: MutableState<PlayerSheetState>,
    private val predictiveBackProgressState: MutableState<Float>,
    private val isSheetSettlingState: MutableState<Boolean>,
    val handleOpenQueue: () -> Unit,
    val handleCloseQueue: () -> Unit,
    val onOpenQueue: () -> Unit,
    val onCloseQueueClick: () -> Unit,
    private val animationsDisabled: Boolean = false,
) {
    private val tapAnimationSpec: AnimationSpec<Float>
        get() = if (animationsDisabled) snap() else TapSheetAnimationSpec

    var currentSheetState: PlayerSheetState
        get() = currentSheetStateState.value
        set(value) {
            currentSheetStateState.value = value
        }

    var predictiveBackProgress: Float
        get() = predictiveBackProgressState.value
        set(value) {
            predictiveBackProgressState.value = value
        }

    var isSheetSettling: Boolean
        get() = isSheetSettlingState.value
        private set(value) {
            isSheetSettlingState.value = value
        }

    fun collapse() {
        if (isSheetSettlingState.value) return
        if (currentSheetState == PlayerSheetState.COLLAPSED && expansionFraction.value <= 0.01f) return
        isSheetSettlingState.value = true
        scope.launch {
            try {
                motionController.animateTo(false, true, collapsedY, animationSpec = tapAnimationSpec)
            } finally {
                currentSheetState = PlayerSheetState.COLLAPSED
                isSheetSettlingState.value = false
            }
        }
    }

    fun expand() {
        scope.launch {
            if (isSheetSettlingState.value) return@launch
            isSheetSettlingState.value = true
            try {
                motionController.animateTo(true, true, collapsedY, animationSpec = tapAnimationSpec)
                currentSheetState = PlayerSheetState.EXPANDED
            } finally {
                isSheetSettlingState.value = false
            }
        }
    }
}

@Composable
internal fun rememberPlayerSheetMotionScope(
    state: PlayerUiState,
    maxHeight: Dp,
    maxWidth: Dp,
    bottomBarHeight: Dp,
    useRail: Boolean = false,
    collapsedHorizontalInset: Dp = FloatingToolbarHorizontalPadding,
    density: Density,
    onExpansionFractionChanged: (Float) -> Unit,
    onCloseLyricsClick: () -> Unit,
    onOpenQueue: () -> Unit,
    onCloseQueueClick: () -> Unit,
): PlayerSheetMotionScope {
    val currentState by rememberUpdatedState(state)
    val animationsDisabled = LocalAnimationsDisabled.current
    val currentOnExpansionFractionChanged by rememberUpdatedState(onExpansionFractionChanged)
    val currentOnCloseLyricsClick by rememberUpdatedState(onCloseLyricsClick)
    val currentOnOpenQueue by rememberUpdatedState(onOpenQueue)
    val currentOnCloseQueueClick by rememberUpdatedState(onCloseQueueClick)

    val screenHeightDp = maxHeight
    val screenHeightPx = with(density) { screenHeightDp.toPx() }
    val screenWidthDp = maxWidth
    val screenWidthPx = with(density) { screenWidthDp.toPx() }

    val rawNavBarsPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val safeBottomPadding = if (useRail) rawNavBarsPadding else YdsInsets.safeBottomPadding()
    val miniHeightPx = with(density) { PlayerDockGeometry.miniPlayerHeight.toPx() }

    val expandedY = 0f

    val totalOffsetPx = with(density) {
        PlayerDockGeometry.sheetCollapsedOffset(
            safeBottomPadding = safeBottomPadding,
            bottomBarHeight = bottomBarHeight,
        ).toPx()
    }

    val collapsedY = if (state.trackUrl.isEmpty()) {
        screenHeightPx
    } else {
        screenHeightPx - totalOffsetPx
    }

    val scope = rememberCoroutineScope()
    val mutatorMutex = remember { MutatorMutex() }
    val velocityTracker = remember { VelocityTracker() }

    val currentSheetStateState = remember { mutableStateOf(PlayerSheetState.COLLAPSED) }
    var currentSheetState by currentSheetStateState
    val translationY = remember { Animatable(collapsedY) }
    val expansionFraction = remember { Animatable(0f) }
    val visualOvershootScaleY = remember { Animatable(1f) }
    val predictiveBackProgressState = remember { mutableStateOf(0f) }
    val isSheetSettlingState = remember { mutableStateOf(false) }
    val predictiveBackProgress by predictiveBackProgressState

    val offsetAnimatable = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        snapshotFlow { expansionFraction.value }.collect { fraction ->
            currentOnExpansionFractionChanged(fraction)
        }
    }

    val lyricsFraction = remember { Animatable(0f) }
    val queueFraction = remember { Animatable(0f) }
    val isPreparingLyricsState = remember { mutableStateOf(false) }
    val isPreparingQueueState = remember { mutableStateOf(false) }

    LaunchedEffect(state.isLyricsVisible) {
        if (state.isLyricsVisible) {
            if (lyricsFraction.value <= 0.001f) {
                isPreparingLyricsState.value = true
                try {
                    withFrameNanos { }
                    withFrameNanos { }
                    lyricsFraction.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                    )
                } finally {
                    isPreparingLyricsState.value = false
                }
            } else {
                lyricsFraction.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                )
            }
        } else {
            isPreparingLyricsState.value = false
            lyricsFraction.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
            )
        }
    }

    LaunchedEffect(state.isQueueVisible) {
        if (!state.isQueueVisible) {
            isPreparingQueueState.value = false
            if (queueFraction.targetValue != 0f) {
                queueFraction.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                )
            }
        } else {
            if (queueFraction.value <= 0.001f && !isPreparingQueueState.value) {
                isPreparingQueueState.value = true
                try {
                    withFrameNanos { }
                    withFrameNanos { }
                    queueFraction.animateTo(
                        targetValue = 0.45f,
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                    )
                } finally {
                    isPreparingQueueState.value = false
                }
            } else if (queueFraction.value < 0.05f && queueFraction.targetValue < 0.05f && !isPreparingQueueState.value) {
                queueFraction.animateTo(
                    targetValue = 0.45f,
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                )
            }
        }
    }

    val lyricsFractionProvider = { lyricsFraction.value }
    val queueFractionProvider = { queueFraction.value }
    val isPreparingLyricsProvider = { isPreparingLyricsState.value }
    val isPreparingQueueProvider = { isPreparingQueueState.value }

    val handleOpenQueue: () -> Unit = {
        scope.launch {
            val target = if (queueFraction.value < 0.40f) 0.45f else 1f
            if (queueFraction.value <= 0.001f) {
                if (!isPreparingQueueState.value) {
                    isPreparingQueueState.value = true
                    try {
                        withFrameNanos { }
                        withFrameNanos { }
                        if (currentState.isQueueVisible) {
                            queueFraction.animateTo(
                                targetValue = target,
                                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                    } finally {
                        isPreparingQueueState.value = false
                    }
                }
            } else {
                queueFraction.animateTo(
                    targetValue = target,
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                )
            }
        }
        currentOnOpenQueue()
    }

    val handleCloseQueue: () -> Unit = {
        scope.launch {
            queueFraction.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
            )
        }
        currentOnCloseQueueClick()
    }

    LaunchedEffect(Unit) {
        snapshotFlow { expansionFraction.value }.collect { fraction ->
            if (fraction == 0f) {
                if (currentState.isLyricsVisible) {
                    currentOnCloseLyricsClick()
                }
                if (currentState.isQueueVisible) {
                    currentOnCloseQueueClick()
                }
                if (lyricsFraction.value > 0f) {
                    lyricsFraction.snapTo(0f)
                }
                if (queueFraction.value > 0f) {
                    queueFraction.snapTo(0f)
                }
            }
        }
    }

    val motionController = remember(translationY, expansionFraction, mutatorMutex) {
        SheetMotionController(
            translationY = translationY,
            expansionFraction = expansionFraction,
            mutex = mutatorMutex,
            defaultAnimationSpec = spring(dampingRatio = 0.94f, stiffness = 120f),
            expandedY = expandedY
        )
    }

    LaunchedEffect(collapsedY, motionController) {
        if (currentSheetState == PlayerSheetState.COLLAPSED) {
            if (translationY.value >= screenHeightPx - 1f && collapsedY < screenHeightPx) {
                translationY.animateTo(collapsedY, spring(stiffness = Spring.StiffnessMediumLow))
            } else {
                motionController.syncToExpansion(collapsedY)
            }
        } else {
            motionController.syncToExpansion(collapsedY)
        }
    }

    LaunchedEffect(state.isSheetCollapseRequested) {
        if (state.isSheetCollapseRequested) {
            if (!isSheetSettlingState.value && (currentSheetState == PlayerSheetState.EXPANDED || expansionFraction.value > 0.01f)) {
                isSheetSettlingState.value = true
                scope.launch {
                    try {
                        val spec = if (animationsDisabled) snap() else TapSheetAnimationSpec
                        motionController.animateTo(false, true, collapsedY, animationSpec = spec)
                    } finally {
                        currentSheetState = PlayerSheetState.COLLAPSED
                        isSheetSettlingState.value = false
                    }
                }
            }
        }
    }

    val sheetVisualState = rememberSheetVisualState(
        showPlayerContentArea = true,
        collapsedStateHorizontalPadding = collapsedHorizontalInset,
        predictiveBackCollapseProgress = predictiveBackProgress,
        currentSheetContentState = currentSheetState,
        playerContentExpansionFraction = expansionFraction,
        containerHeight = screenHeightDp,
        currentSheetTranslationY = translationY,
        sheetCollapsedTargetY = collapsedY,
        isPlaying = state.isPlaying,
        hasCurrentSong = true
    )

    val fullPlayerVisualState = rememberFullPlayerVisualState(
        expansionFraction = expansionFraction,
        initialOffsetY = 150f
    )

    return remember(
        density,
        screenHeightDp,
        screenHeightPx,
        screenWidthDp,
        screenWidthPx,
        miniHeightPx,
        expandedY,
        collapsedY,
        scope,
        mutatorMutex,
        velocityTracker,
        translationY,
        expansionFraction,
        visualOvershootScaleY,
        offsetAnimatable,
        lyricsFraction,
        queueFraction,
        motionController,
        sheetVisualState,
        fullPlayerVisualState,
        animationsDisabled,
    ) {
        PlayerSheetMotionScope(
            density = density,
            screenHeightDp = screenHeightDp,
            screenHeightPx = screenHeightPx,
            screenWidthDp = screenWidthDp,
            screenWidthPx = screenWidthPx,
            miniHeightPx = miniHeightPx,
            expandedY = expandedY,
            collapsedY = collapsedY,
            scope = scope,
            mutatorMutex = mutatorMutex,
            velocityTracker = velocityTracker,
            translationY = translationY,
            expansionFraction = expansionFraction,
            visualOvershootScaleY = visualOvershootScaleY,
            offsetAnimatable = offsetAnimatable,
            lyricsFraction = lyricsFraction,
            queueFraction = queueFraction,
            lyricsFractionProvider = lyricsFractionProvider,
            queueFractionProvider = queueFractionProvider,
            isPreparingLyricsProvider = isPreparingLyricsProvider,
            isPreparingQueueProvider = isPreparingQueueProvider,
            motionController = motionController,
            sheetVisualState = sheetVisualState,
            fullPlayerVisualState = fullPlayerVisualState,
            currentSheetStateState = currentSheetStateState,
            predictiveBackProgressState = predictiveBackProgressState,
            isSheetSettlingState = isSheetSettlingState,
            handleOpenQueue = handleOpenQueue,
            handleCloseQueue = handleCloseQueue,
            onOpenQueue = { currentOnOpenQueue() },
            onCloseQueueClick = { currentOnCloseQueueClick() },
            animationsDisabled = animationsDisabled,
        )
    }
}
