/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package re.muwmix.yuma.ui.screens.playlist

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastSumBy
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.glass.glassRoot
import re.muwmix.yuma.ui.component.glass.rememberGlassState
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import re.muwmix.yuma.ui.main.LocalDatabase
import re.muwmix.yuma.ui.main.LocalDownloadUtil
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.constants.AppBarHeight
import re.muwmix.yuma.constants.DisableBlurKey
import re.muwmix.yuma.constants.SpotifySyncLikesKey
import re.muwmix.yuma.constants.SwipeToSongKey
import re.muwmix.yuma.extensions.togglePlayPause
import re.muwmix.yuma.ui.component.DraggableScrollbar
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
import re.muwmix.yuma.ui.screens.playlist.LocalPlaylistViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalPlaylistScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: LocalPlaylistViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val database = LocalDatabase.current
    val haptics = rememberYumaHaptics()
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isPlaying.collectAsStateWithLifecycle()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    val queueTitle by playerConnection.queueTitle.collectAsStateWithLifecycle()

    val playlist by viewModel.playlist.collectAsStateWithLifecycle()
    val songs by viewModel.playlistSongs.collectAsStateWithLifecycle()
    val viewCounts by viewModel.viewCounts.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val sortType by viewModel.sortType.collectAsStateWithLifecycle()
    val sortDescending by viewModel.sortDescending.collectAsStateWithLifecycle()

    val uiState = rememberLocalPlaylistUiState(playlist, songs, sortType, sortDescending, viewCounts, isRefreshing)
    var locked by rememberSaveable { mutableStateOf(true) }
    val swipeToSongEnabled by rememberPreference(SwipeToSongKey, defaultValue = false)
    val (disableBlur) = rememberPreference(DisableBlurKey, false)
    val (syncSpotifyLikes) = rememberPreference(SpotifySyncLikesKey, false)

    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val downloadUtil = LocalDownloadUtil.current
    val dialogState = rememberLocalPlaylistDialogState()
    val searchState = rememberLocalPlaylistSearchState(songs)
    val downloadUiState = rememberLocalPlaylistDownloadUiState()

    val editable: Boolean = playlist?.playlist?.isEditable == true
    val playlistLength = remember(songs) { songs.fastSumBy { it.song.song.duration } }
    val pickCoverLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            updateLocalPlaylistCover(context, database, playlist, uri)
        }

    val systemBarsTopPadding = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val headerItems by remember {
        derivedStateOf {
            val current = playlist
            val hasContent = current != null && (current.songCount > 0 || current.playlist.remoteSongCount != 0)
            if (hasContent && !searchState.isSearching) 2 else 0
        }
    }
    val lazyListState = rememberLazyListState()
    val glassState = rememberGlassState()
    val hasHeader = headerItems > 0
    val hasArtworkBackdrop = hasHeader && (playlist?.thumbnails?.isNotEmpty() == true)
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

    var dragInfo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val reorderableState =
        rememberLocalPlaylistReorderableState(
            lazyListState = lazyListState,
            headerItems = headerItems,
            mutableSongs = downloadUiState.mutableSongs,
            dragInfo = dragInfo,
            onDragInfoChange = { dragInfo = it },
        )

    val actions =
        rememberLocalPlaylistActions(
            playlist = playlist,
            songs = songs,
            playlistId = viewModel.playlistId,
            playerConnection = playerConnection,
            mediaMetadataId = mediaMetadata?.id,
            database = database,
            downloadState = downloadUiState.downloadState,
            downloads = downloadUiState.downloads,
            editable = editable,
            context = context,
            coroutineScope = coroutineScope,
            snackbarHostState = snackbarHostState,
            dialogState = dialogState,
            onPickCover = { pickCoverLauncher.launch(arrayOf("image/*")) },
            onStartDownload = {
                downloadUiState.dismissed = false
                startLocalPlaylistDownloads(context, songs, downloadUiState.downloads)
            },
            onSortTypeChange = { viewModel.updateSortPreference(it, sortDescending) },
            onSortDescendingChange = { viewModel.updateSortPreference(sortType, it) },
            onRefresh = viewModel::refresh,
            onLockToggle = { locked = !locked },
        )

    LocalPlaylistEffects(
        searchState = searchState,
        downloadState = downloadUiState,
        songs = songs,
        downloadUtil = downloadUtil,
        isDragging = reorderableState.isAnyItemDragging,
        dragInfo = dragInfo,
        onReorderCommit = actions.onReorderCommit,
        onResetDragInfo = { dragInfo = null },
    )

    val fallbackCover = remember(viewModel.playlistId) { containerTransformCover("playlist-${viewModel.playlistId}") }
    val artworkModel = remember(playlist, fallbackCover) { playlist?.thumbnails?.firstOrNull() ?: fallbackCover }
    val artworkBackground = rememberArtworkBackground(artworkModel)

    ExpressivePullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = actions.onRefresh,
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
            uiState.playlist?.let { currentPlaylist ->
                if (currentPlaylist.songCount == 0 && currentPlaylist.playlist.remoteSongCount == 0) {
                    localPlaylistEmptyItem()
                } else if (!searchState.isSearching) {
                    val isCurrentPlaylist =
                        queueTitle != null &&
                            queueTitle == currentPlaylist.playlist.name &&
                            mediaMetadata?.id != null
                    localPlaylistHeroItem(
                        playlist = currentPlaylist,
                        playlistLength = playlistLength,
                        systemBarsTopPadding = systemBarsTopPadding,
                        downloadState = downloadUiState.downloadState,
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

                    localPlaylistSortHeaderItem(
                        sortType = uiState.sortType,
                        sortDescending = uiState.sortDescending,
                        onSortTypeChange = actions.onSortTypeChange,
                        onSortDescendingChange = actions.onSortDescendingChange,
                        editable = editable,
                        locked = locked,
                        onToggleLock = actions.onLockToggle,
                    )
                }
            }

            localPlaylistSongs(
                searchState = searchState,
                downloadUiState = downloadUiState,
                reorderableState = reorderableState,
                lazyListState = lazyListState,
                mediaMetadataId = mediaMetadata?.id,
                isPlaying = isPlaying,
                uiState = uiState,
                locked = locked,
                editable = editable,
                swipeToSongEnabled = swipeToSongEnabled,
                navController = navController,
                menuState = menuState,
                coroutineScope = coroutineScope,
                database = database,
                snackbarHostState = snackbarHostState,
                context = context,
                playerConnection = playerConnection,
                haptics = haptics,
                syncSpotifyLikes = syncSpotifyLikes,
            )

            if (!searchState.selection && !searchState.isSearching) {
                item(key = LOCAL_PLAYLIST_KEY_SUGGESTIONS, contentType = CONTENT_TYPE_LOCAL_PLAYLIST_SUGGESTIONS) {
                    PlaylistSuggestionsSection(
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
        }

        DraggableScrollbar(
            modifier =
                Modifier
                    .padding(
                        LocalPlayerAwareWindowInsets.current
                            .union(WindowInsets.ime)
                            .asPaddingValues(),
                    ).align(Alignment.CenterEnd),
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

        LocalPlaylistTopBar(
            searchState = searchState,
            playlistTitle = playlist?.playlist?.name.orEmpty(),
            browseId = playlist?.playlist?.browseId,
            showTopBarTitle = remember { derivedStateOf { lazyListState.firstVisibleItemIndex > 0 } }.value,
            menuState = menuState,
            navController = navController,
            onEdit = {
                if (playlist?.playlist?.isEditable == true) {
                    actions.onEdit()
                } else {
                    actions.onSync()
                }
            },
            isEditable = playlist?.playlist?.isEditable == true,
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

    LocalPlaylistDialogsHost(
        dialogState = dialogState,
        playlist = playlist,
        songs = songs,
        editable = editable,
        database = database,
        coroutineScope = viewModel.viewModelScope,
        context = context,
        onDeleteSuccess = { navController.popBackStack() },
    )
}
