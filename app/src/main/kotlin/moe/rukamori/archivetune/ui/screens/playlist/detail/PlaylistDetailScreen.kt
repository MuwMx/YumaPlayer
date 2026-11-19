/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import moe.rukamori.archivetune.constants.DisableBlurKey
import moe.rukamori.archivetune.constants.HideExplicitKey
import moe.rukamori.archivetune.constants.PlaylistEditLockKey
import moe.rukamori.archivetune.constants.SwipeToSongKey
import moe.rukamori.archivetune.ui.component.ExpressivePullToRefreshBox
import moe.rukamori.archivetune.ui.component.ImmersiveArtworkTokens
import moe.rukamori.archivetune.ui.component.LocalMenuState
import moe.rukamori.archivetune.ui.component.ProvideArtworkSurface
import moe.rukamori.archivetune.ui.component.artworkBackground
import moe.rukamori.archivetune.ui.component.rememberArtworkBackground
import moe.rukamori.archivetune.ui.haptics.rememberYumaHaptics
import moe.rukamori.archivetune.ui.main.LocalDownloadUtil
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.navigation.containerTransformCover
import moe.rukamori.archivetune.ui.scaffold.rememberHeaderScrollProgress
import moe.rukamori.archivetune.ui.screens.playlist.shared.rememberPlaylistDownloadStateHolder
import moe.rukamori.archivetune.utils.rememberPreference

