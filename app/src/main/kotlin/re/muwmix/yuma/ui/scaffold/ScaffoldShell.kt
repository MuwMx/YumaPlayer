/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.scaffold

import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.navigation.NavHostController
import com.valentinilk.shimmer.LocalShimmerTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import re.muwmix.yuma.AnimationLevel
import re.muwmix.yuma.R
import re.muwmix.yuma.LocalAnimationLevel
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.LocalBlurDisabled
import re.muwmix.yuma.LocalMarqueeEnabled
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.LocalSettingsLayout
import re.muwmix.yuma.LocalTransitionBlurEnabled
import re.muwmix.yuma.SettingsLayout
import re.muwmix.yuma.constants.CropThumbnailToSquareKey
import re.muwmix.yuma.constants.DisableBlurKey
import re.muwmix.yuma.constants.HomeBackgroundStyle
import re.muwmix.yuma.constants.PixelMascotOverlayEnabledKey
import re.muwmix.yuma.constants.SearchSource
import re.muwmix.yuma.constants.SplashParticleTierCeilingKey
import re.muwmix.yuma.constants.SplashParticleTierKey
import re.muwmix.yuma.constants.SplashShapePreference
import re.muwmix.yuma.constants.SplashShapePreferenceKey
import re.muwmix.yuma.constants.SwipeToSongKey
import re.muwmix.yuma.constants.TransitionBlurKey
import re.muwmix.yuma.constants.UpdateChannel
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.download.DownloadUtil
import re.muwmix.yuma.home.effects.HomeBackgroundSettings
import re.muwmix.yuma.home.effects.LocalHomeBackgroundStyle
import re.muwmix.yuma.home.effects.ScreenBackground
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.playback.video.YouTubeVideoModeState
import re.muwmix.yuma.ui.PlayerViewModel
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.LocalYumaPopupSheetHost
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.component.YumaPopupSheetHost
import re.muwmix.yuma.ui.component.YumaPopupSheetHostState
import re.muwmix.yuma.ui.component.glass.GlassConfig
import re.muwmix.yuma.ui.component.glass.LocalGlassConfig
import re.muwmix.yuma.ui.component.glass.LocalGlassState
import re.muwmix.yuma.ui.component.mascot.YumaGlobalMascotOverlay
import re.muwmix.yuma.ui.component.mascot.YumaMascotDismissStore
import re.muwmix.yuma.ui.component.sheet.yumaSheetBackdropRecession
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference
import re.muwmix.yuma.ui.component.shimmer.ShimmerTheme
import re.muwmix.yuma.ui.component.splash.ParticleEngine
import re.muwmix.yuma.ui.component.splash.ParticleTier
import re.muwmix.yuma.ui.component.splash.SplashOverlay
import re.muwmix.yuma.ui.component.splash.SplashRevealRiseDp
import re.muwmix.yuma.ui.component.splash.particleRipples
import re.muwmix.yuma.ui.haptics.LocalYumaHaptics
import re.muwmix.yuma.ui.main.LocalCropThumbnailToSquare
import re.muwmix.yuma.ui.main.LocalDatabase
import re.muwmix.yuma.ui.main.LocalDownloadUtil
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.ui.main.LocalPureBlack
import re.muwmix.yuma.ui.main.LocalSnackbarHostState
import re.muwmix.yuma.ui.main.LocalSwipeToSong
import re.muwmix.yuma.ui.main.LocalSyncUtils
import re.muwmix.yuma.ui.navigation.isArtworkDetailRoute
import re.muwmix.yuma.ui.player.host.PlayerOverlayHost
import re.muwmix.yuma.ui.player.video.LocalResolvedTrackVideo
import re.muwmix.yuma.ui.player.video.VideoModeOverlay
import re.muwmix.yuma.ui.player.video.rememberResolvedTrackVideo
import re.muwmix.yuma.ui.system.SystemBarController
import re.muwmix.yuma.ui.system.rememberBarScrollVisibility
import re.muwmix.yuma.ui.theme.LocalScrollCurveSpec
import re.muwmix.yuma.ui.theme.LocalScrollCurveViewport
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.ScrollCurveSpec
import re.muwmix.yuma.ui.theme.rememberScrollCurveViewport
import re.muwmix.yuma.ui.theme.scrollCurveViewport
import re.muwmix.yuma.ui.utils.LocalAppContentObscured
import re.muwmix.yuma.ui.utils.LocalGlobalVisibility
import re.muwmix.yuma.ui.utils.LocalPlayerBackdropAlpha
import re.muwmix.yuma.ui.utils.LocalPlayerIsExpanded
import re.muwmix.yuma.ui.utils.homeBackdropFadeAlpha
import re.muwmix.yuma.utils.SyncUtils

