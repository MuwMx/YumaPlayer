// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.search

import android.content.Intent
import android.graphics.Shader
import android.os.Build
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.AppBarHeight
import re.muwmix.yuma.constants.DisableBlurKey
import re.muwmix.yuma.constants.OnlineSearchEngine
import re.muwmix.yuma.constants.OnlineSearchEngineKey
import re.muwmix.yuma.constants.SearchSource
import re.muwmix.yuma.constants.SpotifyConnectedKey
import re.muwmix.yuma.spotify.Spotify
import re.muwmix.yuma.ui.component.glass.GlassPillBackground
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.scaffold.HeaderGlassBackdrop
import re.muwmix.yuma.ui.scaffold.HomeTopBarAccountMenu
import re.muwmix.yuma.ui.scaffold.ScaffoldSearchResults
import re.muwmix.yuma.ui.scaffold.ScaffoldSearchState
import re.muwmix.yuma.ui.scaffold.rememberOnlineSearchSort
import re.muwmix.yuma.ui.scaffold.rememberVoiceSearchLauncher
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.YumaMotion
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference

internal val SearchMorphingTravel = 62.dp

@Composable
internal fun SearchMorphingTopBar(
    searchState: ScaffoldSearchState,
    navController: NavHostController,
    collapseProgress: () -> Float,
    glassState: GlassState?,
    isMiniPlayerVisible: Boolean,
    disableAnimations: Boolean,
    pureBlack: Boolean,
    blurRadius: Float,
    blurNavBar: Boolean,
    avatarUrl: String?,
    accountName: String,
    accentColor: Color?,
    hasUnreadNews: Boolean,
    hasUpdate: Boolean,
    isSearchResultRoute: Boolean = false,
    isSearchTab: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val activeProgressState = animateFloatAsState(
        targetValue = if (searchState.active) 1f else 0f,
        animationSpec = YumaMotion.morphSpec<Float>(),
        label = "SearchMorphingActiveProgress",
    )
    val effectiveCollapseProgress: () -> Float = remember(collapseProgress, isSearchResultRoute) {
        if (isSearchResultRoute) {
            { 1f }
        } else {
            collapseProgress
        }
    }
    val progress: () -> Float = remember(effectiveCollapseProgress, activeProgressState) {
        {
            val collapse = effectiveCollapseProgress().coerceIn(0f, 1f)
            val active = activeProgressState.value.coerceIn(0f, 1f)
            maxOf(collapse, active)
        }
    }
    val resultsMounted by remember(searchState) {
        derivedStateOf { searchState.active || activeProgressState.value > 0.001f }
    }
    val density = LocalDensity.current
    val travelPx = remember(density) { with(density) { SearchMorphingTravel.toPx() } }

    val voiceSearchLauncher = rememberVoiceSearchLauncher(searchState)
    val (disableBlur) = rememberPreference(DisableBlurKey, false)
    val isTopBlurActive =
        blurNavBar &&
            !disableBlur &&
            !disableAnimations &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            glassState != null
    val spotifyConnected by rememberPreference(SpotifyConnectedKey, false)
    val isSpotifyAuthenticated = spotifyConnected && Spotify.isAuthenticated()
    var onlineSearchEngine by rememberEnumPreference(OnlineSearchEngineKey, OnlineSearchEngine.YOUTUBE_MUSIC)
    val effectiveSearchEngine =
        if (isSpotifyAuthenticated && onlineSearchEngine == OnlineSearchEngine.SPOTIFY) {
            OnlineSearchEngine.SPOTIFY
        } else {
            OnlineSearchEngine.YOUTUBE_MUSIC
        }
    val placeholderResId =
        when (searchState.searchSource) {
            SearchSource.LOCAL -> R.string.search_library
            SearchSource.ONLINE -> {
                if (effectiveSearchEngine == OnlineSearchEngine.SPOTIFY) {
                    R.string.search_spotify
                } else {
                    R.string.search_yt_music
                }
            }
        }
    val launchVoiceSearch: () -> Unit = remember(voiceSearchLauncher) {
        {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            }
            runCatching { voiceSearchLauncher.launch(intent) }
        }
    }

    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val (onlineSearchViewModel, onlineSearchSortState) = rememberOnlineSearchSort(currentBackStackEntry)
    val onlineSearchSort by onlineSearchSortState
    val searchViewModel = onlineSearchViewModel
    val sortMenu: (@Composable () -> Unit)? =
        if (
            isSearchResultRoute &&
                searchViewModel != null &&
                effectiveSearchEngine == OnlineSearchEngine.YOUTUBE_MUSIC
        ) {
            {
                OnlineSearchSortMenu(
                    selectedSort = onlineSearchSort,
                    onSortSelected = searchViewModel::updateSort,
                )
            }
        } else {
            null
        }

    BackHandler(enabled = searchState.active) {
        searchState.onActiveChange(false)
    }

    Box(modifier = modifier.fillMaxWidth()) {
        if (resultsMounted) {
            val containerColor = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainer
            val fixedTintAlpha =
                if (pureBlack) {
                    SettingsDimensions.HazePureBlackTintAlpha
                } else {
                    SettingsDimensions.HazeDefaultTintAlpha
                }
            val showFullscreenBlur =
                glassState != null && !disableBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = activeProgressState.value.coerceIn(0f, 1f)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
            ) {
                if (showFullscreenBlur) {
                    GlassPillBackground(
                        state = glassState,
                        blurRadius = { SettingsDimensions.BlurRadiusDefault },
                        tint = containerColor.copy(alpha = fixedTintAlpha),
                        foundationColor = containerColor,
                        shape = RectangleShape,
                        tileMode = Shader.TileMode.CLAMP,
                        bleed = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(if (pureBlack) Color.Black else MaterialTheme.colorScheme.surface),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val active = activeProgressState.value.coerceIn(0f, 1f)
                        translationY = (1f - active) * travelPx
                        scaleX = 0.94f + 0.06f * active
                        scaleY = 0.96f + 0.04f * active
                        alpha = active
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(top = AppBarHeight),
                ) {
                    ScaffoldSearchResults(
                        searchSource = searchState.searchSource,
                        query = searchState.query,
                        onQueryChange = searchState.onQueryChange,
                        onDismiss = { searchState.onActiveChange(false) },
                        navController = navController,
                        isMiniPlayerVisible = isMiniPlayerVisible,
                        disableAnimations = disableAnimations,
                        pureBlack = pureBlack,
                    )
                }
            }
        }

        HeaderGlassBackdrop(
            progress = progress,
            glassState = if (isTopBlurActive && !resultsMounted) glassState else null,
            pureBlack = pureBlack,
            hasCollapsibleHeader = false,
            alwaysShowFallback = false,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        if (isSearchTab && !isSearchResultRoute && !searchState.active) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(AppBarHeight),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = SettingsDimensions.ScreenHorizontalPadding),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.graphicsLayer {
                            val p = progress()
                            translationY = -travelPx * p
                            val scale = 1f - 0.18f * p
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            alpha = (1f - p * 1.6f).coerceIn(0f, 1f)
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.about_appbar),
                            contentDescription = null,
                            modifier = Modifier
                                .size(35.dp)
                                .padding(end = 6.dp),
                        )
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        SearchMorphingPill(
            searchState = searchState,
            placeholderResId = placeholderResId,
            effectiveSearchEngine = effectiveSearchEngine,
            isSpotifyAuthenticated = isSpotifyAuthenticated,
            collapseProgress = effectiveCollapseProgress,
            activeProgress = { activeProgressState.value },
            pureBlack = pureBlack,
            onToggleEngine = { onlineSearchEngine = effectiveSearchEngine.toggle() },
            onVoiceSearch = launchVoiceSearch,
            isSearchResultRoute = isSearchResultRoute,
            onNavigateBack = { navController.popBackStack() },
            sortMenu = sortMenu,
        )

        Box(
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(AppBarHeight),
            contentAlignment = Alignment.CenterEnd,
        ) {
            AnimatedVisibility(
                visible = isSearchTab && !searchState.active && !isSearchResultRoute,
                enter = fadeIn(YumaMotion.morphSpec<Float>()),
                exit = fadeOut(YumaMotion.morphSpec<Float>()),
                modifier = Modifier.padding(end = SettingsDimensions.ScreenHorizontalPadding),
            ) {
                HomeTopBarAccountMenu(
                    avatarUrl = avatarUrl,
                    accountName = accountName,
                    hasUnreadNews = hasUnreadNews,
                    hasUpdate = hasUpdate,
                    onNavigateProfile = { navController.navigate("account") },
                    onNavigateHistory = { navController.navigate("history") },
                    onNavigateNews = { navController.navigate("news") },
                    onNavigateNewRelease = { navController.navigate("new_release") },
                    onNavigateSettings = { navController.navigate("settings") },
                    accentColor = accentColor,
                    glassState = glassState,
                    blurRadius = blurRadius,
                    blurNavBar = blurNavBar,
                    pureBlack = pureBlack,
                )
            }
        }
    }
}
