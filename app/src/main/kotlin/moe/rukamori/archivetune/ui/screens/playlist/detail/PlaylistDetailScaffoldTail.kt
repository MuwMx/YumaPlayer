/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import dev.chrisbanes.haze.HazeState
import moe.rukamori.archivetune.constants.LikeSource
import moe.rukamori.archivetune.playlist.source.PlaylistTrack
import moe.rukamori.archivetune.ui.component.MenuState
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistDownloadStateHolder
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistSearchStateHolder

/**
 * Scaffold tail rendered after the LazyColumn: shared overlays plus the
 * overlay top bar explicitly aligned at [Alignment.TopCenter] (`YUMA_RULES.md` §8).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoxScope.PlaylistDetailScaffoldTail(
    uiState: PlaylistDetailUiState,
    playlistId: String,
    onIntent: (PlaylistDetailUiIntent) -> Unit,
    searchState: PlaylistSearchStateHolder<PlaylistTrack>,
    menuState: MenuState,
    navController: NavController,
    lazyListState: LazyListState,
    headerItems: Int,
    headerProgress: () -> Float,
    hasArtworkBackdrop: Boolean,
    hazeState: HazeState,
    downloadHolder: PlaylistDownloadStateHolder,
    tracks: List<PlaylistTrack>,
    title: String,
    scrollBehavior: TopAppBarScrollBehavior,
    snackbarHostState: SnackbarHostState,
    localGlue: LocalPlaylistGlue?,
    likeSourceHint: LikeSource?,
) {
    PlaylistDetailOverlays(
        lazyListState = lazyListState,
        headerItems = headerItems,
        headerProgress = headerProgress,
        hasArtworkBackdrop = hasArtworkBackdrop,
        hazeState = hazeState,
        downloadHolder = downloadHolder,
        songIds = tracks.map { it.id },
        snackbarHostState = snackbarHostState,
    )

    PlaylistDetailTopBarHost(
        modifier = Modifier.align(Alignment.TopCenter),
        searchState = searchState,
        menuState = menuState,
        navController = navController,
        lazyListState = lazyListState,
        title = title,
        scrollBehavior = scrollBehavior,
        onRemoveSongFromCache = onPlaylistDetailRemoveSongFromCache(uiState.routeKind, onIntent),
        likeSourceHint = likeSourceHint,
        trailingAction =
            localPlaylistTrailingAndDialogsOrUnified(
                uiState = uiState,
                playlistId = playlistId,
                onIntent = onIntent,
                menuState = menuState,
                tracks = tracks,
                localGlue = localGlue,
                onStartSelection = { searchState.selection = true },
            ),
    )
}
