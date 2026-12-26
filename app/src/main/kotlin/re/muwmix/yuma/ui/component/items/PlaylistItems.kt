/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.yumaFavoriteIconRes
import re.muwmix.yuma.constants.HomeShelfThumbnailCornerRadius
import re.muwmix.yuma.constants.ListThumbnailSize
import re.muwmix.yuma.constants.YumaThumbnailCornerRadius
import re.muwmix.yuma.db.entities.Playlist
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaHardShadow

@Composable
fun PlaylistListItem(
    playlist: Playlist,
    modifier: Modifier = Modifier,
    autoPlaylist: Boolean = false,
    badges: @Composable RowScope.() -> Unit = {},
    trailingContent: @Composable RowScope.() -> Unit = {},
) = ListItem(
    title = playlist.playlist.name,
    subtitle =
        if (autoPlaylist) {
            ""
        } else {
            val remoteSongCount = playlist.playlist.remoteSongCount
            if (playlist.songCount == 0 && remoteSongCount != null) {
                pluralStringResource(
                    R.plurals.n_song,
                    remoteSongCount,
                    remoteSongCount,
                )
            } else {
                pluralStringResource(
                    R.plurals.n_song,
                    playlist.songCount,
                    playlist.songCount,
                )
            }
        },
    badges = badges,
    thumbnailContent = {
        val tokens = LocalYumaDesignTokens.current
        val coverShape = rememberYumaCardShape(tokens, radiusOverrideDp = YumaThumbnailCornerRadius.value * (tokens.cornerRadiusDp / 16f))
        PlaylistThumbnail(
            thumbnails = playlist.thumbnails,
            size = ListThumbnailSize,
            placeHolder = {
                val painter =
                    when (playlist.playlist.name) {
                        stringResource(R.string.liked) -> yumaFavoriteIconRes(isLiked = false)
                        stringResource(R.string.offline) -> R.drawable.offline
                        stringResource(R.string.cached_playlist) -> R.drawable.cached
                        else -> if (autoPlaylist) R.drawable.trending_up else R.drawable.queue_music
                    }
                Icon(
                    painter = painterResource(painter),
                    contentDescription = null,
                    tint = LocalContentColor.current.copy(alpha = 0.8f),
                    modifier = Modifier.size(ListThumbnailSize / 2),
                )
            },
            shape = coverShape,
        )
    },
    trailingContent = trailingContent,
    modifier = modifier,
)

@Composable
fun PlaylistGridItem(
    playlist: Playlist,
    modifier: Modifier = Modifier,
    autoPlaylist: Boolean = false,
    badges: @Composable RowScope.() -> Unit = {},
    fillMaxWidth: Boolean = false,
) = GridItem(
    title = {
        MarqueeText(
            text = playlist.playlist.name,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            modifier = Modifier,
        )
    },
    subtitle = {
            val subtitle =
                if (autoPlaylist) {
                    ""
                } else {
                    val remoteSongCount = playlist.playlist.remoteSongCount
                    if (playlist.songCount == 0 && remoteSongCount != null) {
                        pluralStringResource(
                            R.plurals.n_song,
                            remoteSongCount,
                            remoteSongCount,
                        )
                    } else {
                        pluralStringResource(
                            R.plurals.n_song,
                            playlist.songCount,
                            playlist.songCount,
                        )
                    }
                }
        MarqueeText(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.secondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    },
    badges = badges,
    thumbnailContent = {
        val width = maxWidth
        val tokens = LocalYumaDesignTokens.current
        val coverShape = rememberYumaCardShape(tokens, radiusOverrideDp = HomeShelfThumbnailCornerRadius.value * (tokens.cornerRadiusDp / 16f))
        PlaylistThumbnail(
            thumbnails = playlist.thumbnails,
            size = width,
            placeHolder = {
                val painter =
                    when (playlist.playlist.name) {
                        stringResource(R.string.liked) -> yumaFavoriteIconRes(isLiked = false)
                        stringResource(R.string.offline) -> R.drawable.offline
                        stringResource(R.string.cached_playlist) -> R.drawable.cached
                        else -> if (autoPlaylist) R.drawable.trending_up else R.drawable.queue_music
                    }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Icon(
                        painter = painterResource(painter),
                        contentDescription = null,
                        tint = LocalContentColor.current.copy(alpha = 0.8f),
                        modifier = Modifier.size(width / 2),
                    )
                }
            },
            shape = coverShape,
            modifier = Modifier.yumaHardShadow(shape = coverShape, enabled = tokens.hardShadowEnabled),
        )
    },
    fillMaxWidth = fillMaxWidth,
    modifier = modifier,
)

@Composable
fun LocalSongsGrid(
    title: String,
    subtitle: String,
    badges: @Composable RowScope.() -> Unit = {},
    thumbnailUrl: String?,
    isActive: Boolean = false,
    isPlaying: Boolean = false,
    fillMaxWidth: Boolean = false,
    modifier: Modifier = Modifier,
) = GridItem(
    title = title,
    subtitle = subtitle,
    badges = badges,
    thumbnailContent = {
        val tokens = LocalYumaDesignTokens.current
        val coverShape = rememberYumaCardShape(tokens, radiusOverrideDp = HomeShelfThumbnailCornerRadius.value * (tokens.cornerRadiusDp / 16f))
        LocalThumbnail(
            thumbnailUrl = thumbnailUrl,
            isActive = isActive,
            isPlaying = isPlaying,
            shape = coverShape,
            modifier =
                (if (fillMaxWidth) Modifier.fillMaxWidth() else Modifier)
                    .yumaHardShadow(shape = coverShape, enabled = tokens.hardShadowEnabled),
            showCenterPlay = true,
            playButtonVisible = false,
        )
    },
    fillMaxWidth = fillMaxWidth,
    modifier = modifier,
)

@Composable
internal fun playlistCountText(
    playlist: Playlist,
    autoPlaylist: Boolean,
): String {
    val remoteSongCount = playlist.playlist.remoteSongCount
    return if (autoPlaylist) {
        ""
    } else if (playlist.songCount == 0 && remoteSongCount != null) {
        pluralStringResource(
            R.plurals.n_song,
            remoteSongCount,
            remoteSongCount,
        )
    } else {
        pluralStringResource(
            R.plurals.n_song,
            playlist.songCount,
            playlist.songCount,
        )
    }
}

@Composable
internal fun playlistPlaceholderIcon(
    playlist: Playlist,
    autoPlaylist: Boolean,
): Int =
    when (playlist.playlist.name) {
        stringResource(R.string.liked) -> yumaFavoriteIconRes(isLiked = false)
        stringResource(R.string.offline) -> R.drawable.offline
        stringResource(R.string.cached_playlist) -> R.drawable.cached
        else -> if (autoPlaylist) R.drawable.trending_up else R.drawable.queue_music
    }
