/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.spotifyhome

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.HomeShelfThumbnailCornerRadius
import re.muwmix.yuma.constants.ListItemHeight
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.innertube.models.Artist
import re.muwmix.yuma.innertube.models.PlaylistItem
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.spotify.SPOTIFY_PLACEHOLDER_PREFIX
import re.muwmix.yuma.spotify.SpotifyHomeSection
import re.muwmix.yuma.spotify.SpotifyMapper
import re.muwmix.yuma.spotify.models.SpotifyAlbum
import re.muwmix.yuma.spotify.models.SpotifyArtist
import re.muwmix.yuma.spotify.models.SpotifyPlaylist
import re.muwmix.yuma.spotify.models.SpotifyTrack
import re.muwmix.yuma.ui.component.GridItem
import re.muwmix.yuma.ui.component.ItemThumbnail
import re.muwmix.yuma.ui.component.OverlayPlayButton
import re.muwmix.yuma.ui.component.RevealSeenState
import re.muwmix.yuma.ui.component.YouTubeGridItem
import re.muwmix.yuma.ui.component.YumaTrackRow
import re.muwmix.yuma.ui.component.YumaTrackRowStyle
import re.muwmix.yuma.ui.component.rememberRevealSeenState
import re.muwmix.yuma.ui.component.revealOnAppear
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.YdsInsets
import re.muwmix.yuma.ui.theme.rememberYumaArtistShape
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.scrollCurveItem
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import re.muwmix.yuma.ui.theme.yumaSegmentPosition
import re.muwmix.yuma.ui.utils.SnapLayoutInfoProvider
import re.muwmix.yuma.ui.utils.resize
import re.muwmix.yuma.utils.LikeSourceResolver
import re.muwmix.yuma.utils.makeTimeString

private const val MAX_VISIBLE_DOTS = 5

@Composable
internal fun resolveSpotifySectionTitle(section: SpotifyHomeSection): String {
    val title = section.title
    return when {
        title.startsWith("spotify_because_you_like:") -> {
            val artistName = title.removePrefix("spotify_because_you_like:")
            stringResource(R.string.spotify_because_you_like, artistName)
        }
        title == "spotify_top_tracks" -> stringResource(R.string.spotify_top_tracks)
        title == "spotify_top_artists" -> stringResource(R.string.spotify_top_artists)
        title == "spotify_made_for_you" -> stringResource(R.string.spotify_made_for_you)
        title == "spotify_discover" -> stringResource(R.string.spotify_discover)
        title == "spotify_your_playlists" -> stringResource(R.string.spotify_your_playlists)
        title == "spotify_new_releases" -> stringResource(R.string.spotify_new_releases)
        title == "spotify_quick_picks" -> stringResource(R.string.quick_picks)
        title == "spotify_recently_played" -> stringResource(R.string.spotify_recently_played)
        title == "spotify_dynamic_mix" -> stringResource(R.string.spotify_dynamic_mix)
        title == "spotify_time_morning" -> stringResource(R.string.spotify_time_morning)
        title == "spotify_time_day" -> stringResource(R.string.spotify_time_day)
        title == "spotify_time_evening" -> stringResource(R.string.spotify_time_evening)
        title == "spotify_time_night" -> stringResource(R.string.spotify_time_night)
        else -> title
    }
}

