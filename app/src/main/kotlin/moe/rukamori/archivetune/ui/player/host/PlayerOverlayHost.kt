/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.ui.player.host

import android.view.Window
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.constants.FloatingToolbarHeight
import moe.rukamori.archivetune.constants.MiniPlayerBottomSpacing
import moe.rukamori.archivetune.constants.MiniPlayerHeight
import moe.rukamori.archivetune.constants.NavigationBarAnimationSpec
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.home.HomeViewModel
import moe.rukamori.archivetune.home.launchHomeShuffle
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.ui.PlayerViewModel
import moe.rukamori.archivetune.ui.component.BottomSheetState
import moe.rukamori.archivetune.ui.component.glass.GlassState
import moe.rukamori.archivetune.ui.main.LocalDatabase
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.screens.Screens
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.system.SystemBarController
import moe.rukamori.archivetune.ui.system.rememberPlayerBottomSheetState
import moe.rukamori.archivetune.ui.theme.YdsInsets

@Composable
fun PlayerOverlayHost(
    navController: NavHostController,
    shouldShowNav: Boolean,
    isYearInMusic: Boolean,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 0.dp,
    bottomInset: Dp = 0.dp,
    useRail: Boolean = false,
    glassState: GlassState? = null,
    blurNavBar: Boolean = true,
    blurRadius: Float = SettingsDimensions.BlurRadiusDefault,
    pureBlack: Boolean = false,
    playerViewModel: PlayerViewModel = hiltViewModel(),
    homeViewModel: HomeViewModel = hiltViewModel(),
    playerConnection: PlayerConnection? = LocalPlayerConnection.current,
    database: MusicDatabase? = LocalDatabase.current,
    systemBarController: SystemBarController? = null,
    window: Window? = null,
    sheetState: BottomSheetState = rememberPlayerBottomSheetState(
        maxHeight = maxHeight,
        bottomInset = bottomInset,
        shouldShowNav = shouldShowNav,
        useRail = useRail,
    ),
    aodModeLaunchRequestCount: Int = 0,
    onResetAodLaunchRequestCount: () -> Unit = {},
    useDarkTheme: Boolean = isSystemInDarkTheme(),
    shouldShowHomeShuffleButton: Boolean = false,
    navigationItems: List<Screens> = Screens.MainScreens,
    navBackStackEntry: NavBackStackEntry? = null,
    handlePrimaryNavigationClick: (Screens, Boolean) -> Unit = { _, _ -> },
    onSearchItemDoubleClick: () -> Unit = {},
    disableAnimations: Boolean = false,
    navVisibleHeight: Dp = FloatingToolbarHeight,
    floatingToolbarBottomPadding: Dp = YdsInsets.floatingToolbarBottomPadding(),
    onExpansionFraction: (() -> Float) -> Unit = {},
    scrollVisibilityFactor: Float = 1f,
) {
    val playerExpansionAnimatable = remember { Animatable(0f) }
    val expansionFraction: () -> Float = remember { { playerExpansionAnimatable.value } }
    val isPlayerExpandedForZIndex by remember { derivedStateOf { playerExpansionAnimatable.value > 0.001f } }

    SideEffect {
        onExpansionFraction(expansionFraction)
    }

    val coroutineScope = rememberCoroutineScope()

    val onShuffleClick: (() -> Unit)? = remember(shouldShowHomeShuffleButton, coroutineScope, homeViewModel, playerConnection, database) {
        if (shouldShowHomeShuffleButton) {
            {
                launchHomeShuffle(
                    coroutineScope = coroutineScope,
                    homeViewModel = homeViewModel,
                    playerConnection = playerConnection,
                    database = database,
                )
            }
        } else {
            null
        }
    }

    PlayerEffectsCoordinator(
        playerViewModel = playerViewModel,
        playerConnection = playerConnection,
        navController = navController,
        sheetState = sheetState,
        playerExpansionAnimatable = playerExpansionAnimatable,
        window = window,
        systemBarController = systemBarController,
        useDarkTheme = useDarkTheme,
        aodModeLaunchRequestCount = aodModeLaunchRequestCount,
        onResetAodLaunchRequestCount = onResetAodLaunchRequestCount,
        isYearInMusic = isYearInMusic,
    )

    val bottomNavigationBarHeight by animateDpAsState(
        targetValue = if (shouldShowNav && !useRail) navVisibleHeight else 0.dp,
        animationSpec = if (disableAnimations) snap() else NavigationBarAnimationSpec,
        label = "",
    )

    val navSlideDistance = PlayerDockGeometry.navigationBarBottomOffset(
        floatingToolbarBottomPadding = floatingToolbarBottomPadding,
        navigationBarHeight = navVisibleHeight,
    )
    val dropState = rememberMiniPlayerDropState(
        navSlideDistance = navSlideDistance,
        scrollVisibilityFactor = scrollVisibilityFactor,
        bottomNavigationBarHeight = bottomNavigationBarHeight,
    )

    val isMiniPlayerActive by remember(playerViewModel) {
        playerViewModel.uiState
            .map { it.trackUrl.isNotEmpty() }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)

    val hasBottomChrome = (shouldShowNav && !useRail) || isMiniPlayerActive
    val scrimVisibilityAlpha by animateFloatAsState(
        targetValue = if (hasBottomChrome) 1f else 0f,
        animationSpec = if (disableAnimations) snap() else tween(),
        label = "BottomScrimAlpha",
    )
    val navClearance = if (shouldShowNav && !useRail) {
        floatingToolbarBottomPadding + bottomNavigationBarHeight
    } else {
        floatingToolbarBottomPadding
    }
    val miniPlayerClearance = if (isMiniPlayerActive) {
        MiniPlayerHeight + MiniPlayerBottomSpacing
    } else {
        0.dp
    }
    val bottomScrimHeight = maxOf(bottomInset, navClearance) + miniPlayerClearance + 40.dp
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val effectiveSurfaceColor = if (pureBlack && isDarkTheme) Color.Black else MaterialTheme.colorScheme.surface

    Box(modifier = modifier) {
        if (scrimVisibilityAlpha > 0.001f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(bottomScrimHeight)
                    .graphicsLayer {
                        val expansionFade = (1f - playerExpansionAnimatable.value * 2f).coerceIn(0f, 1f)
                        alpha = scrimVisibilityAlpha * expansionFade
                    }
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                effectiveSurfaceColor.copy(alpha = 0.45f),
                                effectiveSurfaceColor.copy(alpha = 0.80f),
                                effectiveSurfaceColor,
                            ),
                        ),
                    ),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(if (isPlayerExpandedForZIndex) 2f else 0f),
        ) {
            ScopedPlayerSheet(
                playerViewModel = playerViewModel,
                playerConnection = playerConnection,
                navController = navController,
                bottomNavigationBarHeight = bottomNavigationBarHeight,
                dropState = dropState,
                glassState = glassState,
                pureBlack = pureBlack,
                blurRadius = blurRadius,
                useRail = useRail,
                onExpansionFractionChanged = { fraction ->
                    coroutineScope.launch {
                        playerExpansionAnimatable.snapTo(fraction)
                    }
                },
            )
        }

        PlayerDockHost(
            playerViewModel = playerViewModel,
            playerExpansionAnimatable = playerExpansionAnimatable,
            isPlayerExpandedForZIndex = isPlayerExpandedForZIndex,
            bottomNavigationBarHeight = bottomNavigationBarHeight,
            useRail = useRail,
            pureBlack = pureBlack,
            glassState = glassState,
            blurNavBar = blurNavBar,
            blurRadius = blurRadius,
            navVisibleHeight = navVisibleHeight,
            floatingToolbarBottomPadding = floatingToolbarBottomPadding,
            scrollVisibilityFactor = scrollVisibilityFactor,
            dropState = dropState,
            navigationItems = navigationItems,
            shouldShowHomeShuffleButton = shouldShowHomeShuffleButton,
            onShuffleClick = onShuffleClick,
            navController = navController,
            navBackStackEntry = navBackStackEntry,
            handlePrimaryNavigationClick = handlePrimaryNavigationClick,
            onSearchItemDoubleClick = onSearchItemDoubleClick,
        )
    }
}
