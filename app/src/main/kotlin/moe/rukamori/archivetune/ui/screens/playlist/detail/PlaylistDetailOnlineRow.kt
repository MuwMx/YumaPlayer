/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.ui.component.IconButton
import moe.rukamori.archivetune.ui.component.YouTubeListItem
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistLikeButton
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistRowCapabilities
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistSongRow
import moe.rukamori.archivetune.ui.utils.formatCompactCount

/**
 * Pure stateless row for online playlist items (`PlaylistTrackOrigin.Online`).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OnlinePlaylistOriginRow(
    item: SongItem,
    mediaMetadataId: String?,
    isPlaying: Boolean,
    viewCount: Int?,
    selected: Boolean,
    onToggleLike: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onShowMenu: () -> Unit,
    modifier: Modifier = Modifier,
    showLikeButton: Boolean = true,
    isLiked: Boolean = false,
    inLibrary: Boolean = false,
    downloadState: Int? = null,
    downloadProgress: Float = -1f,
    tapEnabled: Boolean = true,
) {
    PlaylistSongRow(
        capabilities = PlaylistRowCapabilities.ReadOnly,
        isScrollInProgress = false,
        modifier = modifier,
    ) {
        YouTubeListItem(
            item = item,
            viewCountText = viewCount?.let { count -> formatCompactCount(count.toLong()) },
            isActive = item.id == mediaMetadataId,
            isPlaying = isPlaying,
            isSelected = selected,
            isFavorite = !showLikeButton && isLiked,
            inLibrary = inLibrary,
            downloadState = downloadState,
            downloadProgress = downloadProgress,
            trailingContent = {
                if (showLikeButton) {
                    PlaylistLikeButton(
                        isLiked = isLiked,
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
            },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        enabled = tapEnabled,
                        onClick = onClick,
                        onLongClick = onLongClick,
                    ),
        )
    }
}
