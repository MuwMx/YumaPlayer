/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import re.muwmix.yuma.constants.LandscapeUnlockedKey
import re.muwmix.yuma.constants.VideoKeepScreenOnKey
import re.muwmix.yuma.constants.VideoModeWholeVideoKey
import re.muwmix.yuma.playback.video.YouTubeVideoSessions
import re.muwmix.yuma.ui.PlayerViewModel
import re.muwmix.yuma.ui.component.LocalYumaPopupSheetHost
import re.muwmix.yuma.ui.component.YumaPopupSheetHost
import re.muwmix.yuma.ui.component.YumaPopupSheetHostState
import re.muwmix.yuma.ui.component.glass.rememberGlassState
import re.muwmix.yuma.ui.component.lyrics.LocalParsedLyrics
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.ui.system.setVideoBarsHidden
import re.muwmix.yuma.utils.rememberPreference
import timber.log.Timber

private const val FIT_MS = 600
private const val CONTROLS_FADE_MS = 280
private const val CONTROLS_HIDE_MS = 3_500L

@Composable
internal fun VideoModeOverlay(
    playerViewModel: PlayerViewModel,
    onExitFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val queueState by playerViewModel.queueState.collectAsStateWithLifecycle()
    val connection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    val state = remember(scope) { VideoModeState(scope) }
    val glass = rememberGlassState()
    val ambient = remember(scope) { VideoAmbientState(scope) }
    val resolved = LocalResolvedTrackVideo.current ?: ResolvedTrackVideo()

    DisposableEffect(Unit) {
        Timber.tag("YumaVideo").d("VideoModeOverlay enter")
        onDispose { Timber.tag("YumaVideo").d("VideoModeOverlay exit") }
    }

    val controlsFade by animateFloatAsState(
        targetValue = if (state.controlsShown) 1f else 0f,
        animationSpec = tween(CONTROLS_FADE_MS, easing = FastOutSlowInEasing),
        label = "videoControls",
    )
    val controls = remember { { controlsFade } }

    LaunchedEffect(state.controlsShown, state.lastTouchMs, uiState.isPlaying, state.menuOpen, state.paneDragging) {
        if (state.controlsShown && uiState.isPlaying && !state.menuOpen && !state.paneDragging) {
            delay(CONTROLS_HIDE_MS)
            state.controlsShown = false
        }
    }

    BackHandler {
        if (state.paneOpen) state.closePane() else onExitFullscreen()
    }

    val (landscapeUnlocked) = rememberPreference(LandscapeUnlockedKey, defaultValue = false)
    HoldOrientation(
        orientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
        active = landscapeUnlocked,
    )

    val (keepScreenOn) = rememberPreference(VideoKeepScreenOnKey, defaultValue = true)
    val view = LocalView.current
    DisposableEffect(view, keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    val window = LocalContext.current.findActivity()?.window
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, window) {
        if (window == null) return@DisposableEffect onDispose {}
        setVideoBarsHidden(window, true)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> setVideoBarsHidden(window, true)
                Lifecycle.Event.ON_STOP -> setVideoBarsHidden(window, false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            setVideoBarsHidden(window, false)
        }
    }

    val (wholeVideo) = rememberPreference(VideoModeWholeVideoKey, defaultValue = false)
    val fit by animateFloatAsState(
        targetValue = if (wholeVideo) 1f else 0f,
        animationSpec = tween(FIT_MS, easing = FastOutSlowInEasing),
        label = "videoFit",
    )

    val videoPopupHost = remember { YumaPopupSheetHostState() }
    val positionProvider = remember(playerViewModel) { { playerViewModel.playbackProgress.value } }
    val turned = !isLandscapeWindow()

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        CompositionLocalProvider(
            LocalYumaPopupSheetHost provides videoPopupHost,
            LocalParsedLyrics provides playerViewModel.parsedLyrics,
        ) {
            VideoTurnFrame(
                turned = turned,
                modifier = Modifier.fillMaxSize(),
            ) {
                VideoModeLayout(
                    state = state,
                    uiState = uiState,
                    queueState = queueState,
                    resolved = resolved,
                    glass = glass,
                    ambient = ambient,
                    positionProvider = positionProvider,
                    controls = controls,
                    fit = { fit },
                    onSeek = playerViewModel::seekTo,
                    onPrevious = { connection?.seekToPrevious() },
                    onPlayPause = playerViewModel::togglePlayPause,
                    onNext = { connection?.seekToNext() },
                    onQueueAction = playerViewModel::handleAction,
                    onExitFullscreen = onExitFullscreen,
                )
                VideoModeMenu(
                    visible = state.menuOpen,
                    title = uiState.title,
                    artist = uiState.artist,
                    thumbnailUrl = uiState.coverUrl,
                    vibrantColor = Color(uiState.vibrantColor),
                    session = YouTubeVideoSessions.showing,
                    onDismiss = { state.menuOpen = false },
                    onExitVideoMode = onExitFullscreen,
                    onOpenPane = { state.openPane(it) },
                )
            }
            YumaPopupSheetHost(state = videoPopupHost, modifier = Modifier.fillMaxSize())
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
