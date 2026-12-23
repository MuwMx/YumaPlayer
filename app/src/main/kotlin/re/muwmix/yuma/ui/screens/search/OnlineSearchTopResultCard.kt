/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.screens.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import kotlinx.coroutines.CoroutineScope
import re.muwmix.yuma.R
import re.muwmix.yuma.extensions.togglePlayPause
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.innertube.models.ArtistItem
import re.muwmix.yuma.innertube.models.PlaylistItem
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.WatchEndpoint
import re.muwmix.yuma.innertube.models.YTItem
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.playback.queues.YouTubeQueue
import re.muwmix.yuma.ui.component.ItemExplicitBadge
import re.muwmix.yuma.ui.component.ItemThumbnail
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.menu.YouTubeAlbumMenu
import re.muwmix.yuma.ui.menu.YouTubeArtistMenu
import re.muwmix.yuma.ui.menu.YouTubePlaylistMenu
import re.muwmix.yuma.ui.menu.YouTubeSongMenu
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.utils.resize
import re.muwmix.yuma.utils.joinByBullet
import re.muwmix.yuma.utils.makeTimeString

@Composable
internal fun OnlineSearchTopResultCard(
    item: YTItem,
    navController: NavController,
    playerConnection: PlayerConnection,
    isPlaying: Boolean,
    mediaMetadata: MediaMetadata?,
    coroutineScope: CoroutineScope,
    modifier: Modifier = Modifier,
    menuState: MenuState = LocalMenuState.current,
) {
    val context = LocalContext.current
    val isArtist = item is ArtistItem
    val hasThumbnail = !item.thumbnail.isNullOrBlank()

    val blurredBackgroundRequest =
        remember(context, item.thumbnail) {
            val thumbnailUrl = item.thumbnail?.resize(256, 256)
            ImageRequest
                .Builder(context)
                .data(thumbnailUrl)
                .size(256, 256)
                .allowHardware(true)
                .build()
        }

    val longClick: () -> Unit = {
        menuState.show {
            when (item) {
                is SongItem -> {
                    YouTubeSongMenu(
                        song = item,
                        navController = navController,
                        onDismiss = menuState::dismiss,
                    )
                }

                is AlbumItem -> {
                    YouTubeAlbumMenu(
                        albumItem = item,
                        navController = navController,
                        onDismiss = menuState::dismiss,
                    )
                }

                is ArtistItem -> {
                    YouTubeArtistMenu(
                        artist = item,
                        onDismiss = menuState::dismiss,
                    )
                }

                is PlaylistItem -> {
                    YouTubePlaylistMenu(
                        playlist = item,
                        coroutineScope = coroutineScope,
                        onDismiss = menuState::dismiss,
                    )
                }
            }
        }
    }

    val onClick: () -> Unit = {
        when (item) {
            is SongItem -> {
                if (item.id == mediaMetadata?.id) {
                    playerConnection.player.togglePlayPause()
                } else {
                    playerConnection.playQueue(YouTubeQueue.radio(item.toMediaMetadata()))
                }
            }

            is AlbumItem -> {
                navController.navigate("album/${item.id}")
            }

            is ArtistItem -> {
                navController.navigate("artist/${item.id}")
            }

            is PlaylistItem -> {
                navController.navigate("online_playlist/${item.id}")
            }
        }
    }

    val onQuickPlay: () -> Unit = {
        when (item) {
            is SongItem -> {
                if (item.id == mediaMetadata?.id) {
                    playerConnection.player.togglePlayPause()
                } else {
                    playerConnection.playQueue(YouTubeQueue.radio(item.toMediaMetadata()))
                }
            }

            is AlbumItem -> {
                playerConnection.playQueue(YouTubeQueue(WatchEndpoint(playlistId = item.playlistId)))
            }

            is ArtistItem -> {
                item.playEndpoint?.let { playerConnection.playQueue(YouTubeQueue(it)) }
                    ?: item.shuffleEndpoint?.let { playerConnection.playQueue(YouTubeQueue(it)) }
                    ?: item.radioEndpoint?.let { playerConnection.playQueue(YouTubeQueue(it)) }
                    ?: onClick()
            }

            is PlaylistItem -> {
                item.playEndpoint?.let { playerConnection.playQueue(YouTubeQueue.playlist(it)) }
                    ?: item.shuffleEndpoint?.let { playerConnection.playQueue(YouTubeQueue.playlist(it)) }
                    ?: item.radioEndpoint?.let { playerConnection.playQueue(YouTubeQueue(it)) }
                    ?: onClick()
            }
        }
    }

    val subtitle =
        when (item) {
            is SongItem -> {
                joinByBullet(
                    item.artists.joinToString { it.name },
                    makeTimeString(item.duration?.times(1000L), context),
                    item.viewCountText,
                )
            }

            is AlbumItem -> {
                joinByBullet(item.artists?.joinToString { it.name }, item.year?.toString())
            }

            is ArtistItem -> null

            is PlaylistItem -> {
                joinByBullet(item.author?.name, item.songCountText)
            }
        }

    val isActive =
        when (item) {
            is SongItem -> mediaMetadata?.id == item.id
            is AlbumItem -> mediaMetadata?.album?.id == item.id
            else -> false
        }

    val cardShape = RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge)
    val thumbShape = if (isArtist) CircleShape else RoundedCornerShape(14.dp)

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    horizontal = SettingsDimensions.ScreenHorizontalPadding,
                    vertical = SettingsDimensions.SpaceXS,
                )
                .height(196.dp)
                .containerTransformSource(
                    key =
                        when (item) {
                            is AlbumItem -> "album-${item.id}"
                            is ArtistItem -> "artist-${item.id}"
                            is PlaylistItem -> "playlist-${item.id}"
                            else -> null
                        },
                    cornerRadius = SettingsDimensions.SegmentedCornerLarge,
                    coverUrl = item.thumbnail,
                )
                .yumaClickable(
                    pressedScale = 0.985f,
                    onClick = onClick,
                    onLongClick = longClick,
                )
                .yumaGlassCard(shape = cardShape)
                .clip(cardShape),
    ) {
        if (hasThumbnail) {
            AsyncImage(
                model = blurredBackgroundRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .blur(24.dp),
            )
        }
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f)),
        )
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.85f),
                            ),
                        ),
                    ),
        )
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(16.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ItemThumbnail(
                    thumbnailUrl = item.thumbnail,
                    isActive = isActive,
                    isPlaying = isPlaying,
                    shape = thumbShape,
                    modifier = Modifier.size(88.dp),
                )
                IconButton(onClick = longClick) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = null,
                        tint = Color.White,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceM),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank() || item.explicit) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (item.explicit) {
                                CompositionLocalProvider(
                                    LocalContentColor provides Color.White.copy(alpha = 0.7f),
                                ) {
                                    ItemExplicitBadge()
                                }
                            }
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.7f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                            }
                        }
                    }
                }
                TopResultQuickPlayButton(
                    isPlaying = item is SongItem && isActive && isPlaying,
                    onClick = onQuickPlay,
                )
            }
        }
    }
}

@Composable
private fun TopResultQuickPlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = CircleShape
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(TopResultQuickPlayButtonSize)
                .yumaClickable(onClick = onClick)
                .yumaGlassCard(
                    shape = shape,
                    backgroundColor = MaterialTheme.colorScheme.primary,
                    position = YumaSegmentPosition.Single,
                )
                .clip(shape),
    ) {
        Icon(
            painter = painterResource(if (isPlaying) R.drawable.pause else R.drawable.play),
            contentDescription =
                stringResource(
                    if (isPlaying) R.string.play_pause else R.string.play,
                ),
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(26.dp),
        )
    }
}

private val TopResultQuickPlayButtonSize = 48.dp
