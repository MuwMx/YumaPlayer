/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.res.stringResource
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.download.DownloadUtil
import moe.rukamori.archivetune.extensions.move
import moe.rukamori.archivetune.playlist.source.PlaylistCapabilities
import moe.rukamori.archivetune.playlist.source.PlaylistHeaderInfo
import moe.rukamori.archivetune.playlist.source.PlaylistTrack
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistDownloadPausedEffect
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistDownloadStateHolder
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistDownloadSyncEffect
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistLoadMoreEffect
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistSearchStateHolder
import moe.rukamori.archivetune.ui.utils.ItemWrapper
import sh.calvin.reorderable.ReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
internal fun rememberPlaylistDetailReorderableState(
    lazyListState: LazyListState,
    headerItems: Int,
    mutableTracks: SnapshotStateList<ItemWrapper<PlaylistTrack>>,
    dragInfo: Pair<Int, Int>?,
    onDragInfoChange: (Pair<Int, Int>?) -> Unit,
): ReorderableLazyListState =
    rememberReorderableLazyListState(
        lazyListState = lazyListState,
        scrollThresholdPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
    ) { from, to ->
        if (to.index >= headerItems && from.index >= headerItems) {
            val newDragInfo =
                if (dragInfo == null) {
                    (from.index - headerItems) to (to.index - headerItems)
                } else {
                    dragInfo.first to (to.index - headerItems)
                }
            onDragInfoChange(newDragInfo)
            mutableTracks.move(from.index - headerItems, to.index - headerItems)
        }
    }

@Composable
internal fun PlaylistDetailReorderCommitEffect(
    isDragging: Boolean,
    dragInfo: Pair<Int, Int>?,
    onReorderCommit: (from: Int, to: Int) -> Unit,
    onResetDragInfo: () -> Unit,
) {
    LaunchedEffect(isDragging) {
        if (!isDragging && dragInfo != null) {
            onReorderCommit(dragInfo.first, dragInfo.second)
            onResetDragInfo()
        }
    }
}

@Composable
internal fun rememberPlaylistDetailTracks(tracks: List<PlaylistTrack>): SnapshotStateList<ItemWrapper<PlaylistTrack>> {
    val mutableTracks = remember { mutableStateListOf<ItemWrapper<PlaylistTrack>>() }
    LaunchedEffect(tracks) {
        mutableTracks.apply {
            clear()
            tracks.forEach { add(ItemWrapper(it)) }
        }
    }
    return mutableTracks
}

data class PlaylistDetailRenderState(
    val visibleTracks: List<PlaylistTrack>,
    val selectedTracks: Set<PlaylistTrack>,
)

@Composable
internal fun rememberPlaylistDetailRenderState(
    tracks: List<PlaylistTrack>,
    mutableTracks: SnapshotStateList<ItemWrapper<PlaylistTrack>>,
    searchState: PlaylistSearchStateHolder<PlaylistTrack>,
    reorderable: Boolean,
): PlaylistDetailRenderState {
    val visible =
        when {
            searchState.isSearching -> searchState.filteredItems.map { it.item }
            searchState.selection -> searchState.wrappedItems.map { it.item }
            reorderable && mutableTracks.isNotEmpty() -> mutableTracks.map { it.item }
            else -> tracks
        }
    val selected =
        searchState.wrappedItems
            .asSequence()
            .filter { it.isSelected }
            .map { it.item }
            .toSet()
    return PlaylistDetailRenderState(visible, selected)
}

@Composable
internal fun rememberPlaylistDetailContentPadding(hasArtworkBackdrop: Boolean): PaddingValues {
    val playerAwareInsets = LocalPlayerAwareWindowInsets.current
    val imeInsets = WindowInsets.ime
    val contentInsets =
        if (hasArtworkBackdrop) {
            playerAwareInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
        } else {
            playerAwareInsets
        }
    return contentInsets.union(imeInsets).asPaddingValues()
}

@Composable
internal fun rememberPlaylistDetailHeader(
    uiState: PlaylistDetailUiState,
    isSearching: Boolean,
): PlaylistHeaderInfo? {
    if (isSearching) return null
    val header = uiState.header ?: return null
    return when (val kind = uiState.routeKind) {
        is PlaylistRouteKind.Top -> {
            val myTop = stringResource(R.string.my_top)
            header.copy(title = "$myTop ${kind.maxSize}")
        }

        is PlaylistRouteKind.Auto -> {
            val label =
                stringResource(
                    if (kind.playlistName == "liked") {
                        R.string.liked
                    } else {
                        R.string.offline
                    },
                )
            header.copy(title = label)
        }

        PlaylistRouteKind.Cache -> header.copy(title = stringResource(R.string.cached_playlist))

        PlaylistRouteKind.Local,
        PlaylistRouteKind.Online,
        PlaylistRouteKind.Spotify,
        -> header
    }
}

@Composable
internal fun PlaylistDetailEffects(
    downloadHolder: PlaylistDownloadStateHolder,
    downloadUtil: DownloadUtil,
    tracks: List<PlaylistTrack>,
    capabilities: PlaylistCapabilities,
    lazyListState: LazyListState,
    reorderableState: ReorderableLazyListState,
    dragInfo: Pair<Int, Int>?,
    onResetDragInfo: () -> Unit,
    onPlaylistDeleted: () -> Unit,
    viewModel: PlaylistDetailViewModel,
) {
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                PlaylistDetailUiEffect.PlaylistDeleted -> onPlaylistDeleted()
            }
        }
    }
    PlaylistDownloadSyncEffect(
        songIds = tracks.map { it.id },
        downloadUtil = downloadUtil,
        holder = downloadHolder,
    )
    PlaylistDownloadPausedEffect(holder = downloadHolder)
    if (capabilities.paginated) {
        PlaylistLoadMoreEffect(
            lazyListState = lazyListState,
            itemsCount = tracks.size,
            onLoadMore = { viewModel.onIntent(PlaylistDetailUiIntent.LoadMore) },
        )
    }
    PlaylistDetailReorderCommitEffect(
        isDragging = reorderableState.isAnyItemDragging,
        dragInfo = dragInfo,
        onReorderCommit = { from, to ->
            viewModel.onIntent(PlaylistDetailUiIntent.Reorder(from, to))
        },
        onResetDragInfo = onResetDragInfo,
    )
}
