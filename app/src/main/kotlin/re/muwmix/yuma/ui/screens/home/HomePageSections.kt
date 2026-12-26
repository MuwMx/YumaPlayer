/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YdsInsets
import re.muwmix.yuma.ui.theme.rememberYumaArtistShape
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Scale
import kotlinx.coroutines.CoroutineScope
import re.muwmix.yuma.constants.ListThumbnailSize
import re.muwmix.yuma.constants.YumaThumbnailCornerRadius
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.innertube.models.BrowseEndpoint
import re.muwmix.yuma.innertube.models.PlaylistItem
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.pages.HomePage
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.component.RevealSeenState
import re.muwmix.yuma.ui.component.rememberRevealSeenState
import re.muwmix.yuma.ui.component.revealOnAppear
import re.muwmix.yuma.ui.screens.Screens
import re.muwmix.yuma.ui.navigation.buildBrowseRoute
import re.muwmix.yuma.ui.utils.resize

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomePageSectionContent(
    section: HomePage.Section,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    scope: CoroutineScope,
    modifier: Modifier = Modifier,
    revealSeenState: RevealSeenState = rememberRevealSeenState(),
    sectionIndex: Int = 0,
) {
    if (section.featuredCards.isNotEmpty()) {
        CommunityPlaylistSection(
            section = section,
            mediaContext =
                HomeFeedMediaContext(
                    mediaMetadata = mediaMetadata,
                    isPlaying = isPlaying,
                    navController = navController,
                    playerConnection = playerConnection,
                    menuState = menuState,
                    scope = scope,
                    revealSeenState = revealSeenState,
                ),
            modifier = modifier,
        )
        return
    }

    val previewItems = remember(section.items) { section.items.take(8) }
    val isMostlySongs = previewItems.isNotEmpty() && previewItems.count { it is SongItem } > previewItems.size / 2
    val hasCollectionItems = previewItems.any { it is AlbumItem || it is PlaylistItem }
    val slot = sectionIndex % 3
    val sectionKey = section.endpoint?.browseId ?: section.title

    if (slot == 1 && isMostlySongs) {
        val songs = remember(section.items) { section.items.filterIsInstance<SongItem>() }
        HomeCompactRemoteSongList(
            songs = songs,
            mediaMetadata = mediaMetadata,
            isPlaying = isPlaying,
            navController = navController,
            playerConnection = playerConnection,
            menuState = menuState,
            modifier = modifier,
            revealSeenState = revealSeenState,
            revealKeyPrefix = "remote_songs_$sectionKey",
        )
        return
    }
    if (slot == 2 && hasCollectionItems) {
        HomeCompactYouTubeGrid(
            items = section.items,
            mediaMetadata = mediaMetadata,
            isPlaying = isPlaying,
            navController = navController,
            playerConnection = playerConnection,
            menuState = menuState,
            scope = scope,
            modifier = modifier,
            revealSeenState = revealSeenState,
            revealKeyPrefix = "remote_grid_$sectionKey",
        )
        return
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val cardWidth = HomeLayoutConfig.cardWidth(maxWidth)
        val artistSize = HomeLayoutConfig.artistSize(maxWidth)
        val horizontalInsets = YdsInsets.stableSystemBars.only(WindowInsetsSides.Horizontal).asPaddingValues()
        val layoutDirection = LocalLayoutDirection.current
        val startPadding = horizontalInsets.calculateStartPadding(layoutDirection) + HomeLayoutConfig.shelfHorizontalPadding
        val endPadding = horizontalInsets.calculateEndPadding(layoutDirection) + HomeLayoutConfig.shelfHorizontalPadding
        val listState = rememberLazyListState(
            prefetchStrategy = remember { LazyListPrefetchStrategy(nestedPrefetchItemCount = 4) },
        )

        LazyRow(
            state = listState,
            contentPadding = PaddingValues(start = startPadding, end = endPadding),
            horizontalArrangement = Arrangement.spacedBy(HomeLayoutConfig.shelfSpacing),
        ) {
            itemsIndexed(
                items = section.items,
                key = { index, item -> "${item.id}_$index" },
                contentType = { _, item -> item::class },
            ) { index, item ->
                YouTubeGridItemWrapper(
                    item = item,
                    mediaMetadata = mediaMetadata,
                    isPlaying = isPlaying,
                    navController = navController,
                    playerConnection = playerConnection,
                    menuState = menuState,
                    scope = scope,
                    visibleItems = section.items,
                    clickedIndex = index,
                    sectionTitle = section.title,
                    cardWidth = cardWidth,
                    artistSize = artistSize,
                    modifier = Modifier.revealOnAppear(
                        key = "remote_${section.endpoint?.browseId ?: section.title}_${item.id}_$index",
                        seenState = revealSeenState,
                        delayMillis = minOf(index, 4) * 60,
                    ),
                )
            }
        }
    }
}

internal fun resolveHomeSectionRoute(endpoint: BrowseEndpoint?): String? {
    val browseId = endpoint?.browseId ?: return null
    return if (browseId == "FEmusic_moods_and_genres") {
        Screens.MoodAndGenres.route
    } else {
        buildBrowseRoute(browseId, endpoint.params)
    }
}

@Composable
fun HomePageSectionTitle(
    section: HomePage.Section,
    navController: NavController,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalYumaDesignTokens.current
    val artistShape = rememberYumaArtistShape(tokens)
    val thumbnailShape = rememberYumaCardShape(
        tokens = tokens,
        radiusOverrideDp = (tokens.cornerRadiusDp * 0.75f).coerceAtMost(32f),
    )
    HomeSectionHeader(
        title = section.title,
        label = section.label,
        thumbnail =
            section.thumbnail?.let { thumbnailUrl ->
                {
                    val shape =
                        if (section.endpoint?.isArtistEndpoint == true) {
                            artistShape
                        } else {
                            thumbnailShape
                        }
                    val context = LocalContext.current
                    val thumbSizePx = with(LocalDensity.current) { ListThumbnailSize.roundToPx().coerceAtLeast(1) }
                    val imageRequest = remember(thumbnailUrl, thumbSizePx, context) {
                        ImageRequest.Builder(context)
                            .data(thumbnailUrl.resize(thumbSizePx, thumbSizePx))
                            .size(thumbSizePx, thumbSizePx)
                            .scale(Scale.FILL)
                            .crossfade(true)
                            .build()
                    }
                    val isArtistEndpoint = section.endpoint?.isArtistEndpoint == true
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .size(ListThumbnailSize)
                                .then(
                                    if (tokens.pixelCornersEnabled) {
                                        Modifier.yumaPixelClippedCover(
                                            cornerRadiusDp = if (isArtistEndpoint) {
                                                tokens.artistCornerRadiusDp
                                            } else {
                                                (tokens.cornerRadiusDp * 0.75f).coerceAtMost(32f)
                                            },
                                            tokens = tokens,
                                        )
                                    } else {
                                        Modifier.clip(shape)
                                    },
                                ),
                    )
                }
            },
        onClick =
            resolveHomeSectionRoute(section.endpoint)?.let { route ->
                { navController.navigate(route) }
            },
        modifier = modifier,
    )
}
