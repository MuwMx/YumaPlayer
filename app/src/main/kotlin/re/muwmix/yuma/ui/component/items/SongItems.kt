/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.component

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.offline.Download
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.ui.main.LocalDatabase
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.GridThumbnailHeight
import re.muwmix.yuma.constants.HomeShelfThumbnailCornerRadius
import re.muwmix.yuma.constants.ListThumbnailSize
import re.muwmix.yuma.constants.SwipeToSongKey
import re.muwmix.yuma.constants.YumaThumbnailCornerRadius
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.innertube.models.ArtistItem
import re.muwmix.yuma.innertube.models.PlaylistItem
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.YTItem
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.playback.queues.LocalAlbumRadio
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaArtistShape
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.utils.resize
import re.muwmix.yuma.utils.joinByBullet
import re.muwmix.yuma.utils.makeTimeString
import re.muwmix.yuma.utils.rememberPreference
import re.muwmix.yuma.utils.reportException

@Composable
fun SongGridItem(
    song: Song,
    modifier: Modifier = Modifier,
    showLikedIcon: Boolean = true,
    showInLibraryIcon: Boolean = false,
    showDownloadIcon: Boolean = true,
    isDownloaded: Boolean = false,
    downloadState: Int? = if (isDownloaded) Download.STATE_COMPLETED else null,
    downloadProgress: Float = -1f,
    isFavorite: Boolean = rememberEffectiveLiked(song.song),
    inLibrary: Boolean = song.song.inLibrary != null,
    badges: @Composable RowScope.() -> Unit = {
        if (showLikedIcon && isFavorite) {
            ItemFavoriteBadge()
        }
        if (showInLibraryIcon && inLibrary) {
            ItemLibraryBadge()
        }
        if (showDownloadIcon && (downloadState != null || isDownloaded)) {
            ItemDownloadBadge(downloadState ?: Download.STATE_COMPLETED, percent = downloadProgress)
        }
    },
    isActive: Boolean = false,
    isPlaying: Boolean = false,
    fillMaxWidth: Boolean = false,
    thumbnailHeight: Dp = GridThumbnailHeight,
    thumbnailCornerRadius: Dp = HomeShelfThumbnailCornerRadius,
) = GridItem(
    title = {
        MarqueeText(
            text = song.song.title,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            modifier = Modifier,
        )
    },
    subtitle = {
        val context = LocalContext.current
        MarqueeText(
            text =
                joinByBullet(
                    song.artists.joinToString { it.name },
                    makeTimeString(song.song.duration * 1000L, context),
                ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.secondary,
            maxLines = 2,
        )
    },
    badges = badges,
    thumbnailContent = {
        val tokens = LocalYumaDesignTokens.current
        val shape = rememberYumaCardShape(tokens, radiusOverrideDp = thumbnailCornerRadius.value * (tokens.cornerRadiusDp / 16f))
        ItemThumbnail(
            thumbnailUrl = song.song.thumbnailUrl,
            isActive = isActive,
            isPlaying = isPlaying,
            shape = shape,
            modifier =
                Modifier
                    .size(thumbnailHeight)
                    .yumaHardShadow(shape = shape, enabled = tokens.hardShadowEnabled),
        )
        if (!isActive) {
            OverlayPlayButton(
                visible = true,
            )
        }
    },
    fillMaxWidth = fillMaxWidth,
    thumbnailHeight = thumbnailHeight,
    modifier = modifier,
)

@Composable
fun MediaMetadataListItem(
    mediaMetadata: MediaMetadata,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    isActive: Boolean = false,
    isPlaying: Boolean = false,
    shouldLoadImage: Boolean = true,
    isSheetActive: Boolean = true,
    cropToSquare: Boolean? = null,
    trailingContent: @Composable RowScope.() -> Unit = {},
) {
    val context = LocalContext.current
    ListItem(
        title = mediaMetadata.title,
        subtitle =
            joinByBullet(
                mediaMetadata.artists.joinToString { it.name },
                makeTimeString(mediaMetadata.duration * 1000L, context),
            ),
        thumbnailContent = {
            val tokens = LocalYumaDesignTokens.current
            val coverShape = rememberYumaCardShape(tokens, radiusOverrideDp = YumaThumbnailCornerRadius.value * (tokens.cornerRadiusDp / 16f))
            ItemThumbnail(
                thumbnailUrl = mediaMetadata.thumbnailUrl,
                albumIndex = null,
                isSelected = isSelected,
                isActive = isActive,
                isPlaying = isPlaying,
                shouldLoadImage = shouldLoadImage,
                shape = coverShape,
                cropToSquare = cropToSquare,
                thumbnailSize = ListThumbnailSize,
                modifier = Modifier.size(ListThumbnailSize),
            )
        },
        trailingContent = trailingContent,
        modifier = modifier,
        isActive = isActive,
        isSheetActive = isSheetActive,
    )
}

@Composable
fun YouTubeListItem(
    item: YTItem,
    modifier: Modifier = Modifier,
    albumIndex: Int? = null,
    viewCountText: String? = null,
    isSelected: Boolean = false,
    isActive: Boolean = false,
    isPlaying: Boolean = false,
    isSwipeable: Boolean = true,
    isFavorite: Boolean = false,
    inLibrary: Boolean = false,
    isDownloaded: Boolean = false,
    downloadState: Int? = if (isDownloaded) Download.STATE_COMPLETED else null,
    downloadProgress: Float = -1f,
    onToggleLike: (() -> Unit)? = null,
    trailingContent: @Composable RowScope.() -> Unit = {},
    badges: @Composable RowScope.() -> Unit = {
        if (isFavorite && onToggleLike == null) {
            ItemFavoriteBadge()
        }
        if (item.explicit) ItemExplicitBadge()
        if (item is SongItem && inLibrary) {
            ItemLibraryBadge()
        }
        if (item is SongItem && (downloadState != null || isDownloaded)) {
            ItemDownloadBadge(downloadState ?: Download.STATE_COMPLETED, percent = downloadProgress)
        }
    },
) {
    val swipeEnabled by rememberPreference(SwipeToSongKey, defaultValue = false)
    val context = LocalContext.current

    val content: @Composable () -> Unit = {
        ListItem(
            title = item.title,
            subtitle =
                when (item) {
                    is SongItem -> {
                        joinByBullet(
                            item.artists.joinToString { it.name },
                            makeTimeString(item.duration?.times(1000L), context),
                            viewCountText,
                        )
                    }

                    is AlbumItem -> {
                        joinByBullet(item.artists?.joinToString { it.name }, item.year?.toString())
                    }

                    is ArtistItem -> {
                        null
                    }

                    is PlaylistItem -> {
                        joinByBullet(item.author?.name, item.songCountText)
                    }
                },
            badges = badges,
            thumbnailContent = {
                val tokens = LocalYumaDesignTokens.current
                val artistShape = rememberYumaArtistShape(tokens)
                val cardShape = rememberYumaCardShape(tokens, radiusOverrideDp = YumaThumbnailCornerRadius.value * (tokens.cornerRadiusDp / 16f))
                val coverShape = if (item is ArtistItem) artistShape else cardShape
                ItemThumbnail(
                    thumbnailUrl = item.thumbnail,
                    albumIndex = albumIndex,
                    isSelected = isSelected,
                    isActive = isActive,
                    isPlaying = isPlaying,
                    shape = coverShape,
                    thumbnailSize = ListThumbnailSize,
                    modifier = Modifier.size(ListThumbnailSize),
                )
            },
            trailingContent = {
                if (onToggleLike != null) {
                    IconButton(
                        onClick = onToggleLike,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            painter = painterResource(if (isFavorite) R.drawable.favorite else R.drawable.favorite_border),
                            contentDescription = null,
                            tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                trailingContent()
            },
            modifier = modifier,
            isActive = isActive,
        )
    }

    if (item is SongItem && isSwipeable && swipeEnabled) {
        SwipeToSongBox(
            mediaItem = item.copy(thumbnail = item.thumbnail.resize(544, 544)).toMediaItem(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            content()
        }
    } else {
        content()
    }
}

@Composable
fun YouTubeGridItem(
    item: YTItem,
    modifier: Modifier = Modifier,
    coroutineScope: CoroutineScope? = null,
    isFavorite: Boolean = false,
    inLibrary: Boolean = false,
    isDownloaded: Boolean = false,
    downloadState: Int? = if (isDownloaded) Download.STATE_COMPLETED else null,
    downloadProgress: Float = -1f,
    badges: @Composable RowScope.() -> Unit = {
        if (isFavorite) {
            ItemFavoriteBadge()
        }
        if (item.explicit) ItemExplicitBadge()
        if (item is SongItem && inLibrary) ItemLibraryBadge()
        if (item is SongItem && (downloadState != null || isDownloaded)) {
            ItemDownloadBadge(downloadState ?: Download.STATE_COMPLETED, percent = downloadProgress)
        }
    },
    thumbnailRatio: Float = if (item is SongItem) 16f / 9 else 1f,
    isActive: Boolean = false,
    isPlaying: Boolean = false,
    fillMaxWidth: Boolean = false,
    thumbnailHeight: Dp = GridThumbnailHeight,
    thumbnailCornerRadius: Dp = HomeShelfThumbnailCornerRadius,
    thumbnailModifier: Modifier = Modifier,
    onPlayClick: (() -> Unit)? = null,
) = GridItem(
    title = {
        MarqueeText(
            text = item.title,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            modifier = Modifier,
        )
    },
    subtitle = {
        val context = LocalContext.current
        val subtitle =
            when (item) {
                is SongItem -> joinByBullet(item.artists.joinToString { it.name }, makeTimeString(item.duration?.times(1000L), context))
                is AlbumItem -> joinByBullet(item.artists?.joinToString { it.name }, item.year?.toString())
                is ArtistItem -> null
                is PlaylistItem -> joinByBullet(item.author?.name, item.songCountText)
            }
        if (subtitle != null) {
            MarqueeText(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 2,
            )
        }
    },
    badges = badges,
    thumbnailContent = {
        val database = LocalDatabase.current
        val playerConnection = LocalPlayerConnection.current
        val tokens = LocalYumaDesignTokens.current
        val artistShape = rememberYumaArtistShape(tokens)
        val cardShape = rememberYumaCardShape(tokens, radiusOverrideDp = thumbnailCornerRadius.value * (tokens.cornerRadiusDp / 16f))
        val shape = if (item is ArtistItem) artistShape else cardShape

        ItemThumbnail(
            thumbnailUrl = item.thumbnail,
            isActive = isActive,
            isPlaying = isPlaying,
            shape = shape,
            thumbnailRatio = thumbnailRatio,
            modifier = thumbnailModifier.yumaHardShadow(shape = shape, enabled = tokens.hardShadowEnabled),
        )

        if (item is SongItem && !isActive) {
            OverlayPlayButton(
                visible = true,
            )
        }

        AlbumPlayButton(
            visible =
                if (onPlayClick != null) {
                    (item is AlbumItem || item is PlaylistItem) && !isActive
                } else {
                    playerConnection != null && item is AlbumItem && !isActive
                },
            onClick = {
                if (onPlayClick != null) {
                    onPlayClick()
                } else {
                    coroutineScope?.launch(Dispatchers.IO) {
                        var albumWithSongs = database.albumWithSongs(item.id).first()
                        if (albumWithSongs?.songs.isNullOrEmpty()) {
                            YouTube
                                .album(item.id)
                                .onSuccess { albumPage ->
                                    database.transaction { insert(albumPage) }
                                    albumWithSongs = database.albumWithSongs(item.id).first()
                                }.onFailure { reportException(it) }
                        }
                        albumWithSongs?.let {
                            withContext(Dispatchers.Main) {
                                playerConnection?.playQueue(LocalAlbumRadio(it))
                            }
                        }
                    }
                }
            },
        )
    },
    thumbnailRatio = thumbnailRatio,
    fillMaxWidth = fillMaxWidth,
    thumbnailHeight = thumbnailHeight,
    modifier = modifier,
)