@Composable
fun ScaffoldShell(
    activity: ComponentActivity,
    navController: NavHostController,
    database: MusicDatabase,
    downloadUtil: DownloadUtil,
    syncUtils: SyncUtils,
    playerConnection: PlayerConnection?,
    systemBarController: SystemBarController,
    playerViewModel: PlayerViewModel,
    menuState: MenuState,
    updateChannel: UpdateChannel,
    isHomeScreenVisible: Boolean,
    playerExpansionFraction: () -> Float = { 0f },
    onExpansionFraction: (() -> Float) -> Unit,
    disableAnimations: Boolean,
    animationLevel: AnimationLevel = AnimationLevel.FULL,
    settingsLayout: SettingsLayout = SettingsLayout.LIST,
    marqueeEnabled: Boolean = true,
    scrollCurveEnabled: Boolean = true,
    splashEnabled: Boolean,
    useDarkTheme: Boolean,
    pureBlack: Boolean,
    homeBackgroundStyle: HomeBackgroundStyle,
    homeBackgroundParallaxEnabled: Boolean,
    homeBackgroundParallaxStrength: Float,
    homeBackgroundBrightness: Float,
    homeBackgroundDotGridWave: Boolean = false,
    contentAlpha: () -> Float,
    contentMounted: Boolean,
    contentVisible: Boolean,
    onPrewarmStart: () -> Unit,
    onBurstStart: () -> Unit,
    splashDone: Boolean,
    onSplashDismiss: () -> Unit,
    pendingIntent: Intent?,
    onClearPendingIntent: () -> Unit,
    pendingBackupRestoreUri: Uri?,
    onClearPendingBackupRestoreUri: () -> Unit,
    aodModeLaunchRequestCount: Int,
    onResetAodLaunchRequestCount: () -> Unit,
    onHandleIntent: (Intent?, NavHostController) -> Unit,
) {
    val rootBackgroundColor = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surface
    val isParticlesBg = homeBackgroundStyle == HomeBackgroundStyle.PARTICLES
    var savedParticleTier by rememberEnumPreference(SplashParticleTierKey, defaultValue = ParticleTier.MEDIUM)
    var savedParticleCeiling by rememberEnumPreference(SplashParticleTierCeilingKey, defaultValue = ParticleTier.HIGH)
    val sharedParticleEngine = remember(isParticlesBg) {
        if (isParticlesBg) {
            ParticleEngine(
                initialTier = savedParticleTier,
                savedCeiling = savedParticleCeiling,
                onSaveTier = { tier, ceiling ->
                    savedParticleTier = tier
                    if (ceiling != null) savedParticleCeiling = ceiling
                },
                includeFloaters = true,
            )
        } else {
            null
        }
    }
    val shouldPlayParticlesIntro = remember(isParticlesBg) {
        isParticlesBg && splashEnabled && !splashDone
    }
    var previousSplashEnabled by remember { mutableStateOf(splashEnabled) }
    val splashShapePreference by rememberEnumPreference(
        SplashShapePreferenceKey,
        defaultValue = SplashShapePreference.LOGO,
    )
    var previousSplashShape by remember { mutableStateOf(splashShapePreference) }
    var previewReplayTrigger by remember { mutableIntStateOf(0) }
    var showPreviewOverlay by remember { mutableStateOf(false) }
    LaunchedEffect(splashEnabled) {
        if (splashEnabled && !previousSplashEnabled) {
            previewReplayTrigger++
            if (homeBackgroundStyle != HomeBackgroundStyle.PARTICLES) {
                showPreviewOverlay = true
            }
        }
        previousSplashEnabled = splashEnabled
    }
    LaunchedEffect(splashShapePreference) {
        if (splashShapePreference != previousSplashShape) {
            previousSplashShape = splashShapePreference
            if (splashEnabled) {
                previewReplayTrigger++
                if (homeBackgroundStyle != HomeBackgroundStyle.PARTICLES) {
                    showPreviewOverlay = true
                }
            }
        }
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(rootBackgroundColor)
            .let { if (sharedParticleEngine != null) it.particleRipples(sharedParticleEngine) else it },
    ) {
        val appState = rememberScaffoldAppState(
            activity = activity,
            navController = navController,
            playerViewModel = playerViewModel,
            updateChannel = updateChannel,
            maxHeight = maxHeight,
            pendingIntent = pendingIntent,
            onClearPendingIntent = onClearPendingIntent,
            onHandleIntent = onHandleIntent,
        )

        val isAppContentObscuredState = remember(playerExpansionFraction) {
            derivedStateOf { playerExpansionFraction() >= 0.99f }
        }
        val homeBackdropAlphaProvider: () -> Float = remember(playerExpansionFraction, disableAnimations) {
            {
                val playerProgress = if (disableAnimations) 0f else playerExpansionFraction().coerceIn(0f, 1f)
                homeBackdropFadeAlpha(playerProgress)
            }
        }

        val scaffoldGlassState = rememberScaffoldGlassState(blurNavBar = appState.blurNavBar)
        val (disableBlur) = rememberPreference(DisableBlurKey, false)
        val (transitionBlur) = rememberPreference(TransitionBlurKey, true)
        val (swipeToSongEnabled) = rememberPreference(SwipeToSongKey, false)
        val (cropThumbnailToSquare) = rememberPreference(CropThumbnailToSquareKey, false)
        val (pixelMascotOverlayEnabled) = rememberPreference(PixelMascotOverlayEnabledKey, defaultValue = true)
        val glassConfig = remember(disableBlur, appState.blurRadius, disableAnimations) {
            GlassConfig(
                disableBlur = disableBlur,
                blurStrengthPx = (appState.blurRadius / SettingsDimensions.BlurRadiusDefault) * 25f,
                enableProgressiveBlur = !disableAnimations,
            )
        }

        val snackbarHostState = remember { SnackbarHostState() }
        val popupSheetHost = remember { YumaPopupSheetHostState() }
        val scrollCurveSpec = remember(scrollCurveEnabled) { ScrollCurveSpec(enabled = scrollCurveEnabled) }
        val scrollCurveViewport = rememberScrollCurveViewport()

        val tokens = LocalYumaDesignTokens.current
        CompositionLocalProvider(
            LocalYumaHaptics provides appState.yumaHaptics,
            LocalHapticFeedback provides appState.customHaptic,
            LocalAnimationsDisabled provides disableAnimations,
            LocalAnimationLevel provides animationLevel,
            LocalSettingsLayout provides settingsLayout,
            LocalPureBlack provides pureBlack,
            LocalSwipeToSong provides swipeToSongEnabled,
            LocalCropThumbnailToSquare provides cropThumbnailToSquare,
            LocalBlurDisabled provides (scaffoldGlassState.effectiveGlassState == null),
            LocalTransitionBlurEnabled provides (transitionBlur && !disableBlur && !disableAnimations && !tokens.pixelCornersEnabled),
            LocalGlassConfig provides glassConfig,
            LocalMarqueeEnabled provides marqueeEnabled,
            LocalScrollCurveSpec provides scrollCurveSpec,
            LocalScrollCurveViewport provides scrollCurveViewport,
            LocalHomeBackgroundStyle provides HomeBackgroundSettings(
                style = homeBackgroundStyle,
                parallaxEnabled = homeBackgroundParallaxEnabled,
                parallaxSensitivity = homeBackgroundParallaxStrength,
                brightness = homeBackgroundBrightness,
                dotGridWave = homeBackgroundDotGridWave,
            ),
            LocalDatabase provides database,
            LocalContentColor provides if (pureBlack) Color.White else contentColorFor(MaterialTheme.colorScheme.surface),
            LocalPlayerConnection provides playerConnection,
            LocalPlayerAwareWindowInsets provides appState.playerAwareWindowInsets,
            LocalDownloadUtil provides downloadUtil,
            LocalShimmerTheme provides ShimmerTheme,
            LocalSyncUtils provides syncUtils,
            LocalSnackbarHostState provides snackbarHostState,
            LocalMenuState provides menuState,
            LocalYumaPopupSheetHost provides popupSheetHost,
            LocalGlobalVisibility provides isHomeScreenVisible,
            LocalPlayerIsExpanded provides appState.playerBottomSheetState.isExpanded,
            LocalAppContentObscured provides isAppContentObscuredState,
            LocalPlayerBackdropAlpha provides homeBackdropAlphaProvider,
        ) {
            val currentRoute = appState.navBackStackEntry?.destination?.route
            val cleanCurrentRoute = currentRoute?.substringBefore('?')
            val isDownloadsRoute =
                cleanCurrentRoute == "auto_playlist/downloaded" ||
                    (cleanCurrentRoute == "auto_playlist/{playlist}" &&
                        appState.navBackStackEntry?.arguments?.getString("playlist") == "downloaded")
            val isOpaqueDetailRoute = (isArtworkDetailRoute(currentRoute) && !isDownloadsRoute) ||
                currentRoute == "spotify_liked_songs" ||
                currentRoute?.startsWith("year_in_music") == true
            val isBgVisible = LocalGlobalVisibility.current &&
                contentVisible &&
                !LocalAppContentObscured.current.value &&
                !isOpaqueDetailRoute
            if (sharedParticleEngine != null) {
                SplashOverlay(
                    isDark = useDarkTheme,
                    onBurstStart = onBurstStart,
                    onPrewarmStart = onPrewarmStart,
                    onDismiss = onSplashDismiss,
                    persistAsBackground = true,
                    externalEngine = sharedParticleEngine,
                    playIntro = shouldPlayParticlesIntro,
                    isBackgroundVisible = isBgVisible,
                    backgroundBrightness = homeBackgroundBrightness,
                    replayTrigger = previewReplayTrigger,
                )
            } else {
                ScreenBackground(
                    isVisible = isBgVisible,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (contentMounted || !splashEnabled) {
                Row(
                    modifier = Modifier
                        .graphicsLayer {
                            val alphaValue = contentAlpha()
                            alpha = alphaValue
                            translationY = (1f - alphaValue) * SplashRevealRiseDp.dp.toPx()
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                        .pointerInput(contentVisible) {
                            if (!contentVisible) {
                                awaitPointerEventScope {
                                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                                }
                            }
                        },
                ) {
                    val barScrollVisibility = rememberBarScrollVisibility()

                    ScaffoldNavigationRailChrome(
                        appState = appState,
                        glassState = scaffoldGlassState.effectiveGlassState,
                        disableAnimations = disableAnimations,
                        pureBlack = pureBlack,
                    )

                    Box(
                        modifier = Modifier.fillMaxSize().nestedScroll(barScrollVisibility.nestedScrollConnection),
                    ) {
                        ScaffoldChrome(
                            appState = appState,
                            navController = navController,
                            scaffoldGlassState = scaffoldGlassState,
                            pureBlack = pureBlack,
                            splashDone = splashDone,
                            disableAnimations = disableAnimations,
                        ) {
        CompositionLocalProvider(LocalGlassState provides scaffoldGlassState.effectiveGlassState) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .scrollCurveViewport(scrollCurveViewport),
                                ) {
                                    ScaffoldBody(
                                        navController = navController,
                                        appState = appState,
                                        scaffoldGlassState = scaffoldGlassState,
                                        updateChannel = updateChannel,
                                        playerExpansionFraction = playerExpansionFraction,
                                    )
                                }
                            }
                        }

                        val isPlayerSheetBackdropActive by remember(menuState, popupSheetHost, disableAnimations) {
                            derivedStateOf {
                                if (disableAnimations) {
                                    false
                                } else {
                                    val menuProgress = menuState.progressProvider().coerceIn(0f, 1f)
                                    val popupProgress =
                                        (popupSheetHost.progressProvider?.invoke() ?: 0f).coerceIn(0f, 1f)
                                    maxOf(menuProgress, popupProgress) > 0.001f
                                }
                            }
                        }

                        // Note: scaffoldGlassState.effectiveGlassState is shared across
                        // ScaffoldBody, PlayerOverlayHost, YumaPopupSheetHost, and YumaSnackbarPillHost,
                        // so discard() is intentionally skipped here to avoid flashing overlays to foundationColor.
                        PlayerOverlayScope(
                            playerViewModel = playerViewModel,
                            navController = navController,
                            appState = appState,
                            scaffoldGlassState = scaffoldGlassState,
                            menuState = menuState,
                            popupSheetHost = popupSheetHost,
                            isPlayerSheetBackdropActive = isPlayerSheetBackdropActive,
                            systemBarController = systemBarController,
                            activity = activity,
                            aodModeLaunchRequestCount = aodModeLaunchRequestCount,
                            onResetAodLaunchRequestCount = onResetAodLaunchRequestCount,
                            useDarkTheme = useDarkTheme,
                            pureBlack = pureBlack,
                            disableAnimations = disableAnimations,
                            onExpansionFraction = onExpansionFraction,
                            scrollVisibilityFactor = barScrollVisibility.scrollVisibilityFactor,
                            modifier = Modifier.fillMaxSize(),
                        )

                        MascotOverlayScope(
                            playerViewModel = playerViewModel,
                            playerConnection = playerConnection,
                            pixelMascotOverlayEnabled = pixelMascotOverlayEnabled,
                            appState = appState,
                            snackbarHostState = snackbarHostState,
                            modifier = Modifier.fillMaxSize(),
                        )

                        CompositionLocalProvider(LocalGlassState provides scaffoldGlassState.effectiveGlassState) {
                            YumaPopupSheetHost(state = popupSheetHost, modifier = Modifier.fillMaxSize())
                        }

                        GlobalDialogsHost(
                            navController = navController,
                            networkBannerState = appState.networkBannerState,
                            pendingBackupRestoreUri = pendingBackupRestoreUri,
                            onDismissBackupRestore = onClearPendingBackupRestoreUri,
                            splashDone = splashDone,
                            shouldShowTopBar = appState.shouldShowTopBar,
                            topInset = appState.topInset,
                            updateChannel = updateChannel,
                            coroutineScope = appState.coroutineScope,
                        )

                        YumaSnackbarPillHost(
                            hostState = snackbarHostState,
                            glassState = scaffoldGlassState.effectiveGlassState,
                            blurRadius = appState.blurRadius,
                            pureBlack = pureBlack,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 36.dp, start = 16.dp, end = 16.dp),
                        )
                    }
                }
            }
            if (sharedParticleEngine == null && splashEnabled && (!splashDone || showPreviewOverlay)) {
                key(previewReplayTrigger) {
                    SplashOverlay(
                        isDark = useDarkTheme,
                        onBurstStart = onBurstStart,
                        onPrewarmStart = onPrewarmStart,
                        onDismiss = {
                            showPreviewOverlay = false
                            if (!splashDone) onSplashDismiss()
                        },
                        persistAsBackground = false,
                        includeFloaters = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerOverlayScope(
    playerViewModel: PlayerViewModel,
    navController: NavHostController,
    appState: ScaffoldAppState,
    scaffoldGlassState: ScaffoldGlassState,
    menuState: MenuState,
    popupSheetHost: YumaPopupSheetHostState,
    isPlayerSheetBackdropActive: Boolean,
    systemBarController: SystemBarController,
    activity: ComponentActivity,
    aodModeLaunchRequestCount: Int,
    onResetAodLaunchRequestCount: () -> Unit,
    useDarkTheme: Boolean,
    pureBlack: Boolean,
    disableAnimations: Boolean,
    onExpansionFraction: (() -> Float) -> Unit,
    scrollVisibilityFactor: Float,
    modifier: Modifier = Modifier,
) {
    val trackVideoKey by playerViewModel.trackVideoKey.collectAsStateWithLifecycle()
    val resolvedVideo = rememberResolvedTrackVideo(
        key = trackVideoKey,
        forceTrackEnabled = YouTubeVideoModeState.isFullscreen,
    )
    CompositionLocalProvider(LocalResolvedTrackVideo provides resolvedVideo) {
        PlayerOverlayHost(
            modifier = modifier
                .yumaSheetBackdropRecession(
                    progressProvider = {
                        val menuProgress =
                            if (disableAnimations) 0f else menuState.progressProvider().coerceIn(0f, 1f)
                        val popupProgress =
                            if (disableAnimations) {
                                0f
                            } else {
                                (popupSheetHost.progressProvider?.invoke() ?: 0f).coerceIn(0f, 1f)
                            }
                        maxOf(menuProgress, popupProgress)
                    },
                    alphaProvider = { 1f },
                    enabled = !disableAnimations,
                    disableOffscreen = !isPlayerSheetBackdropActive,
                ),
            navController = navController,
            sheetState = appState.playerBottomSheetState,
            shouldShowNav = appState.shouldShowNavigationBar,
            isYearInMusic = appState.isYearInMusicScreen,
            useRail = appState.useRail,
            glassState = scaffoldGlassState.effectiveGlassState,
            blurRadius = appState.blurRadius,
            pureBlack = pureBlack,
            playerViewModel = playerViewModel,
            blurNavBar = appState.blurNavBar,
            homeViewModel = appState.homeViewModel,
            systemBarController = systemBarController,
            window = activity.window,
            aodModeLaunchRequestCount = aodModeLaunchRequestCount,
            onResetAodLaunchRequestCount = onResetAodLaunchRequestCount,
            useDarkTheme = useDarkTheme,
            shouldShowHomeShuffleButton = appState.shouldShowHomeShuffleButton,
            navigationItems = appState.navigationItems,
            navBackStackEntry = appState.navBackStackEntry,
            handlePrimaryNavigationClick = appState.handlePrimaryNavigationClick,
            onSearchItemDoubleClick = {
                appState.searchState.onSearchSourceChange(SearchSource.ONLINE)
                appState.searchState.openSearch()
            },
            disableAnimations = disableAnimations,
            navVisibleHeight = appState.navVisibleHeight,
            floatingToolbarBottomPadding = appState.floatingToolbarBottomPadding,
            onExpansionFraction = onExpansionFraction,
            scrollVisibilityFactor = scrollVisibilityFactor,
        )

        if (YouTubeVideoModeState.isFullscreen) {
            VideoModeOverlay(
                playerViewModel = playerViewModel,
                onExitFullscreen = { YouTubeVideoModeState.exitFullscreen() },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun MascotOverlayScope(
    playerViewModel: PlayerViewModel,
    playerConnection: PlayerConnection?,
    pixelMascotOverlayEnabled: Boolean,
    appState: ScaffoldAppState,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val playerUiState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val pixelMascotHiddenToast = stringResource(R.string.pixel_mascot_hidden_toast)
    val pixelMascotRestoreAction = stringResource(R.string.pixel_mascot_restore_action)
    val emptyErrorFlow = remember { MutableStateFlow<PlaybackException?>(null) }
    val idlePlaybackStateFlow = remember { MutableStateFlow(Player.STATE_IDLE) }
    val falsePlayingFlow = remember { MutableStateFlow(false) }
    val playerError by (playerConnection?.error ?: emptyErrorFlow).collectAsStateWithLifecycle()
    val playerPlaybackState by (playerConnection?.playbackState ?: idlePlaybackStateFlow).collectAsStateWithLifecycle()
    val playerIsPlaying by (playerConnection?.isPlaying ?: falsePlayingFlow).collectAsStateWithLifecycle()
    val isMascotActuallyPlaying =
        playerError == null &&
            playerIsPlaying &&
            playerPlaybackState != Player.STATE_IDLE &&
            playerPlaybackState != Player.STATE_ENDED
    YumaGlobalMascotOverlay(
        isPlaying = isMascotActuallyPlaying,
        isMixing = playerUiState.isMixing,
        isFullscreenVideo = YouTubeVideoModeState.isFullscreen,
        overlayEnabled = pixelMascotOverlayEnabled,
        isLiked = playerUiState.isLiked,
        currentTrackId = playerUiState.trackUrl.ifEmpty { null },
        bottomClearanceDp = if (appState.shouldShowNavigationBar) appState.navVisibleHeight + 80.dp else 96.dp,
        onDismissedForFiveMinutes = {
            appState.coroutineScope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = pixelMascotHiddenToast,
                    actionLabel = pixelMascotRestoreAction,
                    duration = SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) {
                    YumaMascotDismissStore.restoreNow()
                }
            }
        },
        modifier = modifier,
    )
}
