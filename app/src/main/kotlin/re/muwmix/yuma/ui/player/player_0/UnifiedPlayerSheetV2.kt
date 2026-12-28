/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.player_0

import android.annotation.SuppressLint
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import re.muwmix.yuma.constants.BlurNavBarKey
import re.muwmix.yuma.constants.DisableBlurKey
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.EnableHapticFeedbackKey
import re.muwmix.yuma.constants.FullPlayerTutorialCompletedKey
import re.muwmix.yuma.playback.audio.AudioSignalPathState
import re.muwmix.yuma.playback.video.YouTubeVideoSessions
import re.muwmix.yuma.ui.component.FullPlayerTutorialStep
import re.muwmix.yuma.ui.component.LikeBurstOverlay
import re.muwmix.yuma.ui.component.LikeBurstState
import re.muwmix.yuma.ui.component.SpotlightTutorialOverlay
import re.muwmix.yuma.ui.component.SwipeGestureTutorialOverlay
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.glass.glassRoot
import re.muwmix.yuma.ui.component.glass.rememberGlassState
import re.muwmix.yuma.ui.player.ambient.LocalAmbientColors
import re.muwmix.yuma.ui.player.ambient.rememberAmbientColors
import re.muwmix.yuma.ui.player.canvas.playback.rememberCanvasPlaybackController
import re.muwmix.yuma.ui.player.host.MiniPlayerDropState
import re.muwmix.yuma.ui.player.host.PlayerDockGeometry
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.player.player_0.sett.PlayerMenuScreen
import re.muwmix.yuma.ui.player.video.LocalResolvedTrackVideo
import re.muwmix.yuma.ui.player.video.ResolvedTrackVideo
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.state.PlayerSheetState
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.state.QueueUiState
import re.muwmix.yuma.ui.state.UpdateState
import re.muwmix.yuma.utils.rememberPreference