/**
 * Unified playlist detail screen coordinator for all six playlist routes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    navController: NavController,
    navBackStackEntry: NavBackStackEntry,
    scrollBehavior: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier,
    viewModel: PlaylistDetailViewModel = hiltViewModel(navBackStackEntry),
) {
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current ?: return

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isPlaying by playerConnection.isPlaying.collectAsStateWithLifecycle()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    val (disableBlur) = rememberPreference(DisableBlurKey, false)
    val hideExplicit by rememberPreference(HideExplicitKey, false)

    val capabilities = uiState.capabilities
    val tracks = uiState.tracks

    val searchState = rememberPlaylistDetailSearchState(tracks)
    val downloadHolder = rememberPlaylistDownloadStateHolder()
    val downloadState by downloadHolder.state.collectAsStateWithLifecycle()
    val downloadUtil = LocalDownloadUtil.current
    val haptics = rememberYumaHaptics()
    var locked by rememberPreference(PlaylistEditLockKey, defaultValue = true)
    val swipeToSongEnabled by rememberPreference(SwipeToSongKey, defaultValue = false)

    val systemBarsTopPadding = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val lazyListState = rememberLazyListState()
    val hazeState = remember { HazeState() }
    val snackbarHostState = remember { SnackbarHostState() }

    val mutableTracks = rememberPlaylistDetailTracks(tracks = tracks)
    var dragInfo by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    val renderState = rememberPlaylistDetailRenderState(tracks, mutableTracks, searchState, capabilities.reorderable)
    val visibleTracks = renderState.visibleTracks
    val selectedTracks = renderState.selectedTracks
    val header = rememberPlaylistDetailHeader(uiState, searchState.isSearching)
    val emptyTexts = rememberPlaylistDetailEmptyTexts(uiState.routeKind)
    val hasArtworkBackdrop = header != null && !header.thumbnailUrl.isNullOrBlank()

    val localGlue =
        rememberLocalPlaylistGlue(
            uiState = uiState,
            onCoverPicked = { uriString -> viewModel.onIntent(PlaylistDetailUiIntent.UpdateCover(uriString)) },
            onDeletePlaylist = { viewModel.onIntent(PlaylistDetailUiIntent.DeletePlaylist) },
        )

    val headerItems = if (header != null) 1 + playlistDetailHeaderSlotCount(uiState) else 0
    val reorderableState =
        rememberPlaylistDetailReorderableState(
            lazyListState = lazyListState,
            headerItems = headerItems,
            mutableTracks = mutableTracks,
            dragInfo = dragInfo,
            onDragInfoChange = { dragInfo = it },
        )

    PlaylistDetailEffects(
        downloadHolder = downloadHolder,
        downloadUtil = downloadUtil,
        tracks = tracks,
        capabilities = capabilities,
        lazyListState = lazyListState,
        reorderableState = reorderableState,
        dragInfo = dragInfo,
        onResetDragInfo = { dragInfo = null },
        onPlaylistDeleted = { navController.popBackStack() },
        viewModel = viewModel,
    )
    val headerProgress =
        rememberHeaderScrollProgress(
            lazyListState = lazyListState,
            hasCollapsibleHeader = hasArtworkBackdrop,
            collapseDistance = ImmersiveArtworkTokens.BackdropHeight,
            standardThreshold = 48.dp,
        )
    val fallbackCover = remember(viewModel.playlistId) { containerTransformCover("playlist-${viewModel.playlistId}") }
    val artworkBackground = rememberArtworkBackground(header?.thumbnailUrl ?: fallbackCover)
    val contentPadding = rememberPlaylistDetailContentPadding(hasArtworkBackdrop)

    ExpressivePullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = { viewModel.onIntent(PlaylistDetailUiIntent.Refresh) },
        modifier = modifier.fillMaxSize().artworkBackground(artworkBackground),
    ) {
        ProvideArtworkSurface(artworkBackground) {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier.fillMaxSize().hazeSource(hazeState),
                contentPadding = contentPadding,
            ) {
                when {
                    uiState.isLoading -> playlistDetailShimmerItem()
                    uiState.error != null && tracks.isEmpty() ->
                        playlistDetailErrorItem(
                            error = uiState.error,
                            onRetry = { viewModel.onIntent(PlaylistDetailUiIntent.Refresh) },
                        )
                    else -> {
                        playlistDetailHeroItem(
                            header = header,
                            systemBarsTopPadding = systemBarsTopPadding,
                            headerProgress = headerProgress,
                            disableBlur = disableBlur,
                            actions = {
                                LocalPlaylistHeroActionsOrUnified(
                                    uiState = uiState,
                                    onIntent = viewModel::onIntent,
                                    localGlue = localGlue,
                                    playerConnection = playerConnection,
                                    downloadHolder = downloadHolder,
                                    title = header?.title.orEmpty(),
                                    visibleTracks = visibleTracks,
                                )
                            },
                            onAuthorClick = { authorId -> navController.navigate("artist/$authorId") },
                        )

                        if (!searchState.isSearching) {
                            renderPlaylistDetailHeaderSlot(uiState, viewModel::onIntent, locked, { locked = !locked })
                        }

                        playlistDetailListBody(
                            playlistId = viewModel.playlistId,
                            uiState = uiState,
                            onIntent = viewModel::onIntent,
                            searchState = searchState,
                            header = header,
                            emptyTexts = emptyTexts,
                            visibleTracks = visibleTracks,
                            selectedTracks = selectedTracks,
                            lazyListState = lazyListState,
                            reorderableState = reorderableState,
                            playerConnection = playerConnection,
                            mediaMetadata = mediaMetadata,
                            isPlaying = isPlaying,
                            locked = locked,
                            swipeToSongEnabled = swipeToSongEnabled,
                            hideExplicit = hideExplicit,
                            downloads = downloadState.downloads,
                            badges = uiState.badges,
                            onShowMenu = { track ->
                                menuState.show {
                                    PlaylistDetailMenuContent(
                                        track = track,
                                        searchState = searchState,
                                        uiState = uiState,
                                        navController = navController,
                                        onPlaySpotifyTrack = { selected ->
                                            val startIndex =
                                                tracks.indexOfFirst { it === selected }.takeIf { it >= 0 }
                                                    ?: tracks.indexOfFirst { it.id == selected.id }.takeIf { it >= 0 }
                                                    ?: 0
                                            playPlaylistDetailQueue(
                                                playerConnection = playerConnection,
                                                title = header?.title.orEmpty(),
                                                tracks = tracks,
                                                shuffled = false,
                                                startIndex = startIndex,
                                            )
                                        },
                                        onDismiss = menuState::dismiss,
                                    )
                                }
                            },
                            haptics = haptics,
                            showLocalSuggestions = localGlue != null,
                        )
                    }
                }
            }

            PlaylistDetailScaffoldTail(
                uiState = uiState,
                playlistId = viewModel.playlistId,
                onIntent = viewModel::onIntent,
                searchState = searchState,
                menuState = menuState,
                navController = navController,
                lazyListState = lazyListState,
                headerItems = headerItems,
                headerProgress = headerProgress,
                hasArtworkBackdrop = hasArtworkBackdrop,
                hazeState = hazeState,
                downloadHolder = downloadHolder,
                tracks = tracks,
                title = header?.title.orEmpty(),
                scrollBehavior = scrollBehavior,
                snackbarHostState = snackbarHostState,
                localGlue = localGlue,
                likeSourceHint = localPlaylistLikeSourceHint(uiState.browseId),
            )
        }
    }
}
