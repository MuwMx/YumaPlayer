/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.extensions.togglePlayPause
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.WatchEndpoint
import moe.rukamori.archivetune.innertube.pages.HomePage
import moe.rukamori.archivetune.innertube.pages.toPlaylistItem
import moe.rukamori.archivetune.playback.queues.YouTubeQueue
import moe.rukamori.archivetune.ui.menu.YouTubePlaylistMenu
import moe.rukamori.archivetune.ui.menu.YouTubeSongMenu
import moe.rukamori.archivetune.ui.navigation.containerTransformSource
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.TestThemeWrapper
import moe.rukamori.archivetune.ui.theme.ThemePreviews
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.ui.utils.resize

// --- Community / Featured Card Geometry ---
private val CommunityCardWidth = 276.dp
private val CommunityCardHeight = 288.dp
private val CommunityCardCornerRadius = 24.dp
private val CommunityCollageAreaHeight = 204.dp
private val CommunityCollageSideCoverSize = 112.dp
private val CommunityCollageCenterCoverSize = 128.dp
private val CommunityCollageTileCornerRadius = 16.dp
private val CommunityPlayButtonSize = 48.dp
private val CommunityPlayIconSize = 22.dp
private val CommunityPageSpacing = 14.dp

@Composable
internal fun CommunityPlaylistSection(
    section: HomePage.Section,
    mediaContext: HomeFeedMediaContext,
    modifier: Modifier = Modifier,
) {
    if (section.featuredCards.isEmpty()) return

    val songsById = remember(section.items) {
        section.items.filterIsInstance<SongItem>().associateBy(SongItem::id)
    }
    val pagerState = rememberPagerState(pageCount = { section.featuredCards.size })

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val horizontalPadding = ((maxWidth - CommunityCardWidth) / 2f).coerceAtLeast(0.dp)

        HorizontalPager(
            state = pagerState,
            pageSize = PageSize.Fixed(CommunityCardWidth),
            pageSpacing = CommunityPageSpacing,
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                pagerSnapDistance = PagerSnapDistance.atMost(1),
            ),
            key = { index -> section.featuredCards[index].id },
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val card = section.featuredCards[page]
            val songs = remember(card.itemIds, songsById) {
                card.itemIds.mapNotNull(songsById::get).take(3)
            }
            val playlist = remember(card) { card.toPlaylistItem() }
            val openPlaylist = remember(playlist.id, mediaContext.navController) {
                { mediaContext.navController.navigate("online_playlist/${playlist.id}") }
            }
            val sequentialEndpoint = remember(card.playEndpoint, card.id) {
                card.playEndpoint ?: WatchEndpoint(playlistId = card.id)
            }
            val playPlaylist = remember(sequentialEndpoint, mediaContext.playerConnection) {
                { mediaContext.playerConnection.playQueue(YouTubeQueue.playlist(sequentialEndpoint)) }
            }
            val secondaryEndpoint = card.radioEndpoint ?: card.shuffleEndpoint
            val playSecondary = remember(secondaryEndpoint, mediaContext.playerConnection) {
                secondaryEndpoint?.let { endpoint ->
                    { mediaContext.playerConnection.playQueue(YouTubeQueue.playlist(endpoint)) }
                }
            }
            val showPlaylistMenu = remember(playlist, songs, mediaContext.menuState, mediaContext.scope) {
                {
                    mediaContext.menuState.show {
                        YouTubePlaylistMenu(
                            playlist = playlist,
                            songs = songs,
                            coroutineScope = mediaContext.scope,
                            onDismiss = mediaContext.menuState::dismiss,
                        )
                    }
                }
            }
            val onPlaySong: (SongItem, Int) -> Unit = remember(card.id, mediaContext.playerConnection, mediaContext.mediaMetadata) {
                { song, index ->
                    if (song.id == mediaContext.mediaMetadata()?.id) {
                        mediaContext.playerConnection.player.togglePlayPause()
                    } else {
                        val songEndpoint = song.endpoint?.let { endpoint ->
                            endpoint.copy(playlistId = endpoint.playlistId ?: card.id, index = endpoint.index ?: index)
                        } ?: WatchEndpoint(videoId = song.id, playlistId = card.id, index = index)
                        mediaContext.playerConnection.playQueue(YouTubeQueue.playlist(songEndpoint))
                    }
                }
            }
            val onSongMenu: (SongItem) -> Unit = remember(mediaContext.menuState, mediaContext.navController) {
                { song ->
                    mediaContext.menuState.show {
                        YouTubeSongMenu(
                            song = song,
                            navController = mediaContext.navController,
                            onDismiss = mediaContext.menuState::dismiss,
                        )
                    }
                }
            }

            CommunityPlaylistCard(
                card = card,
                songs = songs,
                isPlaying = mediaContext.isPlaying(),
                activeSongId = mediaContext.mediaMetadata()?.id,
                onOpen = openPlaylist,
                onPlay = playPlaylist,
                onSecondaryPlay = playSecondary,
                isSecondaryRadio = card.radioEndpoint != null,
                onMore = showPlaylistMenu,
                onPlaySong = onPlaySong,
                onSongMenu = onSongMenu,
            )
        }
    }
}

