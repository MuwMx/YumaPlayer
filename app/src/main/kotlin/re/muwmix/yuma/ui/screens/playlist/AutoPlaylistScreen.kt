/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastSumBy
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.glass.glassRoot
import re.muwmix.yuma.ui.component.glass.rememberGlassState
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.AutoPlaylistSongSortDescendingKey
import re.muwmix.yuma.constants.AutoPlaylistSongSortType
import re.muwmix.yuma.constants.AutoPlaylistSongSortTypeKey
import re.muwmix.yuma.constants.DisableBlurKey
import re.muwmix.yuma.constants.YtmSyncKey
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.playback.queues.ListQueue
import re.muwmix.yuma.ui.component.ExpressivePullToRefreshBox
import re.muwmix.yuma.ui.component.ImmersiveArtworkTokens
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.ProvideArtworkSurface
import re.muwmix.yuma.ui.component.artworkBackground
import re.muwmix.yuma.ui.component.rememberArtworkBackground
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.menu.SelectionSongMenu
import re.muwmix.yuma.ui.navigation.containerTransformCover
import re.muwmix.yuma.ui.scaffold.HeaderGlassBackdrop
import re.muwmix.yuma.ui.scaffold.rememberHeaderScrollProgress
import re.muwmix.yuma.ui.screens.playlist.auto.AutoPlaylistHeader
import re.muwmix.yuma.ui.screens.playlist.auto.AutoPlaylistRemoveDownloadDialog
import re.muwmix.yuma.ui.screens.playlist.auto.autoPlaylistEmptyState
import re.muwmix.yuma.ui.screens.playlist.auto.autoPlaylistRuleCards
import re.muwmix.yuma.ui.screens.playlist.auto.autoPlaylistTrackRows
import re.muwmix.yuma.ui.screens.playlist.auto.playlistScrollbar
import re.muwmix.yuma.ui.screens.playlist.auto.rememberAutoPlaylistDownloadState
import re.muwmix.yuma.ui.screens.playlist.auto.rememberAutoPlaylistSearchState
import re.muwmix.yuma.ui.utils.HeaderDownloadItem
import re.muwmix.yuma.ui.utils.HeaderDownloadState
import re.muwmix.yuma.ui.utils.activeDownloadIds
import re.muwmix.yuma.ui.utils.backToMain
import re.muwmix.yuma.ui.utils.sendAddMissingDownloads
import re.muwmix.yuma.ui.utils.sendRemoveDownloads
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference
import re.muwmix.yuma.ui.screens.downloads.DownloadLibraryScreen
import re.muwmix.yuma.ui.screens.playlist.AutoPlaylistViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoPlaylistScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: AutoPlaylistViewModel = hiltViewModel(),
) {
    if (viewModel.playlist == "downloaded") {
        DownloadLibraryScreen(navController = navController)
        return
    }

    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val haptics = rememberYumaHaptics()
    val focusManager = LocalFocusManager.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isPlaying.collectAsStateWithLifecycle()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    val playlist =
        if (viewModel.playlist == "liked") stringResource(R.string.liked) else stringResource(R.string.offline)

    val songsState by viewModel.likedSongs.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isLoading = songsState == null
    val songs = songsState.orEmpty()

    val (ytmSync) = rememberPreference(YtmSyncKey, true)
    val (disableBlur) = rememberPreference(DisableBlurKey, false)

    val likeLength = remember(songs) { songs.fastSumBy { it.song.duration } }

    val playlistId = viewModel.playlist
    val playlistType =
        when (playlistId) {
            "liked" -> PlaylistType.LIKE
            "downloaded" -> PlaylistType.DOWNLOAD
            else -> PlaylistType.OTHER
        }

    val (sortType, onSortTypeChange) =
        rememberEnumPreference(
            AutoPlaylistSongSortTypeKey,
            AutoPlaylistSongSortType.CREATE_DATE,
        )
    val (sortDescending, onSortDescendingChange) = rememberPreference(AutoPlaylistSongSortDescendingKey, true)

    val searchState = rememberAutoPlaylistSearchState(songs)
    val downloadUiState = rememberAutoPlaylistDownloadState(songs)

    LaunchedEffect(ytmSync, playlistType) {
        if (ytmSync && playlistType == PlaylistType.LIKE) {
            viewModel.syncLikedSongs()
        }
    }

    if (downloadUiState.showRemoveDownloadDialog) {
        AutoPlaylistRemoveDownloadDialog(
            playlist = playlist,
            songs = songs,
            onDismiss = { downloadUiState.showRemoveDownloadDialog = false },
            context = context,
        )
    }

    val mediaItems =
        remember(searchState.filteredSongs) {
            searchState.filteredSongs.map { it.item.toMediaItem() }
        }

    val onSongClick =
        remember(mediaItems, searchState.filteredSongs, playlist, playerConnection) {
            { songId: String ->
                val index = searchState.filteredSongs.indexOfFirst { it.item.id == songId }
                if (index != -1) {
                    playerConnection.playQueue(
                        ListQueue(
                            title = playlist,
                            items = mediaItems,
                            startIndex = index,
                        ),
                    )
                }
            }
        }

    val lazyListState = rememberLazyListState()
    val glassState = rememberGlassState()
    val systemBarsTopPadding = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()

    val showTopBarTitle by remember {
        derivedStateOf {
            lazyListState.firstVisibleItemIndex > 0
        }
    }

    val headerItems = if (songs.isNotEmpty() && !searchState.isSearching) 2 else 0
    val hasHeader = headerItems > 0
    val firstSongThumbnail = songs.firstOrNull()?.song?.thumbnailUrl
    val hasArtworkBackdrop = (isLoading && !searchState.isSearching) || (hasHeader && !firstSongThumbnail.isNullOrBlank())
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

    val fallbackCover = remember(viewModel.playlist) { containerTransformCover("playlist-${viewModel.playlist}") }
    val artworkBackground = rememberArtworkBackground(firstSongThumbnail ?: fallbackCover)

    ExpressivePullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = viewModel::refresh,
        modifier =
            Modifier
                .fillMaxSize()
                .artworkBackground(artworkBackground),
    ) {
        ProvideArtworkSurface(artworkBackground) {
            LazyColumn(
            state = lazyListState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize().glassRoot(glassState),
        ) {
            if (!searchState.isSearching) {
                item(
                    key = "header",
                    contentType = CONTENT_TYPE_HEADER,
                ) {
                    AutoPlaylistHeader(
                        playlist = playlist,
                        songs = songs,
                        downloadState = downloadUiState.downloadState,
                        globalProgress = (downloadUiState.globalDownloadState as? HeaderDownloadState.Partial)?.progress,
                        globalPaused = downloadUiState.globalPaused,
                        onDownloadToggle = {
                            val activeIds =
                                activeDownloadIds(
                                    songs.map { it.song.id },
                                    downloadUiState.downloads,
                                )
                            if (activeIds.isNotEmpty()) {
                                sendRemoveDownloads(
                                    context = context,
                                    songIds = activeIds,
                                )
                            } else {
                                sendAddMissingDownloads(
                                    context = context,
                                    songs =
                                        songs.map {
                                            HeaderDownloadItem(
                                                id = it.song.id,
                                                title = it.song.title,
                                            )
                                        },
                                    downloads = downloadUiState.downloads,
                                )
                            }
                        },
                        onRemoveConfirm = {
                            downloadUiState.showRemoveDownloadDialog = true
                        },
                        onProgressNavigate = {
                            navController.navigate("auto_playlist/downloaded?tab=progress")
                        },
                        playerConnection = playerConnection,
                        headerProgress = headerProgress,
                        disableBlur = disableBlur,
                        systemBarsTopPadding = systemBarsTopPadding,
                        likeLength = likeLength,
                    )
                }
            }

            if (songs.isEmpty()) {
                if (!isLoading) {
                    autoPlaylistEmptyState()
                }
            } else {
                autoPlaylistRuleCards(
                    sortType = sortType,
                    sortDescending = sortDescending,
                    onSortTypeChange = onSortTypeChange,
                    onSortDescendingChange = onSortDescendingChange,
                )

                autoPlaylistTrackRows(
                    filteredSongs = searchState.filteredSongs,
                    wrappedSongs = searchState.wrappedSongs,
                    mediaMetadata = mediaMetadata,
                    isPlaying = isPlaying,
                    selection = searchState.selection,
                    selectedCount = searchState.selectedCount,
                    onSelectionChange = { searchState.selection = it },
                    playerConnection = playerConnection,
                    navController = navController,
                    menuState = menuState,
                    haptics = haptics,
                    downloads = downloadUiState.downloads,
                    onSongClick = onSongClick,
                    onToggleLike = viewModel::toggleLike,
                )
            }
        }

        playlistScrollbar(
            scrollState = lazyListState,
            headerItems = headerItems,
        )

        HeaderGlassBackdrop(
            progress = headerProgress,
            hasCollapsibleHeader = hasArtworkBackdrop,
            glassState = glassState,
            alwaysShowFallback = true,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        AutoPlaylistSelectionTopBar(
            state =
                SelectionTopBarUiState(
                    selection = searchState.selection,
                    selectedCount = searchState.selectedCount,
                    totalCount = searchState.wrappedSongs.size,
                    isSearching = searchState.isSearching,
                    query = searchState.query,
                    showTopBarTitle = showTopBarTitle,
                    title = playlist,
                    hasSongs = songs.isNotEmpty(),
                ),
            callbacks =
                SelectionTopBarCallbacks(
                    onQueryChange = { searchState.query = it },
                    onSearchOpen = searchState::openSearch,
                    onSearchClose = { searchState.closeSearch(focusManager) },
                    onSelectionClear = searchState::clearSelection,
                    onSelectAll = searchState::toggleSelectAll,
                    onShowSelectionMenu = {
                        menuState.show {
                            SelectionSongMenu(
                                songSelection =
                                    searchState.wrappedSongs
                                        .filter { it.isSelected }
                                        .map { it.item },
                                onDismiss = menuState::dismiss,
                                clearAction = searchState::clearSelection,
                            )
                        }
                    },
                    onShowMoreMenu = {
                        menuState.show {
                            SelectionSongMenu(
                                songSelection = songs,
                                onDismiss = menuState::dismiss,
                                clearAction = {},
                            )
                        }
                    },
                    onNavigateUp = { navController.navigateUp() },
                    onBackToMain = { navController.backToMain() },
                ),
            focusRequester = searchState.focusRequester,
            scrollBehavior = scrollBehavior,
        )
        }
    }
}
