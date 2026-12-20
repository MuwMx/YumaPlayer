/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package re.muwmix.yuma.ui.screens.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.glass.glassRoot
import re.muwmix.yuma.ui.component.glass.rememberGlassState
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import re.muwmix.yuma.ui.main.LocalDatabase
import re.muwmix.yuma.ui.main.LocalDownloadUtil
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.constants.DisableBlurKey
import re.muwmix.yuma.constants.HideExplicitKey
import re.muwmix.yuma.extensions.togglePlayPause
import re.muwmix.yuma.ui.component.ExpressivePullToRefreshBox
import re.muwmix.yuma.ui.component.ImmersiveArtworkTokens
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.ProvideArtworkSurface
import re.muwmix.yuma.ui.component.artworkBackground
import re.muwmix.yuma.ui.component.rememberArtworkBackground
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.navigation.containerTransformCover
import re.muwmix.yuma.ui.scaffold.HeaderGlassBackdrop
import re.muwmix.yuma.ui.scaffold.rememberHeaderScrollProgress
import re.muwmix.yuma.utils.rememberPreference
import re.muwmix.yuma.ui.screens.playlist.OnlinePlaylistViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlinePlaylistScreen(
    navController: NavController,
    viewModel: OnlinePlaylistViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val database = LocalDatabase.current
    val haptics = rememberYumaHaptics()
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isPlaying.collectAsStateWithLifecycle()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    val queueOriginRoute by playerConnection.queueOriginRoute.collectAsStateWithLifecycle()

    val playlist by viewModel.playlist.collectAsStateWithLifecycle()
    val songs by viewModel.playlistSongs.collectAsStateWithLifecycle()
    val viewCounts by viewModel.viewCounts.collectAsStateWithLifecycle()
    val dbPlaylist by viewModel.dbPlaylist.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val isLoadingMore by viewModel.isLoadingMore.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val downloadUtil = LocalDownloadUtil.current

    val hideExplicit by rememberPreference(key = HideExplicitKey, defaultValue = false)
    val (disableBlur) = rememberPreference(DisableBlurKey, false)

    val systemBarsTopPadding = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val lazyListState = rememberLazyListState()
    val glassState = rememberGlassState()
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val searchState = rememberOnlinePlaylistSearchState(songs)
    val downloadUiState = rememberOnlinePlaylistDownloadUiState()

    OnlinePlaylistEffects(
        searchState = searchState,
        downloadUiState = downloadUiState,
        songs = songs,
        downloadUtil = downloadUtil,
        lazyListState = lazyListState,
        onLoadMore = viewModel::loadMoreSongs,
    )

    val uiState =
        rememberOnlinePlaylistUiState(
            playlist = playlist,
            songs = songs,
            viewCounts = viewCounts,
            isLoading = isLoading,
            isRefreshing = isRefreshing,
            isLoadingMore = isLoadingMore,
            error = error,
            dbPlaylist = dbPlaylist,
            hasContinuation = viewModel.continuation != null,
        )

    val actions =
        rememberOnlinePlaylistActions(
            playlist = playlist,
            songs = songs,
            dbPlaylist = dbPlaylist,
            downloadUiState = downloadUiState,
            searchState = searchState,
            mediaMetadataId = mediaMetadata?.id,
            playerConnection = playerConnection,
            database = database,
            coroutineScope = coroutineScope,
            snackbarHostState = snackbarHostState,
            navController = navController,
            menuState = menuState,
            context = context,
            haptics = haptics,
            onRetry = viewModel::retry,
            onLoadMore = viewModel::loadMoreSongs,
        )

    val hasHeader =
        !uiState.isLoading &&
                uiState.playlist != null &&
                !searchState.isSearching

    val headerItems = if (hasHeader) 1 else 0
    val hasArtworkBackdrop =
        hasHeader && !uiState.playlist.thumbnail.isNullOrBlank()

    val headerProgress = rememberHeaderScrollProgress(
        lazyListState = lazyListState,
        hasCollapsibleHeader = hasArtworkBackdrop,
        collapseDistance = ImmersiveArtworkTokens.BackdropHeight,
        standardThreshold = 48.dp,
    )

    val playerAwareInsets = LocalPlayerAwareWindowInsets.current
    val imeInsets = WindowInsets.ime
    val contentInsets = if (hasArtworkBackdrop) {
        playerAwareInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    } else {
        playerAwareInsets
    }
    val contentPadding = contentInsets.union(imeInsets).asPaddingValues()

    val fallbackCover = remember(viewModel.playlistId) { containerTransformCover("playlist-${viewModel.playlistId}") }
    val artworkBackground = rememberArtworkBackground(uiState.playlist?.thumbnail ?: fallbackCover)

    ExpressivePullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = viewModel::refresh,
        modifier = Modifier.fillMaxSize().artworkBackground(artworkBackground),
    ) {
        ProvideArtworkSurface(artworkBackground) {
            LazyColumn(
            state = lazyListState,
            contentPadding = contentPadding,
            modifier = Modifier
                .fillMaxSize()
                .glassRoot(glassState),
        ) {
            if (uiState.isLoading) {
                onlinePlaylistShimmerItem()
            } else if (uiState.playlist != null) {
                if (!searchState.isSearching) {
                    val currentPlayPlaylistId = uiState.playlist.playEndpoint?.playlistId
                    val isCurrentPlaylist =
                        queueOriginRoute != null && (
                            queueOriginRoute == "online_playlist/${uiState.playlist.id}" ||
                                (currentPlayPlaylistId != null && queueOriginRoute == "online_playlist/$currentPlayPlaylistId")
                        )
                    onlinePlaylistHeaderItem(
                        playlist = uiState.playlist,
                        isBookmarked = uiState.isBookmarked,
                        downloadState = downloadUiState.downloadState,
                        systemBarsTopPadding = systemBarsTopPadding,
                        actions = actions,
                        headerProgress = headerProgress,
                        disableBlur = disableBlur,
                        isCollectionPlaying = isCurrentPlaylist && isPlaying,
                        onPlayClick = {
                            if (isCurrentPlaylist) {
                                playerConnection.player.togglePlayPause()
                            } else {
                                actions.onPlay()
                            }
                        },
                    )
                }

                if (uiState.songs.isEmpty() && uiState.error == null) {
                    onlinePlaylistEmptyItem()
                }

                onlinePlaylistSongItems(
                    wrappedSongs = searchState.wrappedSongs,
                    viewCounts = uiState.viewCounts,
                    activeMediaId = mediaMetadata?.id,
                    isPlaying = isPlaying,
                    selection = searchState.selection,
                    hideExplicit = hideExplicit,
                    actions = actions,
                )

                if (uiState.hasContinuation && uiState.songs.isNotEmpty() && uiState.isLoadingMore) {
                    onlinePlaylistLoadingMoreItem()
                }
            } else {
                onlinePlaylistErrorItem(
                    error = uiState.error,
                    onRetry = actions.onRetry,
                )
            }
        }

        OnlinePlaylistScrollbar(
            scrollState = lazyListState,
            headerItems = headerItems,
            modifier =
                Modifier
                    .padding(LocalPlayerAwareWindowInsets.current.union(WindowInsets.ime).asPaddingValues())
                    .align(Alignment.CenterEnd),
        )

        HeaderGlassBackdrop(
            progress = headerProgress,
            hasCollapsibleHeader = hasArtworkBackdrop,
            glassState = glassState,
            alwaysShowFallback = true,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        OnlinePlaylistTopBar(
            searchState = searchState,
            playlist = uiState.playlist,
            showTopBarTitle = remember { derivedStateOf { lazyListState.firstVisibleItemIndex > 0 } }.value,
            menuState = menuState,
            navController = navController,
            onMenu = actions.onMenu,
        )

            SnackbarHost(
                hostState = snackbarHostState,
                modifier =
                    Modifier
                        .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.union(WindowInsets.ime))
                        .align(Alignment.BottomCenter),
            )
        }
    }
}
