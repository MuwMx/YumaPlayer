/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.scaffold

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.constants.InnerTubeCookieKey
import re.muwmix.yuma.constants.SpotifyAccountAvatarUrlKey
import re.muwmix.yuma.constants.SpotifyAccountNameKey
import re.muwmix.yuma.constants.SpotifyConnectedKey
import re.muwmix.yuma.constants.UseSpotifyHomeKey
import re.muwmix.yuma.innertube.utils.hasYouTubeLoginCookie
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.screens.Screens
import re.muwmix.yuma.ui.screens.news.NewsViewModel
import re.muwmix.yuma.ui.screens.search.OnlineSearchResultRoutePrefix
import re.muwmix.yuma.ui.screens.search.SearchMorphingTopBar
import re.muwmix.yuma.ui.state.UpdateState
import re.muwmix.yuma.utils.rememberPreference

@Composable
internal fun ScaffoldNavigationRailChrome(
    appState: ScaffoldAppState,
    modifier: Modifier = Modifier,
    glassState: GlassState? = null,
    disableAnimations: Boolean = LocalAnimationsDisabled.current,
    pureBlack: Boolean = false,
) {
    ScaffoldNavigationRail(
        visible = appState.useRail && appState.shouldShowNavigationBar,
        isTvDevice = appState.isTvDevice,
        useRail = appState.useRail,
        active = appState.searchState.active,
        currentRoute = appState.currentRoute,
        navigationItems = appState.navigationItems,
        topLevelScreens = appState.topLevelScreens,
        navBackStackEntry = appState.navBackStackEntry,
        disableAnimations = disableAnimations,
        pureBlack = pureBlack,
        playerBottomSheetState = appState.playerBottomSheetState,
        tvRailFocusRequester = appState.searchState.tvRailFocusRequester,
        searchBarFocusRequester = appState.searchState.searchBarFocusRequester,
        contentAreaFocusRequester = appState.searchState.contentAreaFocusRequester,
        onPrimaryNavigationClick = appState.handlePrimaryNavigationClick,
        glassState = glassState,
        modifier = modifier,
    )
}

@Composable
internal fun ScaffoldTopBarChrome(
    appState: ScaffoldAppState,
    navController: NavHostController,
    scaffoldGlassState: ScaffoldGlassState,
    modifier: Modifier = Modifier,
    pureBlack: Boolean = false,
    splashDone: Boolean = true,
    disableAnimations: Boolean = LocalAnimationsDisabled.current,
) {
    val accountName by appState.homeViewModel.accountName.collectAsStateWithLifecycle()
    val accountImageUrl by appState.homeViewModel.accountImageUrl.collectAsStateWithLifecycle()
    val accountAccentColor by appState.homeViewModel.accountAccentColor.collectAsStateWithLifecycle()
    val innerTubeCookie by rememberPreference(InnerTubeCookieKey, "")
    val isYtmLoggedIn = remember(innerTubeCookie) { hasYouTubeLoginCookie(innerTubeCookie) }
    val spotifyConnected by rememberPreference(SpotifyConnectedKey, false)
    val spotifyAccountName by rememberPreference(SpotifyAccountNameKey, "")
    val spotifyAvatarUrl by rememberPreference(SpotifyAccountAvatarUrlKey, "")
    val useSpotifyHome by rememberPreference(UseSpotifyHomeKey, false)
    val showSpotifyProfile = spotifyConnected && (useSpotifyHome || !isYtmLoggedIn)
    val resolvedAvatarUrl = if (showSpotifyProfile) spotifyAvatarUrl.ifBlank { accountImageUrl } else accountImageUrl
    val resolvedAccountName = if (showSpotifyProfile) spotifyAccountName.ifBlank { accountName } else accountName

    val isSearchResultRoute = appState.currentRoute?.startsWith(OnlineSearchResultRoutePrefix) == true

    Box(modifier = modifier.fillMaxWidth()) {
        if (appState.currentRoute == Screens.Search.route || isSearchResultRoute) {
            val newsViewModel: NewsViewModel = hiltViewModel()
            val hasUnreadNews by newsViewModel.hasUnreadNews.collectAsStateWithLifecycle()
            val hasUpdate =
                splashDone &&
                    (appState.updateState is UpdateState.SoftUpdate || appState.updateState is UpdateState.CriticalUpdate)
            val searchHeaderConnection =
                appState.scrollController.searchScrollBehavior.nestedScrollConnection as? HeaderScrollConnection
            val collapseProgress: () -> Float = remember(searchHeaderConnection) {
                {
                    if (searchHeaderConnection?.isBound == true) {
                        searchHeaderConnection.scrollProgress()
                    } else {
                        0f
                    }
                }
            }
            SearchMorphingTopBar(
                searchState = appState.searchState,
                navController = navController,
                collapseProgress = collapseProgress,
                glassState = scaffoldGlassState.effectiveGlassState,
                isMiniPlayerVisible = appState.isMiniPlayerVisible,
                disableAnimations = disableAnimations,
                pureBlack = pureBlack,
                blurRadius = appState.blurRadius,
                blurNavBar = appState.blurNavBar,
                avatarUrl = resolvedAvatarUrl,
                accountName = resolvedAccountName,
                accentColor = accountAccentColor,
                hasUnreadNews = hasUnreadNews,
                hasUpdate = hasUpdate,
                isSearchResultRoute = isSearchResultRoute,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        } else {
            ScaffoldTopAppBar(
                visible = appState.shouldShowTopBar,
                navController = navController,
                navBackStackEntry = appState.navBackStackEntry,
                scrollController = appState.scrollController,
                useRail = appState.useRail,
                pureBlack = pureBlack,
                splashDone = splashDone,
                updateState = appState.updateState,
                avatarUrl = resolvedAvatarUrl,
                accountName = resolvedAccountName,
                accentColor = accountAccentColor,
                glassState = scaffoldGlassState.effectiveGlassState,
                blurRadius = appState.blurRadius,
                blurNavBar = appState.blurNavBar,
            )
            ScaffoldSearchBarHost(
                searchState = appState.searchState,
                navController = navController,
                navBackStackEntry = appState.navBackStackEntry,
                navigationItems = appState.navigationItems,
                searchGlassState = scaffoldGlassState.effectiveGlassState,
                isMiniPlayerVisible = appState.isMiniPlayerVisible,
                disableAnimations = disableAnimations,
                pureBlack = pureBlack,
                blurRadius = appState.blurRadius,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }
}

@Composable
internal fun ScaffoldChrome(
    appState: ScaffoldAppState,
    navController: NavHostController,
    scaffoldGlassState: ScaffoldGlassState,
    modifier: Modifier = Modifier,
    pureBlack: Boolean = false,
    splashDone: Boolean = true,
    disableAnimations: Boolean = LocalAnimationsDisabled.current,
    content: @Composable () -> Unit,
) {
    @Suppress("UnusedMaterial3ScaffoldPaddingParameter")
    Scaffold(
        topBar = {
            ScaffoldTopBarChrome(
                appState = appState,
                navController = navController,
                scaffoldGlassState = scaffoldGlassState,
                pureBlack = pureBlack,
                splashDone = splashDone,
                disableAnimations = disableAnimations,
            )
        },
        bottomBar = {},
        containerColor = Color.Transparent,
        modifier = modifier.fillMaxSize(),
    ) { _ ->
        content()
    }
}
