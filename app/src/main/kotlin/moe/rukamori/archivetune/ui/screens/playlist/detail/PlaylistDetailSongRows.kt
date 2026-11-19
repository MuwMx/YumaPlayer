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
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.playlist.cache.CachedSong
import moe.rukamori.archivetune.ui.component.SongListItem
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistLikeButton
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistRowCapabilities
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistSongRow

/**
 * Pure stateless row for Room `Song` origins (`Auto` and `Top` playlists).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SongPlaylistOriginRow(
    song: Song,
    mediaMetadataId: String?,
    isPlaying: Boolean,
    selected: Boolean,
    showTrackNumber: Boolean,
    trackNumber: Int,
    downloadState: Int?,
    downloadProgress: Float,
    onToggleLike: () -> Unit,
    onShowMenu: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLikeButton: Boolean = true,
) {
    PlaylistSongRow(
        capabilities = PlaylistRowCapabilities.ReadOnly,
        isScrollInProgress = false,
        modifier = modifier,
    ) {
        SongListItem(
            song = song,
            albumIndex = if (showTrackNumber) trackNumber else null,
            isActive = song.song.id == mediaMetadataId,
            isPlaying = isPlaying,
            showInLibraryIcon = true,
            showLikedIcon = !showLikeButton,
            downloadState = downloadState,
            downloadProgress = downloadProgress,
            isSelected = selected,
            trailingContent = {
                if (showLikeButton) {
                    PlaylistLikeButton(
                        isLiked = song.song.liked,
                        onToggle = onToggleLike,
                    )
                }
                IconButton(onClick = onShowMenu) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = null,
                    )
                }
            },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        )
    }
}

/**
 * Pure stateless row for cached songs (`PlaylistTrackOrigin.Cache`).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CachePlaylistOriginRow(
    cachedSong: CachedSong,
    mediaMetadataId: String?,
    isPlaying: Boolean,
    selected: Boolean,
    onToggleLike: () -> Unit,
    onShowMenu: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLikeButton: Boolean = true,
) {
    val partiallyLabel = stringResource(R.string.partially_cached)
    val statusText =
        if (cachedSong.isFullyCached) {
            "${cachedSong.source} • ${cachedSong.formattedSize}"
        } else {
            "${cachedSong.source} • $partiallyLabel • ${cachedSong.formattedSize}"
        }
    PlaylistSongRow(
        capabilities = PlaylistRowCapabilities.ReadOnly,
        isScrollInProgress = false,
        modifier = modifier,
    ) {
        SongListItem(
            song = cachedSong.song,
            isActive = cachedSong.id == mediaMetadataId,
            isPlaying = isPlaying,
            showInLibraryIcon = true,
            showLikedIcon = !showLikeButton,
            isDownloaded = cachedSong.isFullyCached,
            viewCountText = statusText,
            isSelected = selected,
            trailingContent = {
                if (showLikeButton) {
                    PlaylistLikeButton(
                        isLiked = cachedSong.song.song.liked,
                        onToggle = onToggleLike,
                    )
                }
                IconButton(onClick = onShowMenu) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = null,
                    )
                }
            },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        )
    }
}
