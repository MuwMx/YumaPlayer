/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Scale
import kotlinx.coroutines.launch
import kotlin.math.abs
import re.muwmix.yuma.R
import re.muwmix.yuma.extensions.togglePlayPause
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.WatchEndpoint
import re.muwmix.yuma.innertube.pages.HomePage
import re.muwmix.yuma.innertube.pages.toPlaylistItem
import re.muwmix.yuma.playback.queues.YouTubeQueue
import re.muwmix.yuma.ui.component.YumaIconButton
import re.muwmix.yuma.ui.menu.YouTubePlaylistMenu
import re.muwmix.yuma.ui.menu.YouTubeSongMenu
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.TestThemeWrapper
import re.muwmix.yuma.ui.theme.ThemePreviews
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover
import re.muwmix.yuma.ui.utils.resize

// --- Community / Featured Card Geometry ---
private val CommunityCardWidth = 276.dp
private val CommunityCardHeight = 288.dp
private val CommunityCollageAreaHeight = 204.dp
private val CommunityCollageSideCoverSize = 112.dp
private val CommunityCollageCenterCoverSize = 128.dp
private val CommunityPlayButtonSize = 48.dp
private val CommunityPlayIconSize = 22.dp
private val CommunityPageSpacing = 14.dp
private val CollagePixelShadowOffsetX = 3.dp
private val CollagePixelShadowOffsetY = 3.dp
private const val CollagePixelShadowAlpha = 0.28f
private val CollageDropShadowOffsetY = 4.dp
private val CollageDropShadowSpread = 2.dp
private const val CollageDropShadowCoreAlpha = 0.18f
private const val CollageDropShadowHaloAlpha = 0.08f
private const val CollageBorderAlphaScale = 0.64f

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
    val cards = remember(section) { section.featuredCards }
    val cardIds = remember(cards) { cards.map { it.id } }
    val coroutineScope = rememberCoroutineScope()

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth(),
    ) {
        key(cardIds) {
            val pagerState = rememberPagerState(pageCount = { cards.size })

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val horizontalPadding = ((maxWidth - CommunityCardWidth) / 2f).coerceAtLeast(0.dp)

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .width(CommunityCardWidth * 0.9f)
                        .height(22.dp)
                        .drawBehind {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val radius = size.width / 2f
                            val scaleY = if (size.width > 0f) size.height / size.width else 1f
                            scale(scaleX = 1f, scaleY = scaleY, pivot = center) {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        0.0f to Color.Black.copy(alpha = 0.45f),
                                        0.6f to Color.Black.copy(alpha = 0.16f),
                                        1.0f to Color.Transparent,
                                        center = center,
                                        radius = radius,
                                    ),
                                    radius = radius,
                                    center = center,
                                )
                            }
                        },
                )

                HorizontalPager(
                    state = pagerState,
                    pageSize = PageSize.Fixed(CommunityCardWidth),
                    pageSpacing = CommunityPageSpacing,
                    contentPadding = PaddingValues(horizontal = horizontalPadding),
                    flingBehavior = PagerDefaults.flingBehavior(
                        state = pagerState,
                        pagerSnapDistance = PagerSnapDistance.atMost(1),
                    ),
                    key = { index -> cards.getOrNull(index)?.id ?: "community_fallback_$index" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                ) { page ->
                    val card = cards.getOrNull(page) ?: return@HorizontalPager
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

                    Box(
                        modifier = Modifier.graphicsLayer {
                            val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            val absOffset = abs(pageOffset).coerceIn(0f, 1f)
                            cameraDistance = 14f * density
                            rotationY = if (absOffset < 0.01f) 0f else (pageOffset * -22f).coerceIn(-28f, 28f)
                            val scale = lerp(0.88f, 1f, 1f - absOffset)
                            scaleX = scale
                            scaleY = scale
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            alpha = lerp(0.62f, 1f, 1f - absOffset)
                        },
                    ) {
                        CommunityPlaylistCard(
                            card = card,
                            songs = songs,
                            isPlaying = mediaContext.isPlaying(),
                            activeSongId = mediaContext.mediaMetadata()?.id,
                            isFront = page == pagerState.currentPage,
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

            val dotTokens = LocalYumaDesignTokens.current
            val dotShape = rememberYumaCardShape(tokens = dotTokens, radiusOverrideDp = 3f)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 12.dp),
            ) {
                repeat(cards.size) { index ->
                    val isSelected = index == pagerState.currentPage
                    val dotWidth by animateDpAsState(
                        targetValue = if (isSelected) 20.dp else 7.dp,
                        animationSpec = tween(durationMillis = 220),
                        label = "communityDotWidth",
                    )
                    val dotColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
                        },
                        animationSpec = tween(durationMillis = 220),
                        label = "communityDotColor",
                    )
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(dotWidth)
                            .yumaClickable(
                                onClick = {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(index)
                                    }
                                },
                            )
                            .clip(dotShape)
                            .background(dotColor, dotShape),
                    )
                }
            }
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
    isFront: Boolean = true,
) {
    val tokens = LocalYumaDesignTokens.current
    val cardRadius = (tokens.cornerRadiusDp * 1.5f).coerceAtMost(32f)
    val cardShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = cardRadius)
    val colorScheme = MaterialTheme.colorScheme
    val borderWidth by animateDpAsState(
        targetValue = if (isFront) (tokens.borderWidthDp + 0.5f).dp else tokens.borderWidthDp.dp,
        animationSpec = tween(durationMillis = 220),
        label = "communityCardBorderWidth",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFront) {
            colorScheme.primary.copy(alpha = 0.62f)
        } else {
            colorScheme.onSurface.copy(alpha = (tokens.surfaceBorderAlpha * 0.6f).coerceIn(0f, 1f))
        },
        animationSpec = tween(durationMillis = 220),
        label = "communityCardBorderColor",
    )
    val playButtonShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = 24f)
    val effectScale = if (tokens.bgEffectAlpha != 0.12f) (tokens.bgEffectAlpha / 0.12f).coerceIn(0f, 1.5f) else 1f
    val surfaceBrush = remember(
        colorScheme.primaryContainer,
        colorScheme.secondaryContainer,
        colorScheme.surfaceContainerHigh,
        effectScale,
    ) {
        Brush.linearGradient(
            colors = listOf(
                colorScheme.primaryContainer.copy(alpha = (0.85f * effectScale).coerceIn(0f, 0.95f)),
                colorScheme.secondaryContainer.copy(alpha = (0.68f * effectScale).coerceIn(0f, 0.95f)),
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
            .yumaHardShadow(
                shape = cardShape,
                enabled = tokens.hardShadowEnabled,
            )
            .then(
                if (tokens.pixelCornersEnabled) {
                    Modifier
                        .yumaPixelClippedCover(
                            cornerRadiusDp = cardRadius,
                            borderColor = borderColor,
                            borderWidth = borderWidth,
                            tokens = tokens,
                        )
                        .background(colorScheme.surfaceContainerHigh)
                } else {
                    Modifier
                        .clip(cardShape)
                        .background(brush = surfaceBrush, shape = cardShape)
                        .then(
                            if (tokens.borderWidthDp > 0f && tokens.surfaceBorderAlpha > 0f) {
                                Modifier.border(
                                    width = borderWidth,
                                    color = borderColor,
                                    shape = cardShape,
                                )
                            } else {
                                Modifier
                            },
                        )
                },
            ),
    ) {
        CommunityCoverCollage(
            thumbnails = collageThumbnails,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(CommunityCollageAreaHeight)
                .containerTransformSource(
                    key = "playlist-${card.id}",
                    cornerRadius = cardRadius.dp,
                    coverUrl = card.thumbnail,
                ),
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

            YumaIconButton(
                onClick = onPlay,
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
                size = CommunityPlayButtonSize,
                shape = playButtonShape,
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
    val tokens = LocalYumaDesignTokens.current
    val cardShape = rememberYumaCardShape(tokens)
    val shadowColor = MaterialTheme.colorScheme.scrim
    val borderColor = MaterialTheme.colorScheme.onSurface.copy(
        alpha = (tokens.surfaceBorderAlpha * CollageBorderAlphaScale).coerceIn(0f, 1f),
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(tileSize)
            .graphicsLayer {
                rotationZ = rotationDegrees
                translationX = offsetX.toPx()
                translationY = offsetY.toPx()
            }
            .drawBehind {
                if (tokens.pixelCornersEnabled) {
                    drawRect(
                        color = shadowColor.copy(alpha = CollagePixelShadowAlpha),
                        topLeft = Offset(
                            x = CollagePixelShadowOffsetX.toPx(),
                            y = CollagePixelShadowOffsetY.toPx(),
                        ),
                        size = size,
                    )
                } else {
                    val cornerRadiusPx = tokens.cornerRadiusDp.dp.toPx()
                    val offsetYPx = CollageDropShadowOffsetY.toPx()
                    val spreadPx = CollageDropShadowSpread.toPx()
                    drawRoundRect(
                        color = shadowColor.copy(alpha = CollageDropShadowHaloAlpha),
                        topLeft = Offset(x = -spreadPx, y = offsetYPx - spreadPx * 0.5f),
                        size = size.copy(
                            width = size.width + spreadPx * 2f,
                            height = size.height + spreadPx * 2f,
                        ),
                        cornerRadius = CornerRadius(cornerRadiusPx + spreadPx),
                    )
                    drawRoundRect(
                        color = shadowColor.copy(alpha = CollageDropShadowCoreAlpha),
                        topLeft = Offset(x = 0f, y = offsetYPx),
                        size = size,
                        cornerRadius = CornerRadius(cornerRadiusPx),
                    )
                }
            }
            .then(
                if (tokens.pixelCornersEnabled) {
                    Modifier
                        .yumaPixelClippedCover(
                            cornerRadiusDp = tokens.cornerRadiusDp,
                            borderColor = borderColor,
                            borderWidth = tokens.borderWidthDp.dp,
                            tokens = tokens,
                        )
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                } else {
                    Modifier
                        .clip(cardShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .then(
                            if (tokens.borderWidthDp > 0f && tokens.surfaceBorderAlpha > 0f) {
                                Modifier.border(
                                    width = tokens.borderWidthDp.dp,
                                    color = borderColor,
                                    shape = cardShape,
                                )
                            } else {
                                Modifier
                            },
                        )
                },
            ),
    ) {
        if (imageUrl != null) {
            val context = LocalContext.current
            val tileSizePx = with(LocalDensity.current) { tileSize.roundToPx().coerceAtLeast(1) }
            val imageRequest = remember(imageUrl, tileSizePx, context) {
                ImageRequest.Builder(context)
                    .data(imageUrl.resize(tileSizePx, tileSizePx))
                    .size(tileSizePx, tileSizePx)
                    .scale(Scale.FILL)
                    .build()
            }
            AsyncImage(
                model = imageRequest,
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
