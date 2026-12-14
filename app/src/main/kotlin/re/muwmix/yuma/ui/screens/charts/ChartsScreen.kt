/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.charts

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.R
import re.muwmix.yuma.extensions.togglePlayPause
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.innertube.models.ArtistItem
import re.muwmix.yuma.innertube.models.PlaylistItem
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.WatchEndpoint
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.playback.queues.YouTubeQueue
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.NavigationTitle
import re.muwmix.yuma.ui.component.YouTubeGridItem
import re.muwmix.yuma.ui.component.YumaCollapsingScaffold
import re.muwmix.yuma.ui.component.rememberCollapseProgress
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.menu.YouTubeSongMenu
import re.muwmix.yuma.ui.screens.charts.CONTENT_TYPE_CHARTS_HEADER
import re.muwmix.yuma.ui.screens.charts.CONTENT_TYPE_CHARTS_ROW
import re.muwmix.yuma.ui.screens.charts.ChartsShimmer
import re.muwmix.yuma.ui.screens.charts.TOP_MUSIC_VIDEOS_SECTION_TITLE
import re.muwmix.yuma.ui.screens.charts.chartsSongSections
import re.muwmix.yuma.ui.screens.charts.chartsTopVideosSection
import re.muwmix.yuma.ui.utils.backToMain
import re.muwmix.yuma.ui.screens.charts.ChartsUiState
import re.muwmix.yuma.ui.screens.charts.ChartsViewModel

@Composable
fun ChartsScreen(
    navController: NavController,
    viewModel: ChartsViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val haptics = rememberYumaHaptics()
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val lazyListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (uiState !is ChartsUiState.Success) {
            viewModel.loadCharts()
        }
    }

    val onSongClick =
        remember(playerConnection, mediaMetadata?.id) {
            { song: SongItem ->
                if (song.id == mediaMetadata?.id) {
                    playerConnection.player.togglePlayPause()
                } else {
                    playerConnection.playQueue(
                        YouTubeQueue(
                            endpoint = WatchEndpoint(videoId = song.id),
                            preloadItem = song.toMediaMetadata(),
                        ),
                    )
                }
            }
        }

    val onSongLongClick =
        remember(menuState, navController, haptics) {
            { song: SongItem ->
                haptics.longPress()
                menuState.show {
                    YouTubeSongMenu(
                        song = song,
                        navController = navController,
                        onDismiss = menuState::dismiss,
                    )
                }
            }
        }

    val onMoreClick =
        remember(menuState, navController) {
            { song: SongItem ->
                menuState.show {
                    YouTubeSongMenu(
                        song = song,
                        navController = navController,
                        onDismiss = menuState::dismiss,
                    )
                }
            }
        }

    val collapseProgressState = rememberCollapseProgress(lazyListState)

    YumaCollapsingScaffold(
        title = stringResource(R.string.charts),
        onBack = navController::navigateUp,
        onBackLongClick = navController::backToMain,
        progressProvider = { collapseProgressState.value },
    ) { headerPadding ->
        val insetsPadding =
            LocalPlayerAwareWindowInsets.current
                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                .asPaddingValues()
        val layoutDirection = LocalLayoutDirection.current
        val combinedPadding =
            PaddingValues(
                start = insetsPadding.calculateStartPadding(layoutDirection),
                top = headerPadding.calculateTopPadding(),
                end = insetsPadding.calculateEndPadding(layoutDirection),
                bottom = insetsPadding.calculateBottomPadding(),
            )

        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            when (val state = uiState) {
                ChartsUiState.Loading -> {
                    ChartsShimmer(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(combinedPadding),
                    )
                }

                ChartsUiState.Empty -> {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(combinedPadding)
                                .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.no_results_found),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        YumaButton(
                            onClick = viewModel::retry,
                            variant = YumaButtonVariant.Primary,
                        ) {
                            Text(stringResource(R.string.retry))
                        }
                    }
                }

                is ChartsUiState.Error -> {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(combinedPadding)
                                .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = stringResource(state.messageResId),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        YumaButton(
                            onClick = viewModel::retry,
                            variant = YumaButtonVariant.Primary,
                        ) {
                            Text(stringResource(R.string.retry))
                        }
                    }
                }

                is ChartsUiState.Success -> {
                    val page = state.page
                    LazyColumn(
                        state = lazyListState,
                        contentPadding = combinedPadding,
                    ) {
                        chartsSongSections(
                            sections = page.sections.filter { it.title != TOP_MUSIC_VIDEOS_SECTION_TITLE },
                            activeSongId = mediaMetadata?.id,
                            isPlaying = isPlaying,
                            onSongClick = onSongClick,
                            onSongLongClick = onSongLongClick,
                            onMoreClick = onMoreClick,
                        )

                        page.sections.find { it.title == TOP_MUSIC_VIDEOS_SECTION_TITLE }?.let { topVideosSection ->
                            chartsTopVideosSection(
                                section = topVideosSection,
                                activeSongId = mediaMetadata?.id,
                                isPlaying = isPlaying,
                                coroutineScope = coroutineScope,
                                onVideoClick = onSongClick,
                                onVideoLongClick = onSongLongClick,
                            )
                        }

                        page.sections.filter { it.title != TOP_MUSIC_VIDEOS_SECTION_TITLE }.forEach { section ->
                            val nonSongItems = section.items.filter { it !is SongItem }
                            if (nonSongItems.isNotEmpty()) {
                                item(contentType = CONTENT_TYPE_CHARTS_HEADER) {
                                    NavigationTitle(
                                        title = section.title.ifEmpty { stringResource(R.string.charts) },
                                    )
                                }
                                item(contentType = CONTENT_TYPE_CHARTS_ROW) {
                                    LazyRow(
                                        contentPadding =
                                            LocalPlayerAwareWindowInsets.current
                                                .only(WindowInsetsSides.Horizontal)
                                                .asPaddingValues(),
                                    ) {
                                        items(
                                            items = nonSongItems,
                                            key = { item -> item.id },
                                        ) { item ->
                                            YouTubeGridItem(
                                                item = item,
                                                isActive = false,
                                                isPlaying = false,
                                                coroutineScope = coroutineScope,
                                                modifier =
                                                    Modifier
                                                        .containerTransformSource(
                                                            key =
                                                                when (item) {
                                                                    is PlaylistItem -> "playlist-${item.id}"
                                                                    is ArtistItem -> "artist-${item.id}"
                                                                    is AlbumItem -> "album-${item.id}"
                                                                    else -> null
                                                                },
                                                            coverUrl = item.thumbnail,
                                                        )
                                                        .combinedClickable(
                                                        onClick = {
                                                            when (item) {
                                                                is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
                                                                is ArtistItem -> navController.navigate("artist/${item.id}")
                                                                is AlbumItem -> navController.navigate("album/${item.id}")
                                                                else -> Unit
                                                            }
                                                        },
                                                    ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
