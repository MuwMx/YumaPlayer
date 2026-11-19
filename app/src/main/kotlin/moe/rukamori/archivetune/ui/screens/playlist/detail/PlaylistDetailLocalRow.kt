/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.db.entities.PlaylistSong
import moe.rukamori.archivetune.ui.component.IconButton
import moe.rukamori.archivetune.ui.component.SongListItem
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistDragHandle
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistLikeButton
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistRowCapabilities
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistSongRow
import moe.rukamori.archivetune.ui.utils.formatCompactCount
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState

/**
 * Pure stateless row for local playlist items (`PlaylistTrackOrigin.Local`).
 * No infrastructure objects (`LocalDatabase`, `LocalSyncUtils`, `CoroutineScope`);
 * all user actions are hoisted as primitive lambdas.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LazyItemScope.LocalPlaylistOriginRow(
    itemKey: Any,
    origin: PlaylistSong,
    reorderableState: ReorderableLazyListState,
    showDragHandle: Boolean,
    canSwipeDelete: Boolean,
    isScrollInProgress: Boolean,
    mediaMetadataId: String?,
    isPlaying: Boolean,
    viewCount: Int?,
    selected: Boolean,
    showLikeButton: Boolean,
    onToggleLike: () -> Unit,
    onSwipeDelete: () -> Unit,
    onShowMenu: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rowContent: @Composable ((@Composable () -> Unit)?, Modifier?) -> Unit = { dragHandle, rowModifier ->
        LocalPlaylistOriginRowContent(
            origin = origin,
            isScrollInProgress = isScrollInProgress,
            canSwipeDelete = canSwipeDelete,
            mediaMetadataId = mediaMetadataId,
            isPlaying = isPlaying,
            viewCount = viewCount,
            selected = selected,
            showLikeButton = showLikeButton,
            dragHandle = dragHandle,
            onToggleLike = onToggleLike,
            onShowMenu = onShowMenu,
            onSwipeDelete = onSwipeDelete,
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = rowModifier ?: Modifier,
        )
    }
    if (showDragHandle) {
        ReorderableItem(
            state = reorderableState,
            key = itemKey,
            modifier =
                modifier.graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                },
        ) {
            rowContent(
                {
                    PlaylistDragHandle(
                        onDragHandleModifier =
                            Modifier
                                .draggableHandle()
                                .graphicsLayer { alpha = 0.99f },
                    )
                },
                null,
            )
        }
    } else {
        rowContent(null, modifier)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LocalPlaylistOriginRowContent(
    origin: PlaylistSong,
    isScrollInProgress: Boolean,
    canSwipeDelete: Boolean,
    mediaMetadataId: String?,
    isPlaying: Boolean,
    viewCount: Int?,
    selected: Boolean,
    showLikeButton: Boolean,
    dragHandle: (@Composable () -> Unit)?,
    onToggleLike: () -> Unit,
    onShowMenu: () -> Unit,
    onSwipeDelete: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PlaylistSongRow(
        capabilities = PlaylistRowCapabilities(swipeDelete = canSwipeDelete),
        isScrollInProgress = isScrollInProgress,
        onSwipeDelete = onSwipeDelete,
        modifier = modifier,
    ) {
        SongListItem(
            song = origin.song,
            viewCountText = viewCount?.let { formatCompactCount(it.toLong()) },
            isActive = origin.song.id == mediaMetadataId,
            isPlaying = isPlaying,
            showInLibraryIcon = true,
            showLikedIcon = !showLikeButton,
            trailingContent = {
                if (showLikeButton) {
                    PlaylistLikeButton(
                        isLiked = origin.song.song.liked,
                        onToggle = onToggleLike,
                    )
                }
                IconButton(
                    onClick = onShowMenu,
                    onLongClick = {},
                ) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = null,
                    )
                }
                dragHandle?.invoke()
            },
            isSelected = selected,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        )
    }
}