@SuppressLint("LocalContextGetResourceValueCall")
@Composable
fun UnifiedPlayerSheetV2(
    state: PlayerUiState,
    queueState: QueueUiState = QueueUiState(),
    updateState: UpdateState = UpdateState.NoUpdate,
    onAction: (PlayerAction) -> Unit,
    onCloseLyricsClick: () -> Unit,
    onSearchLyricsClick: () -> Unit,
    onSeek: (Float) -> Unit,
    onBackgroundStyleChanged: (Boolean) -> Unit,
    onImmersiveChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    onSeekStarted: () -> Unit,
    playbackProgress: StateFlow<Long>,
    bottomBarHeight: Dp = 0.dp,
    useRail: Boolean = false,
    glassState: GlassState? = null,
    pureBlack: Boolean = false,
    blurRadius: Float = SettingsDimensions.BlurRadiusDefault,
    onExpansionFractionChanged: (Float) -> Unit = {},
    onSheetExpandedChanged: (Boolean) -> Unit = {},
    onLyricsClick: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onCloseQueueClick: () -> Unit = {},
    dropState: MiniPlayerDropState = MiniPlayerDropState.Default,
    audioSignalPath: AudioSignalPathState = AudioSignalPathState(),
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val (hapticFeedbackEnabled) = rememberPreference(EnableHapticFeedbackKey, true)
    val (blurNavBar) = rememberPreference(BlurNavBarKey, defaultValue = true)
    val (disableBlur) = rememberPreference(DisableBlurKey, defaultValue = false)
    val (tutorialCompleted, setTutorialCompleted) = rememberPreference(FullPlayerTutorialCompletedKey, false)
    val overlayGlassState = rememberGlassState()

    var isLyricsMenuVisible by remember { mutableStateOf(false) }
    var isQueueMenuVisible by remember { mutableStateOf(false) }
    var showSettingsMenu by remember { mutableStateOf(false) }
    var showSignalPathOverlay by remember { mutableStateOf(false) }
    var menuInitialScreen by remember { mutableStateOf(PlayerMenuScreen.SETTINGS) }
    var moreButtonBounds by remember { mutableStateOf<Rect?>(null) }
    var tutorialStep by remember { mutableStateOf(FullPlayerTutorialStep.NONE) }
    var sheetRootOffset by remember { mutableStateOf(Offset.Zero) }
    val likeBurstState = remember { LikeBurstState() }
    val carousel = rememberSongCarousel(
        queueState = queueState,
        playerUiState = state,
        onAction = onAction,
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned {
                if (it.isAttached) sheetRootOffset = it.positionInRoot()
            }
    ) {
        val collapsedHorizontalInset = remember(maxWidth, useRail) {
            PlayerDockGeometry.collapsedHorizontalInset(
                availableWidth = maxWidth,
                useRail = useRail,
            )
        }

        val motionScope = rememberPlayerSheetMotionScope(
            state = state,
            maxHeight = maxHeight,
            maxWidth = maxWidth,
            bottomBarHeight = bottomBarHeight,
            useRail = useRail,
            collapsedHorizontalInset = collapsedHorizontalInset,
            density = density,
            onExpansionFractionChanged = onExpansionFractionChanged,
            onCloseLyricsClick = onCloseLyricsClick,
            onOpenQueue = onOpenQueue,
            onCloseQueueClick = onCloseQueueClick,
        )

        val currentOnSheetExpandedChanged by rememberUpdatedState(onSheetExpandedChanged)
        LaunchedEffect(motionScope) {
            snapshotFlow { motionScope.currentSheetState == PlayerSheetState.EXPANDED }
                .collect { currentOnSheetExpandedChanged(it) }
        }

        val isExpandedForTutorial by remember(motionScope) {
            derivedStateOf { motionScope.expansionFraction.value > 0.95f }
        }

        LaunchedEffect(tutorialCompleted, showSettingsMenu, isExpandedForTutorial, tutorialStep) {
            if (tutorialCompleted || showSettingsMenu || !isExpandedForTutorial) {
                tutorialStep = FullPlayerTutorialStep.NONE
            } else if (tutorialStep == FullPlayerTutorialStep.NONE) {
                delay(300L)
                tutorialStep = FullPlayerTutorialStep.LYRICS_SWIPE
            }
        }

        LaunchedEffect(tutorialStep) {
            when (tutorialStep) {
                FullPlayerTutorialStep.LYRICS_SWIPE -> {
                    snapshotFlow { motionScope.lyricsFractionProvider() > 0.5f }.first { it }
                    delay(650L)
                    onCloseLyricsClick()
                    delay(300L)
                    tutorialStep = FullPlayerTutorialStep.QUEUE_SWIPE
                }
                FullPlayerTutorialStep.QUEUE_SWIPE -> {
                    snapshotFlow { motionScope.queueFractionProvider() >= 0.45f }.first { it }
                    delay(650L)
                    motionScope.handleCloseQueue()
                    delay(300L)
                    tutorialStep = FullPlayerTutorialStep.MORE_BUTTON
                }
                FullPlayerTutorialStep.NONE,
                FullPlayerTutorialStep.MORE_BUTTON -> Unit
            }
        }

        BackHandler(enabled = showSignalPathOverlay) {
            showSignalPathOverlay = false
        }

        LaunchedEffect(motionScope.currentSheetState) {
            if (motionScope.currentSheetState == PlayerSheetState.COLLAPSED) {
                showSignalPathOverlay = false
            }
        }

        val gestures = PlayerSheetGestures(
            motionScope = motionScope,
            state = state,
            onAction = onAction,
            onCloseLyricsClick = onCloseLyricsClick,
            view = view,
            hapticFeedbackEnabled = hapticFeedbackEnabled,
        )

        val pillShape = rememberPlayerSheetPillShape(
            density = density,
            expansionFraction = motionScope.expansionFraction,
            isDocked = dropState.isDocked,
        )
        val containerColor = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainer

        val backgroundGradient = rememberBackgroundGradient(state.gradientColor)
        val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()
        val currentIsImmersiveEnabled by rememberUpdatedState(state.isImmersiveEnabled)
        val coverMorphState = rememberCoverMorphState(
            isPlaying = state.isPlaying,
            isReady = state.isReady,
            isImmersive = remember { { currentIsImmersiveEnabled } },
            expansionFraction = remember(motionScope) { { motionScope.expansionFraction.value } },
            collapsedYProvider = remember(motionScope, dropState, density) {
                { motionScope.collapsedY + with(density) { dropState.slideOffset.toPx() } }
            },
            collapsedHorizontalInsetPx = with(density) { collapsedHorizontalInset.toPx() },
            screenWidthPx = motionScope.screenWidthPx,
            screenHeightPx = motionScope.screenHeightPx,
            statusBarTopPx = statusBarTopPx,
        )

        val resolvedVideo = LocalResolvedTrackVideo.current ?: ResolvedTrackVideo()
        val hasVideoCandidate = resolvedVideo.hasCandidate
        val canvasState = rememberPlayerCanvasState(
            mediaId = state.trackUrl,
            songTitle = state.title,
            artistName = state.artist,
            suppressCanvas = hasVideoCandidate,
        )
        var isCanvasMountedBySheet by remember {
            mutableStateOf(motionScope.expansionFraction.value >= 0.995f)
        }
        LaunchedEffect(motionScope) {
            snapshotFlow { motionScope.expansionFraction.value }
                .collect { fraction ->
                    if (fraction >= 0.995f && !isCanvasMountedBySheet) {
                        isCanvasMountedBySheet = true
                    } else if (fraction <= 0.005f && isCanvasMountedBySheet) {
                        isCanvasMountedBySheet = false
                    }
                }
        }
        val isCanvasPlayerMounted by remember(canvasState.isCanvasEnabled, hasVideoCandidate) {
            derivedStateOf {
                !hasVideoCandidate &&
                    canvasState.isCanvasEnabled &&
                    isCanvasMountedBySheet
            }
        }
        val isCanvasHostActive by remember(canvasState.isCanvasEnabled, canvasState.artwork, hasVideoCandidate) {
            derivedStateOf {
                !hasVideoCandidate &&
                    canvasState.isCanvasEnabled &&
                    canvasState.artwork != null &&
                    isCanvasMountedBySheet
            }
        }
        val canPlaySharedCanvas by remember(
            state.isPlaying,
            state.isBlurBackgroundEnabled,
            state.isLiveBackgroundEnabled,
            canvasState.isCanvasEnabled,
            canvasState.artwork,
            hasVideoCandidate,
        ) {
            derivedStateOf {
                val hasBackdropEffect = state.isBlurBackgroundEnabled || state.isLiveBackgroundEnabled
                !hasVideoCandidate &&
                    state.isPlaying &&
                    canvasState.isCanvasEnabled &&
                    canvasState.artwork != null &&
                    motionScope.expansionFraction.value > 0.05f &&
                    (hasBackdropEffect ||
                            (motionScope.lyricsFractionProvider() < 0.05f &&
                                    motionScope.queueFractionProvider() <= 0.80f))
            }
        }
        var shouldKeepCanvasController by remember {
            mutableStateOf(isCanvasPlayerMounted)
        }
        LaunchedEffect(isCanvasPlayerMounted, canvasState.isCanvasEnabled) {
            when {
                !canvasState.isCanvasEnabled -> {
                    shouldKeepCanvasController = false
                }
                isCanvasPlayerMounted -> {
                    shouldKeepCanvasController = true
                }
                shouldKeepCanvasController -> {
                    delay(45_000L)
                    shouldKeepCanvasController = false
                }
            }
        }
        val sharedCanvasController = if (shouldKeepCanvasController && canvasState.isCanvasEnabled) {
            rememberCanvasPlaybackController(
                primaryUrl = if (isCanvasHostActive) canvasState.primaryUrl else null,
                fallbackUrl = if (isCanvasHostActive) canvasState.fallbackUrl else null,
                isPlaying = canPlaySharedCanvas,
            )
        } else {
            null
        }

        val canvasGlassState = rememberGlassState()
        LaunchedEffect(state.trackUrl, hasVideoCandidate, isCanvasHostActive) {
            canvasGlassState.discard()
        }
        val activeVideoFailed by remember {
            derivedStateOf { YouTubeVideoSessions.showing?.let { it.failures > 0 } == true }
        }
        LaunchedEffect(activeVideoFailed) {
            if (activeVideoFailed) {
                canvasGlassState.discard()
            }
        }
        val ambientColors = rememberAmbientColors()

        CompositionLocalProvider(
            LocalCanvasPlaybackController provides if (isCanvasHostActive) sharedCanvasController else null,
            LocalCanvasGlassState provides if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) canvasGlassState else null,
            LocalAmbientColors provides ambientColors,
        ) {
            PlayerSheetScaffold(
                sheetVisualState = motionScope.sheetVisualState,
                currentSheetState = motionScope.currentSheetState,
                isSheetSettling = motionScope.isSheetSettling,
                expansionFraction = motionScope.expansionFraction,
                offsetAnimatable = motionScope.offsetAnimatable,
                visualOvershootScaleY = motionScope.visualOvershootScaleY,
                miniDismissGestureHandler = gestures.miniDismissGestureHandler,
                dragHandler = gestures.dragHandler,
                screenHeightPx = motionScope.screenHeightPx,
                screenWidthPx = motionScope.screenWidthPx,
                density = density,
                pillShape = pillShape,
                backdropModifier = Modifier
                    .playerSheetBackdrop(
                        glassState = glassState,
                        backgroundBrush = backgroundGradient,
                        pureBlack = pureBlack,
                        expansionFractionProvider = { motionScope.expansionFraction.value },
                    )
                    .playerSheetGlassBorder(
                        expansionFractionProvider = { motionScope.expansionFraction.value },
                        density = density
                    ),
                backdropContent = {
                    PlayerSheetGlassUnderlay(
                        glassState = glassState,
                        pureBlack = pureBlack,
                        gradientColor = state.gradientColor,
                        expansionFractionProvider = { motionScope.expansionFraction.value },
                        modifier = Modifier.matchParentSize(),
                    )
                },
                dropState = dropState,
                content = {
                    Box(
                        modifier = Modifier.glassRoot(overlayGlassState, isActive = { showSignalPathOverlay })
                    ) {
                        CompositionLocalProvider(
                            LocalSongCarousel provides carousel,
                            LocalCoverMorphState provides coverMorphState,
                        ) {
                            UnifiedPlayerSheetLayers(
                                state = state,
                                queueState = queueState,
                                updateState = updateState,
                                likeBurst = likeBurstState,
                                miniHorizontalInset = collapsedHorizontalInset,
                                expansionFractionProvider = { motionScope.expansionFraction.value },
                                lyricsFractionProvider = motionScope.lyricsFractionProvider,
                                queueFractionProvider = motionScope.queueFractionProvider,
                                isPreparingLyricsProvider = motionScope.isPreparingLyricsProvider,
                                isPreparingQueueProvider = motionScope.isPreparingQueueProvider,
                                playbackProgress = playbackProgress,
                                fullPlayerVisualState = motionScope.fullPlayerVisualState,
                                onAction = onAction,
                                onCloseLyricsClick = onCloseLyricsClick,
                                onCloseQueueClick = motionScope.handleCloseQueue,
                                onMoreQueueClick = { isQueueMenuVisible = true },
                                onOpenQueue = motionScope.handleOpenQueue,
                                onMoreLyricsClick = { isLyricsMenuVisible = true },
                                onSearchLyricsClick = onSearchLyricsClick,
                                onCollapseClick = { motionScope.collapse() },
                                onExpandClick = { motionScope.expand() },
                                onSeek = onSeek,
                                onSeekStarted = onSeekStarted,
                                onBackgroundStyleChanged = onBackgroundStyleChanged,
                                onImmersiveChanged = onImmersiveChanged,
                                onOpenSettingsMenu = { screen ->
                                    menuInitialScreen = screen
                                    showSettingsMenu = true
                                },
                                dragHandler = gestures.dragHandler,
                                onBadgeClick = { showSignalPathOverlay = !showSignalPathOverlay },
                                canvasState = canvasState,
                                onMoreButtonBoundsChanged = { rect ->
                                    if (isExpandedForTutorial) moreButtonBounds = rect
                                },
                            )
                        }

                        LikeBurstOverlay(state = likeBurstState)
                    }
                }
            )

            CoverMorphLayer(
                state = state,
                morphState = coverMorphState,
            )
        }

        PlayerSheetDialogs(
            state = state,
            queueState = queueState,
            updateState = updateState,
            onAction = onAction,
            onBackgroundStyleChanged = onBackgroundStyleChanged,
            onImmersiveChanged = onImmersiveChanged,
            isLyricsMenuVisible = isLyricsMenuVisible,
            onDismissLyricsMenu = { isLyricsMenuVisible = false },
            isQueueMenuVisible = isQueueMenuVisible,
            onDismissQueueMenu = { isQueueMenuVisible = false },
            showSettingsMenu = showSettingsMenu,
            menuInitialScreen = menuInitialScreen,
            onDismissSettingsMenu = { showSettingsMenu = false },
            tutorialActive = !tutorialCompleted,
            onTutorialFinish = { setTutorialCompleted(true) }
        )

        AudioSignalPathOverlay(
            visible = showSignalPathOverlay,
            signalPath = audioSignalPath,
            accentColor = Color(state.vibrantColor),
            glassState = overlayGlassState,
            blurEnabled = blurNavBar && !disableBlur,
            blurRadius = blurRadius,
            onDismiss = { showSignalPathOverlay = false },
        )

        when (tutorialStep) {
            FullPlayerTutorialStep.NONE -> Unit
            FullPlayerTutorialStep.LYRICS_SWIPE -> {
                SwipeGestureTutorialOverlay(
                    isLeftSide = true,
                    title = stringResource(R.string.full_player_tutorial_lyrics_title),
                    description = stringResource(R.string.full_player_tutorial_lyrics_desc),
                    skipLabel = stringResource(R.string.full_player_tutorial_skip),
                    onSkip = {
                        tutorialStep = FullPlayerTutorialStep.NONE
                        setTutorialCompleted(true)
                    },
                )
            }
            FullPlayerTutorialStep.QUEUE_SWIPE -> {
                SwipeGestureTutorialOverlay(
                    isLeftSide = false,
                    title = stringResource(R.string.full_player_tutorial_queue_title),
                    description = stringResource(R.string.full_player_tutorial_queue_desc),
                    skipLabel = stringResource(R.string.full_player_tutorial_skip),
                    onSkip = {
                        tutorialStep = FullPlayerTutorialStep.NONE
                        setTutorialCompleted(true)
                    },
                )
            }
            FullPlayerTutorialStep.MORE_BUTTON -> {
                val bounds = moreButtonBounds
                if (bounds != null) {
                    val localBounds = Rect(
                        offset = Offset(bounds.left - sheetRootOffset.x, bounds.top - sheetRootOffset.y),
                        size = bounds.size,
                    )
                    SpotlightTutorialOverlay(
                        targetBounds = localBounds,
                        title = stringResource(R.string.full_player_tutorial_more_title),
                        description = stringResource(R.string.full_player_tutorial_more_desc),
                        skipLabel = stringResource(R.string.full_player_tutorial_skip),
                        onSkip = {
                            tutorialStep = FullPlayerTutorialStep.NONE
                            setTutorialCompleted(true)
                        },
                        onTargetClick = {
                            tutorialStep = FullPlayerTutorialStep.NONE
                            menuInitialScreen = PlayerMenuScreen.SETTINGS
                            showSettingsMenu = true
                        },
                        onDismiss = {
                            tutorialStep = FullPlayerTutorialStep.NONE
                            setTutorialCompleted(true)
                        },
                    )
                }
            }
        }
    }
}
