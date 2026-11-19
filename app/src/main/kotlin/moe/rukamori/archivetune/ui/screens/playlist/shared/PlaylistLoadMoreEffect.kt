/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.shared

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow

/**
 * Triggers [onLoadMore] when the user scrolls within 5 rows of the end of the
 * list. Uses [rememberUpdatedState] so the collector always sees the latest
 * [itemsCount] and [onLoadMore] instead of capturing `itemsCount = 0` on first
 * composition.
 */
@Composable
fun PlaylistLoadMoreEffect(
    lazyListState: LazyListState,
    itemsCount: Int,
    onLoadMore: () -> Unit,
) {
    val currentItemsCount by rememberUpdatedState(itemsCount)
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)

    LaunchedEffect(lazyListState) {
        snapshotFlow {
            lazyListState.layoutInfo.visibleItemsInfo
                .lastOrNull()
                ?.index
        }.collect { lastVisibleIndex ->
            val count = currentItemsCount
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