@Composable
internal fun CommunityPlaylistCard(
    card: HomePage.Section.FeaturedCard,
    songs: List<SongItem>,
    isPlaying: Boolean,
    activeSongId: String?,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onSecondaryPlay: (() -> Unit)?,
    isSecondaryRadio: Boolean,
    onMore: () -> Unit,
    onPlaySong: (SongItem, Int) -> Unit,
    onSongMenu: (SongItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(CommunityCardCornerRadius)
    val colorScheme = MaterialTheme.colorScheme
    val surfaceBrush = remember(
        colorScheme.primaryContainer,
        colorScheme.secondaryContainer,
        colorScheme.surfaceContainerHigh,
    ) {
        Brush.linearGradient(
            colors = listOf(
                colorScheme.primaryContainer.copy(alpha = 0.85f),
                colorScheme.secondaryContainer.copy(alpha = 0.68f),
                colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
            ),
        )
    }
    val scrimBrush = remember(colorScheme.surfaceContainerHigh) {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.42f to colorScheme.surfaceContainerHigh.copy(alpha = 0.62f),
            1.0f to colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        )
    }

    val collageThumbnails = remember(card.thumbnail, songs) {
        val songThumbs = songs.mapNotNull { it.thumbnail.takeIf(String::isNotBlank) }.distinct().take(3)
        val fallback = card.thumbnail?.takeIf(String::isNotBlank)
        val raw = when {
            songThumbs.size >= 3 -> songThumbs
            songThumbs.isNotEmpty() -> {
                val fill = fallback ?: songThumbs.first()
                List(3) { index -> songThumbs.getOrElse(index) { fill } }
            }
            fallback != null -> List(3) { fallback }
            else -> emptyList()
        }
        raw.map { it.resize(544, 544) }
    }

    Box(
        modifier = modifier
            .size(width = CommunityCardWidth, height = CommunityCardHeight)
            .yumaClickable(
                pressedScale = 0.96f,
                onLongClick = onMore,
                onClick = onOpen,
            )
            .containerTransformSource(
                key = "playlist-${card.id}",
                cornerRadius = CommunityCardCornerRadius,
                coverUrl = card.thumbnail,
            )
            .clip(cardShape)
            .background(brush = surfaceBrush, shape = cardShape)
            .border(
                width = 1.dp,
                color = colorScheme.outlineVariant.copy(alpha = 0.55f),
                shape = cardShape,
            ),
    ) {
        CommunityCoverCollage(
            thumbnails = collageThumbnails,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(CommunityCollageAreaHeight),
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(148.dp)
                .background(brush = scrimBrush),
        )

        Row(
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(SettingsDimensions.SpaceL),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceXS),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = card.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                card.subtitle?.takeIf(String::isNotBlank)?.let { subtitle ->
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(SettingsDimensions.SpaceM))

            FilledIconButton(
                onClick = onPlay,
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                ),
                modifier = Modifier.size(CommunityPlayButtonSize),
            ) {
                Icon(
                    painter = painterResource(R.drawable.play),
                    contentDescription = stringResource(R.string.play),
                    modifier = Modifier.size(CommunityPlayIconSize),
                )
            }
        }
    }
}

@Composable
private fun CommunityCoverCollage(
    thumbnails: List<String>,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier,
    ) {
        CollageCoverTile(
            imageUrl = thumbnails.getOrNull(1),
            tileSize = CommunityCollageSideCoverSize,
            rotationDegrees = -18f,
            offsetX = (-52).dp,
            offsetY = 18.dp,
        )
        CollageCoverTile(
            imageUrl = thumbnails.getOrNull(2),
            tileSize = CommunityCollageSideCoverSize,
            rotationDegrees = 18f,
            offsetX = 52.dp,
            offsetY = 22.dp,
        )
        CollageCoverTile(
            imageUrl = thumbnails.getOrNull(0),
            tileSize = CommunityCollageCenterCoverSize,
            rotationDegrees = -4f,
            offsetX = 0.dp,
            offsetY = 8.dp,
        )
    }
}

@Composable
private fun CollageCoverTile(
    imageUrl: String?,
    tileSize: Dp,
    rotationDegrees: Float,
    offsetX: Dp,
    offsetY: Dp,
) {
    val tileShape = RoundedCornerShape(CommunityCollageTileCornerRadius)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(tileSize)
            .graphicsLayer {
                rotationZ = rotationDegrees
                translationX = offsetX.toPx()
                translationY = offsetY.toPx()
                shadowElevation = 10.dp.toPx()
                shape = tileShape
                clip = true
            }
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                shape = tileShape,
            ),
    ) {
        if (imageUrl != null) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.queue_music),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

@ThemePreviews
@Composable
private fun CommunityPlaylistCardPreview() {
    TestThemeWrapper {
        val sampleCard = HomePage.Section.FeaturedCard(
            id = "sample_playlist",
            title = "Late Night Lo-Fi Beats",
            subtitle = "Chillhop Music • 48 songs",
            thumbnail = null,
            endpoint = null,
            playEndpoint = null,
            shuffleEndpoint = null,
            radioEndpoint = null,
            itemIds = listOf("s1", "s2", "s3"),
        )
        val sampleSongs = listOf(
            SongItem(id = "s1", title = "Midnight Coffee", artists = emptyList(), thumbnail = "thumb1"),
            SongItem(id = "s2", title = "Rainy Window", artists = emptyList(), thumbnail = "thumb2"),
            SongItem(id = "s3", title = "City Lights", artists = emptyList(), thumbnail = "thumb3"),
        )
        Box(modifier = Modifier.padding(SettingsDimensions.SpaceL)) {
            CommunityPlaylistCard(
                card = sampleCard,
                songs = sampleSongs,
                isPlaying = false,
                activeSongId = null,
                onOpen = {},
                onPlay = {},
                onSecondaryPlay = {},
                isSecondaryRadio = false,
                onMore = {},
                onPlaySong = { _, _ -> },
                onSongMenu = {},
            )
        }
    }
}
