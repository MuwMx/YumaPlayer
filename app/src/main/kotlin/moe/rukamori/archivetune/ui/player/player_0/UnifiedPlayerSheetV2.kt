/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.player.player_0

import android.annotation.SuppressLint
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.StateFlow
import moe.rukamori.archivetune.constants.BlurNavBarKey
import moe.rukamori.archivetune.constants.DisableBlurKey
import moe.rukamori.archivetune.constants.EnableHapticFeedbackKey
import moe.rukamori.archivetune.playback.audio.AudioSignalPathState
import moe.rukamori.archivetune.ui.component.LikeBurstOverlay
import moe.rukamori.archivetune.ui.component.LikeBurstState
import moe.rukamori.archivetune.ui.component.glass.GlassState
import moe.rukamori.archivetune.ui.component.glass.glassRoot
import moe.rukamori.archivetune.ui.component.glass.rememberGlassState
import moe.rukamori.archivetune.ui.player.canvas.playback.rememberCanvasPlaybackController
import moe.rukamori.archivetune.ui.player.host.MiniPlayerDropState
import moe.rukamori.archivetune.ui.player.host.PlayerDockGeometry
import moe.rukamori.archivetune.ui.player.player_0.buttons.PlayerAction
import moe.rukamori.archivetune.ui.player.player_0.sett.PlayerMenuScreen
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.state.PlayerSheetState
import moe.rukamori.archivetune.ui.state.PlayerUiState
import moe.rukamori.archivetune.ui.state.QueueUiState
import moe.rukamori.archivetune.ui.state.UpdateState
import moe.rukamori.archivetune.utils.rememberPreference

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
    val overlayGlassState = rememberGlassState()

    var isLyricsMenuVisible by remember { mutableStateOf(false) }
    var isQueueMenuVisible by remember { mutableStateOf(false) }
    var showSettingsMenu by remember { mutableStateOf(false) }
    var showSignalPathOverlay by remember { mutableStateOf(false) }
    var menuInitialScreen by remember { mutableStateOf(PlayerMenuScreen.SETTINGS) }
    val likeBurstState = remember { LikeBurstState() }
    val carousel = rememberSongCarousel(
        queueState = queueState,
        playerUiState = state,
        onAction = onAction,
    )

    BoxWithConstraints(
        modifier = modifier.fillMaxSize()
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
        val coverMorphState = rememberCoverMorphState(
            isPlaying = state.isPlaying,
            isReady = state.isReady,
            isImmersive = { state.isImmersiveEnabled },
            expansionFraction = { motionScope.expansionFraction.value },
            collapsedYProvider = remember(motionScope, dropState, density) {
                { motionScope.collapsedY + with(density) { dropState.slideOffset.toPx() } }
            },
            collapsedHorizontalInsetPx = with(density) { collapsedHorizontalInset.toPx() },
            screenWidthPx = motionScope.screenWidthPx,
            screenHeightPx = motionScope.screenHeightPx,
            statusBarTopPx = statusBarTopPx,
        )

        val canvasState = rememberPlayerCanvasState(state.trackUrl, state.title, state.artist)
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
        val isCanvasHostActive by remember(canvasState.isCanvasEnabled, canvasState.artwork) {
            derivedStateOf {
                canvasState.isCanvasEnabled &&
                    canvasState.artwork != null &&
                    isCanvasMountedBySheet
            }
        }
        val canPlaySharedCanvas by remember(state.isPlaying, canvasState.isCanvasEnabled, canvasState.artwork) {
            derivedStateOf {
                state.isPlaying &&
                    canvasState.isCanvasEnabled &&
                    canvasState.artwork != null &&
                    motionScope.expansionFraction.value > 0.05f &&
                    motionScope.lyricsFractionProvider() < 0.05f &&
                    motionScope.queueFractionProvider() <= 0.80f
            }
        }
        val sharedCanvasController = if (isCanvasHostActive) {
            key(state.trackUrl) {
                rememberCanvasPlaybackController(
                    primaryUrl = canvasState.primaryUrl,
                    fallbackUrl = canvasState.fallbackUrl,
                    isPlaying = canPlaySharedCanvas,
                )
            }
        } else {
            null
        }

        CompositionLocalProvider(LocalCanvasPlaybackController provides sharedCanvasController) {
            PlayerSheetScaffold(
                sheetVisualState = motionScope.sheetVisualState,
                currentSheetState = motionScope.currentSheetState,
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
            onDismissSettingsMenu = { showSettingsMenu = false }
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
    }
}
