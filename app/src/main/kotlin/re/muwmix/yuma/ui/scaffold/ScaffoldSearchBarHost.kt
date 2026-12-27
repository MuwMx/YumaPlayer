/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.scaffold

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastAny
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.OnlineSearchEngine
import re.muwmix.yuma.constants.OnlineSearchEngineKey
import re.muwmix.yuma.constants.SearchSource
import re.muwmix.yuma.constants.SpotifyConnectedKey
import re.muwmix.yuma.spotify.Spotify
import re.muwmix.yuma.ui.component.IconButton
import re.muwmix.yuma.ui.component.TopSearch
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.screens.Screens
import re.muwmix.yuma.ui.screens.search.OnlineSearchResultRoutePrefix
import re.muwmix.yuma.ui.screens.search.OnlineSearchSortMenu
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import re.muwmix.yuma.ui.utils.backToMain
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScaffoldSearchBarHost(
    searchState: ScaffoldSearchState,
    navController: NavHostController,
    navBackStackEntry: NavBackStackEntry?,
    navigationItems: List<Screens>,
    searchGlassState: GlassState?,
    isMiniPlayerVisible: Boolean,
    disableAnimations: Boolean,
    pureBlack: Boolean,
    blurRadius: Float,
    modifier: Modifier = Modifier,
) {
    val voiceSearchLauncher = rememberVoiceSearchLauncher(searchState)
    val (onlineSearchViewModel, onlineSearchSortState) = rememberOnlineSearchSort(navBackStackEntry)
    val onlineSearchSort by onlineSearchSortState
    val spotifyConnected by rememberPreference(SpotifyConnectedKey, false)
    val isSpotifyAuthenticated = spotifyConnected && Spotify.isAuthenticated()
    var onlineSearchEngine by rememberEnumPreference(OnlineSearchEngineKey, OnlineSearchEngine.YOUTUBE_MUSIC)
    val effectiveSearchEngine =
        if (isSpotifyAuthenticated && onlineSearchEngine == OnlineSearchEngine.SPOTIFY) {
            OnlineSearchEngine.SPOTIFY
        } else {
            OnlineSearchEngine.YOUTUBE_MUSIC
        }
    val currentRoute = navBackStackEntry?.destination?.route

    AnimatedVisibility(
        visible = searchState.active || currentRoute?.startsWith(OnlineSearchResultRoutePrefix) == true,
        enter = fadeIn(animationSpec = tween(durationMillis = if (disableAnimations) 0 else 300)),
        exit = fadeOut(animationSpec = tween(durationMillis = if (disableAnimations) 0 else 200)),
    ) {
        TopSearch(
            query = searchState.query,
            onQueryChange = searchState.onQueryChange,
            onSearch = searchState.onSearch,
            active = searchState.active,
            onActiveChange = searchState.onActiveChange,
            searchContentDescription = stringResource(R.string.content_desc_search),
            suggestionsAvailableDescription = stringResource(R.string.content_desc_suggestions_available),
            placeholder = {
                Text(
                    text = stringResource(
                        when (searchState.searchSource) {
                            SearchSource.LOCAL -> R.string.search_library
                            SearchSource.ONLINE -> {
                                if (effectiveSearchEngine == OnlineSearchEngine.SPOTIFY) {
                                    R.string.search_spotify
                                } else {
                                    R.string.search_yt_music
                                }
                            }
                        },
                    ),
                )
            },
            leadingIcon = {
                val iconMotionDuration = if (disableAnimations) 0 else 300
                IconButton(
                    onClick = {
                        if (searchState.active) searchState.onActiveChange(false) else searchState.onActiveChange(true)
                    },
                    onLongClick = {
                        if (!searchState.active && !navigationItems.fastAny { it.route == currentRoute }) navController.backToMain()
                    },
                ) {
                    AnimatedContent(
                        targetState = searchState.active,
                        transitionSpec = {
                            (fadeIn(tween(iconMotionDuration)) + scaleIn(initialScale = 0.8f, animationSpec = tween(iconMotionDuration)))
                                .togetherWith(fadeOut(tween(iconMotionDuration)) + scaleOut(targetScale = 0.8f, animationSpec = tween(iconMotionDuration)))
                        },
                        label = "LeadingIconMorph",
                    ) { isExpanded ->
                        if (isExpanded) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_right),
                                contentDescription = null,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer(scaleX = -1f),
                            )
                        } else {
                            Icon(painterResource(R.drawable.ic_search), null)
                        }
                    }
                }
            },
            trailingIcon = {
                val iconMotionDuration = if (disableAnimations) 0 else 300
                AnimatedContent(
                    targetState = searchState.active,
                    transitionSpec = {
                        (fadeIn(tween(iconMotionDuration)) + scaleIn(initialScale = 0.85f, animationSpec = tween(iconMotionDuration)))
                            .togetherWith(fadeOut(tween(iconMotionDuration)) + scaleOut(targetScale = 0.85f, animationSpec = tween(iconMotionDuration)))
                    },
                    label = "TrailingIconMorph",
                ) { isExpanded ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isExpanded) {
                            if (searchState.query.text.isNotEmpty()) {
                                IconButton(onClick = { searchState.onQueryChange(TextFieldValue("")) }) {
                                    Icon(painterResource(R.drawable.close), null)
                                }
                            } else {
                                IconButton(
                                    onClick = {
                                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        }
                                        runCatching { voiceSearchLauncher.launch(intent) }
                                    },
                                ) {
                                    Icon(painterResource(R.drawable.mic), stringResource(R.string.voice_search))
                                }
                            }
                            if (searchState.searchSource == SearchSource.ONLINE && isSpotifyAuthenticated) {
                                val tokens = LocalYumaDesignTokens.current
                                val chipBg =
                                    if (effectiveSearchEngine == OnlineSearchEngine.SPOTIFY) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    }
                                val chipContent =
                                    if (effectiveSearchEngine == OnlineSearchEngine.SPOTIFY) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    }
                                val chipShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = if (tokens.pixelCornersEnabled) 6f else 50f)
                                Surface(
                                    onClick = { onlineSearchEngine = effectiveSearchEngine.toggle() },
                                    shape = if (tokens.pixelCornersEnabled) chipShape else CircleShape,
                                    color = if (tokens.pixelCornersEnabled) Color.Transparent else chipBg,
                                    contentColor = chipContent,
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .then(
                                            if (tokens.pixelCornersEnabled) {
                                                Modifier.yumaPixelSurface(
                                                    backgroundColor = chipBg,
                                                    borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                                                        alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                                                    ),
                                                    cornerRadiusDp = 6f,
                                                    tokens = tokens,
                                                )
                                            } else {
                                                Modifier
                                            },
                                        ),
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (effectiveSearchEngine == OnlineSearchEngine.SPOTIFY) {
                                                R.string.spotify_integration
                                            } else {
                                                R.string.home_provider_youtube_music
                                            },
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    searchState.onSearchSourceChange(
                                        if (searchState.searchSource == SearchSource.ONLINE) SearchSource.LOCAL else SearchSource.ONLINE,
                                    )
                                },
                            ) {
                                Icon(
                                    painterResource(
                                        when (searchState.searchSource) {
                                            SearchSource.LOCAL -> R.drawable.library_music
                                            SearchSource.ONLINE -> R.drawable.language
                                        },
                                    ),
                                    null,
                                )
                            }
                        } else if (onlineSearchViewModel != null && effectiveSearchEngine == OnlineSearchEngine.YOUTUBE_MUSIC) {
                            OnlineSearchSortMenu(selectedSort = onlineSearchSort, onSortSelected = onlineSearchViewModel::updateSort)
                        }
                    }
                }
            },
            modifier = modifier.focusRequester(searchState.searchBarFocusRequester),
            focusRequester = searchState.searchBarFocusRequester,
            leftFocusRequester = searchState.tvRailFocusRequester,
            colors = if (pureBlack && searchState.active) {
                SearchBarDefaults.colors(
                    containerColor = Color.Black,
                    dividerColor = Color.DarkGray,
                    inputFieldColors = TextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.Gray,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        cursorColor = Color.White,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
            } else {
                SearchBarDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            },
            glassState = searchGlassState,
            pureBlack = pureBlack,
            blurRadius = blurRadius,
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
