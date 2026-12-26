/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.screens.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.unit.sp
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
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.rememberYumaArtistShape
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.rememberYumaPixelOnColor
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover
import re.muwmix.yuma.ui.theme.yumaPixelSurface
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

    val typeLabel =
        stringResource(
            when (item) {
                is SongItem -> R.string.type_song
                is AlbumItem -> R.string.type_album
                is ArtistItem -> R.string.type_artist
                is PlaylistItem -> R.string.type_playlist
            },
        )

    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val cardRadiusDp = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f)
    val cardShape = rememberYumaCardShape(
        tokens,
        radiusOverrideDp = cardRadiusDp,
    )
    val thumbShape = if (isArtist) rememberYumaArtistShape(tokens) else rememberYumaCardShape(tokens, radiusOverrideDp = 14f)
    val typeBadgeShape = rememberYumaCardShape(tokens, radiusOverrideDp = 6f)

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    horizontal = SettingsDimensions.ScreenHorizontalPadding,
                    vertical = SettingsDimensions.SpaceXS,
                )
                .heightIn(min = 104.dp)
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
                .yumaHardShadow(
                    shape = cardShape,
                    enabled = tokens.hardShadowEnabled,
                    offsetX = 2.dp,
                    offsetY = 2.dp,
                )
                .then(
                    if (tokens.pixelCornersEnabled) {
                        Modifier
                            .yumaPixelClippedCover(
                                cornerRadiusDp = cardRadiusDp,
                                tokens = tokens,
                            )
                            .background(colors.glassBackground.copy(alpha = 1f))
                    } else {
                        Modifier
                            .yumaGlassCard(
                                shape = cardShape,
                                backgroundColor = colors.glassBackground,
                                borderColor = colors.glassBorder,
                            )
                            .clip(cardShape)
                    },
                ),
    ) {
        if (hasThumbnail) {
            AsyncImage(
                model = blurredBackgroundRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .matchParentSize()
                        .blur(24.dp),
            )
        }
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.48f)),
        )
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.35f),
                                Color.Black.copy(alpha = 0.72f),
                            ),
                        ),
                    ),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 12.dp, end = 6.dp, bottom = 12.dp),
        ) {
            ItemThumbnail(
                thumbnailUrl = item.thumbnail,
                isActive = isActive,
                isPlaying = isPlaying,
                shape = thumbShape,
                useTrueClip = true,
                modifier = Modifier.size(66.dp),
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier =
                        Modifier
                            .background(
                                color = MaterialTheme.colorScheme.primary,
                                shape = typeBadgeShape,
                            )
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = typeLabel.uppercase(),
                        style =
                            MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                            ),
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = item.title,
                    style =
                        MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank() || item.explicit) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (item.explicit) {
                            CompositionLocalProvider(
                                LocalContentColor provides Color.White.copy(alpha = 0.78f),
                            ) {
                                ItemExplicitBadge()
                            }
                        }
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                TopResultQuickPlayButton(
                    isPlaying = item is SongItem && isActive && isPlaying,
                    onClick = onQuickPlay,
                )
                IconButton(onClick = longClick) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = null,
                        tint = Color.White,
                    )
                }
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
    val tokens = LocalYumaDesignTokens.current
    val shape = rememberYumaCardShape(tokens, radiusOverrideDp = 24f)
    val pixelBg = MaterialTheme.colorScheme.primary.copy(alpha = 1f)
    val pixelFg = rememberYumaPixelOnColor(pixelBg)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(TopResultQuickPlayButtonSize)
                .yumaClickable(onClick = onClick)
                .yumaHardShadow(
                    shape = shape,
                    enabled = tokens.hardShadowEnabled,
                    offsetX = 2.dp,
                    offsetY = 2.dp,
                )
                .then(
                    if (tokens.pixelCornersEnabled) {
                        Modifier.yumaPixelSurface(
                            backgroundColor = pixelBg,
                            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                            ),
                            borderWidth = tokens.borderWidthDp.dp,
                            cornerRadiusDp = 12f,
                            tokens = tokens,
                        )
                    } else {
                        Modifier
                            .yumaGlassCard(
                                shape = shape,
                                backgroundColor = MaterialTheme.colorScheme.primary,
                                position = YumaSegmentPosition.Single,
                            )
                            .clip(shape)
                    },
                ),
    ) {
        Icon(
            painter = painterResource(if (isPlaying) R.drawable.pause else R.drawable.play),
            contentDescription =
                stringResource(
                    if (isPlaying) R.string.play_pause else R.string.play,
                ),
            tint = if (tokens.pixelCornersEnabled) pixelFg else MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(26.dp),
        )
    }
}

private val TopResultQuickPlayButtonSize = 48.dp