private fun resolveSpotifyTrackActive(
    track: SpotifyTrack,
    currentMetadata: MediaMetadata?,
    cleanTrackId: String?,
): Boolean = currentMetadata != null && (
    currentMetadata.id == track.id ||
        currentMetadata.id == "$SPOTIFY_PLACEHOLDER_PREFIX${track.id}" ||
        (cleanTrackId != null && (
            currentMetadata.id == cleanTrackId ||
                currentMetadata.id == "$SPOTIFY_PLACEHOLDER_PREFIX$cleanTrackId" ||
                currentMetadata.spotifyTrackId == cleanTrackId
            )) ||
        (track.id.isNotBlank() && currentMetadata.spotifyTrackId == track.id)
    )

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SpotifyTrackSectionRow(
    tracks: List<SpotifyTrack>,
    horizontalItemWidth: Dp,
    onTrackClick: (SpotifyTrack) -> Unit,
    modifier: Modifier = Modifier,
    widthFactor: Float = 0.9f,
    isPlayingProvider: () -> Boolean = { false },
    mediaMetadataProvider: () -> MediaMetadata? = { null },
    onTrackLongClick: ((SpotifyTrack) -> Unit)? = null,
    revealSeenState: RevealSeenState = rememberRevealSeenState(),
) {
    val tokens = LocalYumaDesignTokens.current
    val rowCount = tracks.size.coerceIn(1, 4)
    val pageCount = (tracks.size + rowCount - 1) / rowCount
    if (tokens.pixelCornersEnabled) {
        val pages = remember(tracks, rowCount) { tracks.chunked(rowCount) }
        if (pages.isEmpty()) return
        val pagerState = rememberPagerState(pageCount = { pages.size })
        HorizontalPager(
            state = pagerState,
            pageSize = PageSize.Fixed(horizontalItemWidth),
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                pagerSnapDistance = PagerSnapDistance.atMost(1),
            ),
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 12.dp,
            verticalAlignment = Alignment.Top,
            modifier = modifier.fillMaxWidth(),
        ) { pageIndex ->
            val pageTracks = pages[pageIndex]
            val count = pageTracks.size
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                pageTracks.forEachIndexed { index, track ->
                    val globalIndex = pageIndex * rowCount + index
                    val cleanTrackId = remember(track.id) { LikeSourceResolver.extractCleanSpotifyId(track.id) }
                    val currentMetadata = mediaMetadataProvider()
                    val isActive = resolveSpotifyTrackActive(track, currentMetadata, cleanTrackId)
                    val openTrackMenu = onTrackLongClick?.let { cb -> { cb(track) } }
                    YumaTrackRow(
                        title = track.name,
                        subtitle = track.artists.joinToString { it.name },
                        thumbnailUrl = SpotifyMapper.getTrackThumbnailMedium(track),
                        durationMs = track.durationMs.toLong(),
                        isExplicit = track.explicit,
                        onClick = { onTrackClick(track) },
                        onLongClick = openTrackMenu,
                        onMenuClick = openTrackMenu,
                        style = YumaTrackRowStyle.Segmented,
                        segmentPosition = yumaSegmentPosition(index, count),
                        segmentIndex = index,
                        segmentCount = count,
                        isActive = isActive,
                        isPlaying = isPlayingProvider(),
                        showSongIconPlaceholder = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .revealOnAppear(
                                key = "spotify_track_${track.id}_$globalIndex",
                                seenState = revealSeenState,
                                delayMillis = minOf(index, 4) * 60,
                            ),
                    )
                }
            }
        }
        return
    }
    val lazyGridState = rememberLazyGridState()
    val snapLayoutInfoProvider = remember(lazyGridState, widthFactor) {
        SnapLayoutInfoProvider(
            lazyGridState = lazyGridState,
            positionInLayout = { layoutSize, itemSize ->
                layoutSize * widthFactor / 2f - itemSize / 2f
            },
        )
    }
    Column(modifier = modifier.fillMaxWidth()) {
        LazyHorizontalGrid(
            state = lazyGridState,
            rows = GridCells.Fixed(rowCount),
            flingBehavior = rememberSnapFlingBehavior(snapLayoutInfoProvider),
            contentPadding = YdsInsets.stableSystemBars
                .only(WindowInsetsSides.Horizontal)
                .asPaddingValues(),
            modifier = Modifier
                .fillMaxWidth()
                .height(ListItemHeight * rowCount),
        ) {
            gridItemsIndexed(
                items = tracks,
                key = { _, track -> "spotify_track_${track.id}" },
                contentType = { _, _ -> "spotify_track" }
            ) { index, track ->
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .width(horizontalItemWidth)
                        .revealOnAppear(
                            key = "spotify_track_${track.id}_$index",
                            seenState = revealSeenState,
                            delayMillis = minOf(index, 4) * 60,
                        ),
                ) {
                    val cleanTrackId = remember(track.id) { LikeSourceResolver.extractCleanSpotifyId(track.id) }
                    val currentMetadata = mediaMetadataProvider()
                    val isActive = resolveSpotifyTrackActive(track, currentMetadata, cleanTrackId)
                    val openTrackMenu = onTrackLongClick?.let { cb -> { cb(track) } }
                    YumaTrackRow(
                        title = track.name,
                        subtitle = track.artists.joinToString { it.name },
                        thumbnailUrl = SpotifyMapper.getTrackThumbnailMedium(track),
                        durationMs = track.durationMs.toLong(),
                        isExplicit = track.explicit,
                        onClick = { onTrackClick(track) },
                        onLongClick = openTrackMenu,
                        onMenuClick = openTrackMenu,
                        isActive = isActive,
                        isPlaying = isPlayingProvider(),
                        showSongIconPlaceholder = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (pageCount > 1) {
            val currentPage by remember(lazyGridState, rowCount, pageCount) {
                derivedStateOf {
                    when {
                        !lazyGridState.canScrollBackward -> 0
                        !lazyGridState.canScrollForward -> pageCount - 1
                        else -> {
                            val layoutInfo = lazyGridState.layoutInfo
                            val viewportCenter =
                                (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                            val centeredItem = layoutInfo.visibleItemsInfo.minByOrNull { item ->
                                kotlin.math.abs((item.offset.x + item.size.width / 2) - viewportCenter)
                            }
                            val idx = centeredItem?.index ?: lazyGridState.firstVisibleItemIndex
                            (idx / rowCount).coerceIn(0, pageCount - 1)
                        }
                    }
                }
            }
            val animationsDisabled = LocalAnimationsDisabled.current
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                val visibleCount = minOf(pageCount, MAX_VISIBLE_DOTS)
                val windowStart = (currentPage - visibleCount / 2).coerceIn(
                    0,
                    (pageCount - visibleCount).coerceAtLeast(0),
                )
                for (index in windowStart until (windowStart + visibleCount)) {
                    val isSelected = index == currentPage
                    val targetWidth = if (isSelected) 18.dp else 6.dp
                    val dotWidth = if (animationsDisabled) {
                        targetWidth
                    } else {
                        val animatedWidth by animateDpAsState(
                            targetValue = targetWidth,
                            animationSpec = tween(durationMillis = 220),
                            label = "spotifySectionDotWidth",
                        )
                        animatedWidth
                    }
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(dotWidth)
                            .clip(CircleShape)
                            .background(
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                },
                                shape = CircleShape,
                            ),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SpotifyTrackCardSectionRow(
    tracks: List<SpotifyTrack>,
    onTrackClick: (SpotifyTrack) -> Unit,
    modifier: Modifier = Modifier,
    isPlayingProvider: () -> Boolean = { false },
    mediaMetadataProvider: () -> MediaMetadata? = { null },
    onTrackLongClick: ((SpotifyTrack) -> Unit)? = null,
    revealSeenState: RevealSeenState = rememberRevealSeenState(),
) {
    val tokens = LocalYumaDesignTokens.current
    val cardShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = HomeShelfThumbnailCornerRadius.value)
    val outerCardShape = rememberYumaCardShape(tokens = tokens)
    val pixelCardBg = MaterialTheme.colorScheme.surfaceContainerLow
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(15.dp),
        modifier = modifier,
    ) {
        itemsIndexed(
            items = tracks,
            key = { _, track -> "spotify_track_card_${track.id}" },
            contentType = { _, _ -> "spotify_track_card" }
        ) { index, track ->
            val cleanTrackId = remember(track.id) { LikeSourceResolver.extractCleanSpotifyId(track.id) }
            val currentMetadata = mediaMetadataProvider()
            val isActive = resolveSpotifyTrackActive(track, currentMetadata, cleanTrackId)
            val cardContent: @Composable () -> Unit = {
                GridItem(
                    title = track.name,
                    subtitle = track.artists.joinToString { it.name },
                    fillMaxWidth = true,
                    modifier = Modifier
                        .width(if (tokens.pixelCornersEnabled) 158.dp else 150.dp)
                        .revealOnAppear(
                            key = "spotify_track_card_${track.id}_$index",
                            seenState = revealSeenState,
                            delayMillis = minOf(index, 4) * 60,
                        )
                        .padding(end = shadowPad, bottom = shadowPad)
                        .yumaClickable(
                            onLongClick = onTrackLongClick?.let { cb -> { cb(track) } },
                            onClick = { onTrackClick(track) },
                        )
                        .then(
                            if (tokens.pixelCornersEnabled) {
                                Modifier
                                    .yumaHardShadow(
                                        shape = outerCardShape,
                                        enabled = tokens.hardShadowEnabled,
                                        offsetX = 2.dp,
                                        offsetY = 2.dp,
                                    )
                                    .yumaGlassCard(shape = outerCardShape)
                                    .padding(8.dp)
                            } else {
                                Modifier
                            },
                        ),
                    thumbnailContent = {
                        ItemThumbnail(
                            thumbnailUrl = SpotifyMapper.getTrackThumbnailMedium(track),
                            isActive = isActive,
                            isPlaying = isPlayingProvider(),
                            shape = cardShape,
                            modifier = Modifier.yumaCoverBorder(
                                shape = cardShape,
                                tokens = tokens,
                                cornerRadiusDp = HomeShelfThumbnailCornerRadius.value,
                            ),
                        )
                        OverlayPlayButton(visible = !isActive)
                        if (track.durationMs > 0L) {
                            val durationBadgeModifier = if (tokens.pixelCornersEnabled) {
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .yumaPixelSurface(
                                        backgroundColor = Color.Black,
                                        borderColor = Color.White.copy(alpha = 0.25f),
                                        borderWidth = 1.dp,
                                        cornerRadiusDp = 4f,
                                        tokens = tokens,
                                    )
                            } else {
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(50))
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = durationBadgeModifier,
                            ) {
                                Text(
                                    text = makeTimeString(track.durationMs.toLong()),
                                    fontFamily = LocalAccentFontFamily.current,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                    },
                )
            }
            if (tokens.pixelCornersEnabled) {
                CompositionLocalProvider(LocalYumaSurfaceColor provides pixelCardBg) {
                    cardContent()
                }
            } else {
                cardContent()
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SpotifyArtistSectionRow(
    artists: List<SpotifyArtist>,
    onArtistClick: (SpotifyArtist) -> Unit,
    modifier: Modifier = Modifier,
    onArtistLongClick: ((SpotifyArtist) -> Unit)? = null,
    revealSeenState: RevealSeenState = rememberRevealSeenState(),
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val tokens = LocalYumaDesignTokens.current
    val artistShape = rememberYumaArtistShape(tokens)
    val outerCardShape = rememberYumaCardShape(tokens = tokens)
    val pixelCardBg = MaterialTheme.colorScheme.surfaceContainerLow
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val artistImageSizePx = remember(density) { with(density) { 140.dp.roundToPx().coerceIn(160, 360) } }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(15.dp),
        modifier = modifier,
    ) {
        itemsIndexed(
            items = artists,
            key = { _, artist -> "spotify_artist_${artist.id}" },
            contentType = { _, _ -> "spotify_artist" }
        ) { index, artist ->
            val thumbnail = remember(artist.id) {
                SpotifyMapper.getArtistThumbnail(artist)
            }
            val imageRequest = remember(context, thumbnail, artistImageSizePx) {
                ImageRequest.Builder(context)
                    .data(thumbnail?.resize(artistImageSizePx, artistImageSizePx))
                    .size(artistImageSizePx, artistImageSizePx)
                    .allowHardware(true)
                    .build()
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(if (tokens.pixelCornersEnabled) 156.dp else 140.dp)
                    .revealOnAppear(
                        key = "spotify_artist_${artist.id}_$index",
                        seenState = revealSeenState,
                        delayMillis = minOf(index, 4) * 60,
                    )
                    .scrollCurveItem()
                    .padding(end = shadowPad, bottom = shadowPad)
                    .yumaClickable(
                        onLongClick = onArtistLongClick?.let { cb -> { cb(artist) } },
                        onClick = { onArtistClick(artist) },
                    )
                    .then(
                        if (tokens.pixelCornersEnabled) {
                            Modifier
                                .yumaHardShadow(
                                    shape = outerCardShape,
                                    enabled = tokens.hardShadowEnabled,
                                    offsetX = 2.dp,
                                    offsetY = 2.dp,
                                )
                                .yumaGlassCard(shape = outerCardShape)
                                .padding(8.dp)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                val innerContent: @Composable () -> Unit = {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(140.dp)
                            .containerTransformSource(
                                key = "artist-${artist.id}",
                                coverUrl = thumbnail,
                                isCircle = !tokens.pixelCornersEnabled,
                            )
                            .then(
                                if (tokens.pixelCornersEnabled) {
                                    Modifier.yumaPixelClippedCover(
                                        cornerRadiusDp = tokens.artistCornerRadiusDp,
                                        tokens = tokens,
                                    )
                                } else {
                                    Modifier
                                        .clip(artistShape)
                                        .yumaCoverBorder(shape = artistShape, tokens = tokens)
                                },
                            ),
                    )
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (tokens.pixelCornersEnabled) {
                    CompositionLocalProvider(LocalYumaSurfaceColor provides pixelCardBg) {
                        innerContent()
                    }
                } else {
                    innerContent()
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SpotifyAlbumSectionRow(
    albums: List<SpotifyAlbum>,
    onAlbumClick: (SpotifyAlbum) -> Unit,
    onPlayAlbum: (SpotifyAlbum) -> Unit,
    modifier: Modifier = Modifier,
    isPlayingProvider: () -> Boolean = { false },
    mediaMetadataProvider: () -> MediaMetadata? = { null },
    queueTitleProvider: () -> String? = { null },
    queueOriginRouteProvider: () -> String? = { null },
    onAlbumLongClick: ((SpotifyAlbum) -> Unit)? = null,
    revealSeenState: RevealSeenState = rememberRevealSeenState(),
) {
    val tokens = LocalYumaDesignTokens.current
    val outerCardShape = rememberYumaCardShape(tokens = tokens)
    val pixelCardBg = MaterialTheme.colorScheme.surfaceContainerLow
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(15.dp),
        modifier = modifier,
    ) {
        itemsIndexed(
            items = albums,
            key = { _, album -> "spotify_album_${album.id}" },
            contentType = { _, _ -> "spotify_album" }
        ) { index, album ->
            val albumItem = remember(album.id) {
                AlbumItem(
                    browseId = album.id,
                    playlistId = album.id,
                    title = album.name,
                    artists = album.artists.map { Artist(it.name, it.id) },
                    thumbnail = SpotifyMapper.getAlbumThumbnail(album).orEmpty(),
                )
            }
            val currentMetadata = mediaMetadataProvider()
            val currentQueueTitle = queueTitleProvider()
            val currentQueueOriginRoute = queueOriginRouteProvider()
            val isActive = currentMetadata?.id != null && (
                currentMetadata.album?.id == album.id ||
                    currentMetadata.id == album.id ||
                    currentMetadata.id == "$SPOTIFY_PLACEHOLDER_PREFIX${album.id}" ||
                    currentQueueOriginRoute == "spotify_album/${album.id}" ||
                    (currentQueueTitle != null && currentQueueTitle == album.name)
                )
            val cardContent: @Composable () -> Unit = {
                YouTubeGridItem(
                    item = albumItem,
                    isActive = isActive,
                    isPlaying = isPlayingProvider(),
                    fillMaxWidth = true,
                    thumbnailCornerRadius = HomeShelfThumbnailCornerRadius,
                    thumbnailModifier = Modifier.containerTransformSource(
                        key = "album-${album.id}",
                        cornerRadius = HomeShelfThumbnailCornerRadius,
                        coverUrl = albumItem.thumbnail,
                    ),
                    onPlayClick = { onPlayAlbum(album) },
                    modifier = Modifier
                        .width(if (tokens.pixelCornersEnabled) 158.dp else 150.dp)
                        .revealOnAppear(
                            key = "spotify_album_${album.id}_$index",
                            seenState = revealSeenState,
                            delayMillis = minOf(index, 4) * 60,
                        )
                        .padding(end = shadowPad, bottom = shadowPad)
                        .yumaClickable(
                            onLongClick = onAlbumLongClick?.let { cb -> { cb(album) } },
                            onClick = { onAlbumClick(album) },
                        )
                        .then(
                            if (tokens.pixelCornersEnabled) {
                                Modifier
                                    .yumaHardShadow(
                                        shape = outerCardShape,
                                        enabled = tokens.hardShadowEnabled,
                                        offsetX = 2.dp,
                                        offsetY = 2.dp,
                                    )
                                    .yumaGlassCard(shape = outerCardShape)
                                    .padding(8.dp)
                            } else {
                                Modifier
                            },
                        ),
                )
            }
            if (tokens.pixelCornersEnabled) {
                CompositionLocalProvider(LocalYumaSurfaceColor provides pixelCardBg) {
                    cardContent()
                }
            } else {
                cardContent()
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SpotifyPlaylistSectionRow(
    playlists: List<SpotifyPlaylist>,
    onPlaylistClick: (SpotifyPlaylist) -> Unit,
    onPlayPlaylist: (SpotifyPlaylist) -> Unit,
    modifier: Modifier = Modifier,
    isPlayingProvider: () -> Boolean = { false },
    mediaMetadataProvider: () -> MediaMetadata? = { null },
    queueTitleProvider: () -> String? = { null },
    queueOriginRouteProvider: () -> String? = { null },
    onPlaylistLongClick: ((SpotifyPlaylist) -> Unit)? = null,
    revealSeenState: RevealSeenState = rememberRevealSeenState(),
) {
    val tokens = LocalYumaDesignTokens.current
    val outerCardShape = rememberYumaCardShape(tokens = tokens)
    val pixelCardBg = MaterialTheme.colorScheme.surfaceContainerLow
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(15.dp),
        modifier = modifier,
    ) {
        itemsIndexed(
            items = playlists,
            key = { _, playlist -> "spotify_playlist_${playlist.id}" },
            contentType = { _, _ -> "spotify_playlist" }
        ) { index, playlist ->
            val playlistItem = remember(playlist.id) {
                PlaylistItem(
                    id = playlist.id,
                    title = playlist.name,
                    author = playlist.owner?.displayName?.let { Artist(it, null) },
                    songCountText = playlist.tracks?.total?.takeIf { it > 0 }?.toString(),
                    thumbnail = SpotifyMapper.getPlaylistThumbnail(playlist).orEmpty(),
                    playEndpoint = null,
                    shuffleEndpoint = null,
                    radioEndpoint = null,
                )
            }
            val currentMetadata = mediaMetadataProvider()
            val currentQueueTitle = queueTitleProvider()
            val currentQueueOriginRoute = queueOriginRouteProvider()
            val isActive = currentMetadata?.id != null && (
                currentMetadata.album?.id == playlist.id ||
                    currentQueueOriginRoute == "spotify_playlist/${playlist.id}" ||
                    (currentQueueTitle != null && currentQueueTitle == playlist.name)
                )
            val cardContent: @Composable () -> Unit = {
                YouTubeGridItem(
                    item = playlistItem,
                    isActive = isActive,
                    isPlaying = isPlayingProvider(),
                    fillMaxWidth = true,
                    thumbnailCornerRadius = HomeShelfThumbnailCornerRadius,
                    thumbnailModifier = Modifier.containerTransformSource(
                        key = "playlist-${playlist.id}",
                        cornerRadius = HomeShelfThumbnailCornerRadius,
                        coverUrl = playlistItem.thumbnail,
                    ),
                    onPlayClick = { onPlayPlaylist(playlist) },
                    modifier = Modifier
                        .width(if (tokens.pixelCornersEnabled) 158.dp else 150.dp)
                        .revealOnAppear(
                            key = "spotify_playlist_${playlist.id}_$index",
                            seenState = revealSeenState,
                            delayMillis = minOf(index, 4) * 60,
                        )
                        .padding(end = shadowPad, bottom = shadowPad)
                        .yumaClickable(
                            onLongClick = onPlaylistLongClick?.let { cb -> { cb(playlist) } },
                            onClick = { onPlaylistClick(playlist) },
                        )
                        .then(
                            if (tokens.pixelCornersEnabled) {
                                Modifier
                                    .yumaHardShadow(
                                        shape = outerCardShape,
                                        enabled = tokens.hardShadowEnabled,
                                        offsetX = 2.dp,
                                        offsetY = 2.dp,
                                    )
                                    .yumaGlassCard(shape = outerCardShape)
                                    .padding(8.dp)
                            } else {
                                Modifier
                            },
                        ),
                )
            }
            if (tokens.pixelCornersEnabled) {
                CompositionLocalProvider(LocalYumaSurfaceColor provides pixelCardBg) {
                    cardContent()
                }
            } else {
                cardContent()
            }
        }
    }
}
