/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.ui.scaffold

import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.valentinilk.shimmer.LocalShimmerTheme
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.LocalBlurDisabled
import moe.rukamori.archivetune.LocalMarqueeEnabled
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import moe.rukamori.archivetune.constants.DisableBlurKey
import moe.rukamori.archivetune.constants.HomeBackgroundStyle
import moe.rukamori.archivetune.constants.SearchSource
import moe.rukamori.archivetune.constants.UpdateChannel
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.download.DownloadUtil
import moe.rukamori.archivetune.home.effects.HomeBackgroundSettings
import moe.rukamori.archivetune.home.effects.LocalHomeBackgroundStyle
import moe.rukamori.archivetune.home.effects.ScreenBackground
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.ui.PlayerViewModel
import moe.rukamori.archivetune.ui.component.BottomSheetPageState
import moe.rukamori.archivetune.ui.component.LocalBottomSheetPageState
import moe.rukamori.archivetune.ui.component.LocalMenuState
import moe.rukamori.archivetune.ui.component.MenuState
import moe.rukamori.archivetune.ui.component.glass.GlassConfig
import moe.rukamori.archivetune.ui.component.glass.LocalGlassConfig
import moe.rukamori.archivetune.ui.component.glass.LocalGlassState
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.utils.rememberPreference
import moe.rukamori.archivetune.ui.component.shimmer.ShimmerTheme
import moe.rukamori.archivetune.ui.component.splash.SplashConfig
import moe.rukamori.archivetune.ui.component.splash.SplashOverlay
import moe.rukamori.archivetune.ui.haptics.LocalYumaHaptics
import moe.rukamori.archivetune.ui.main.LocalDatabase
import moe.rukamori.archivetune.ui.main.LocalDownloadUtil
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.main.LocalSnackbarHostState
import moe.rukamori.archivetune.ui.main.LocalSyncUtils
import moe.rukamori.archivetune.ui.player.host.PlayerOverlayHost
import moe.rukamori.archivetune.ui.system.SystemBarController
import moe.rukamori.archivetune.ui.system.rememberBarScrollVisibility
import moe.rukamori.archivetune.ui.theme.LocalScrollCurveSpec
import moe.rukamori.archivetune.ui.theme.LocalScrollCurveViewport
import moe.rukamori.archivetune.ui.theme.ScrollCurveSpec
import moe.rukamori.archivetune.ui.theme.rememberScrollCurveViewport
import moe.rukamori.archivetune.ui.theme.scrollCurveViewport
import moe.rukamori.archivetune.ui.utils.LocalAppContentObscured
import moe.rukamori.archivetune.ui.utils.LocalGlobalVisibility
import moe.rukamori.archivetune.ui.utils.LocalPlayerIsExpanded
import moe.rukamori.archivetune.utils.SyncUtils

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
    bottomSheetPageState: BottomSheetPageState,
    menuState: MenuState,
    updateChannel: UpdateChannel,
    isHomeScreenVisible: Boolean,
    playerExpansionFraction: () -> Float = { 0f },
    onExpansionFraction: (() -> Float) -> Unit,
    disableAnimations: Boolean,
    marqueeEnabled: Boolean = true,
    scrollCurveEnabled: Boolean = true,
    splashEnabled: Boolean,
    useDarkTheme: Boolean,
    pureBlack: Boolean,
    hasAmbientCanvas: Boolean = false,
    homeBackgroundStyle: HomeBackgroundStyle,
    homeBackgroundParallaxEnabled: Boolean,
    homeBackgroundParallaxStrength: Float,
    homeBackgroundBrightness: Float,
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
    val rootBackgroundColor = when {
        hasAmbientCanvas -> Color.Transparent
        pureBlack -> Color.Black
        else -> MaterialTheme.colorScheme.surface
    }
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(rootBackgroundColor),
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
            derivedStateOf { playerExpansionFraction() >= 0.98f }
        }

        val scaffoldGlassState = rememberScaffoldGlassState(blurNavBar = appState.blurNavBar)
        val (disableBlur) = rememberPreference(DisableBlurKey, false)
        val glassConfig = remember(disableBlur, appState.blurRadius, disableAnimations) {
            GlassConfig(
                disableBlur = disableBlur,
                blurStrengthPx = (appState.blurRadius / SettingsDimensions.BlurRadiusDefault) * 25f,
                enableProgressiveBlur = !disableAnimations,
            )
        }

        val snackbarHostState = remember { SnackbarHostState() }
        val scrollCurveSpec = remember(scrollCurveEnabled) { ScrollCurveSpec(enabled = scrollCurveEnabled) }
        val scrollCurveViewport = rememberScrollCurveViewport()

        CompositionLocalProvider(
            LocalYumaHaptics provides appState.yumaHaptics,
            LocalHapticFeedback provides appState.customHaptic,
            LocalAnimationsDisabled provides disableAnimations,
            LocalBlurDisabled provides (scaffoldGlassState.effectiveGlassState == null),
            LocalGlassConfig provides glassConfig,
            LocalMarqueeEnabled provides marqueeEnabled,
            LocalScrollCurveSpec provides scrollCurveSpec,
            LocalScrollCurveViewport provides scrollCurveViewport,
            LocalHomeBackgroundStyle provides HomeBackgroundSettings(homeBackgroundStyle, homeBackgroundParallaxEnabled, homeBackgroundParallaxStrength, homeBackgroundBrightness),
            LocalDatabase provides database,
            LocalContentColor provides if (pureBlack) Color.White else contentColorFor(MaterialTheme.colorScheme.surface),
            LocalPlayerConnection provides playerConnection,
            LocalPlayerAwareWindowInsets provides appState.playerAwareWindowInsets,
            LocalDownloadUtil provides downloadUtil,
            LocalShimmerTheme provides ShimmerTheme,
            LocalSyncUtils provides syncUtils,
            LocalSnackbarHostState provides snackbarHostState,
            LocalBottomSheetPageState provides bottomSheetPageState,
            LocalMenuState provides menuState,
            LocalGlobalVisibility provides isHomeScreenVisible,
            LocalPlayerIsExpanded provides appState.playerBottomSheetState.isExpanded,
            LocalAppContentObscured provides isAppContentObscuredState,
        ) {
            ScreenBackground(
                isVisible = LocalGlobalVisibility.current && contentVisible && !LocalAppContentObscured.current.value,
                modifier = Modifier.fillMaxSize(),
            )
            if (contentMounted || !splashEnabled) {
                Row(
                    modifier = Modifier
                        .graphicsLayer {
                            val alphaValue = contentAlpha()
                            alpha = alphaValue
                            translationY = (1f - alphaValue) * SplashConfig.Reveal.RISE_DP.dp.toPx()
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
                            val snackbarHostState = remember { SnackbarHostState() }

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

                        PlayerOverlayHost(
                            modifier = Modifier.fillMaxSize(),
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
                            scrollVisibilityFactor = barScrollVisibility.scrollVisibilityFactor,
                        )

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

                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = 16.dp),
                        )
                    }
                }
            }
            if (splashEnabled) {
                SplashOverlay(
                    isDark = useDarkTheme,
                    onBurstStart = onBurstStart,
                    onPrewarmStart = onPrewarmStart,
                    onDismiss = onSplashDismiss,
                )
            }
        }
    }
}
