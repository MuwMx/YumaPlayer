/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.download.DownloadUtil

@Composable
fun OnlinePlaylistContinuationEffect(
    lazyListState: LazyListState,
    songsCount: Int,
    onLoadMore: () -> Unit,
) {
    val currentSongsCount by rememberUpdatedState(songsCount)
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    LaunchedEffect(lazyListState) {
        snapshotFlow {
            lazyListState.layoutInfo.visibleItemsInfo
                .lastOrNull()
                ?.index to currentSongsCount
        }
            .distinctUntilChanged()
            .collect { (lastVisibleIndex, count) ->
                if (
                    count >= 5 &&
                    lastVisibleIndex != null &&
                    lastVisibleIndex >= count - 5
                ) {
                    currentOnLoadMore()
                }
            }
    }
}

@Composable
fun OnlinePlaylistEffects(
    searchState: OnlinePlaylistSearchState,
    downloadUiState: OnlinePlaylistDownloadUiState,
    songs: List<SongItem>,
    downloadUtil: DownloadUtil,
    lazyListState: LazyListState,
    onLoadMore: () -> Unit,
) {
    OnlinePlaylistSearchFocusEffect(
        isSearching = searchState.isSearching,
        focusRequester = searchState.focusRequester,
    )
    OnlinePlaylistDownloadSyncEffect(
        songs = songs,
        downloadUtil = downloadUtil,
        onDownloadsChange = { downloadUiState.downloads = it },
        onDownloadStateChange = { downloadUiState.downloadState = it },
    )
    OnlinePlaylistDownloadPausedEffect(
        downloadState = downloadUiState.downloadState,
        onResetPaused = { downloadUiState.downloadsPaused = false },
    )
    OnlinePlaylistContinuationEffect(
        lazyListState = lazyListState,
        songsCount = songs.size,
        onLoadMore = onLoadMore,
    )
}
