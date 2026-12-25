/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.CoroutineScope
import re.muwmix.yuma.constants.HomeShelfThumbnailCornerRadius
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
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.component.RevealSeenState
import re.muwmix.yuma.ui.component.YouTubeGridItem
import re.muwmix.yuma.ui.component.revealOnAppear
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.menu.YouTubeAlbumMenu
import re.muwmix.yuma.ui.menu.YouTubeArtistMenu
import re.muwmix.yuma.ui.menu.YouTubePlaylistMenu
import re.muwmix.yuma.ui.menu.YouTubeSongMenu
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow

private const val COMPACT_GRID_PAGE_SIZE = 4

@Composable
fun HomeCompactYouTubeGrid(
    items: List<YTItem>,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    scope: CoroutineScope,
    modifier: Modifier = Modifier,
    revealSeenState: RevealSeenState? = null,
    revealKeyPrefix: String = "compact_grid",
) {
    val pages = remember(items) { items.chunked(COMPACT_GRID_PAGE_SIZE) }
    if (pages.isEmpty()) return

    if (pages.size == 1) {
        HomeCompactYouTubeGridPage(
            pageItems = pages.first(),
            pageIndex = 0,
            mediaMetadata = mediaMetadata,
            isPlaying = isPlaying,
            navController = navController,
            playerConnection = playerConnection,
            menuState = menuState,
            scope = scope,
            revealSeenState = revealSeenState,
            revealKeyPrefix = revealKeyPrefix,
            modifier =
                modifier
                    .fillMaxWidth()
                    .padding(horizontal = HomeLayoutConfig.shelfHorizontalPadding),
        )
        return
    }

    val tokens = LocalYumaDesignTokens.current
    val pagerState = rememberPagerState(pageCount = { pages.size })
    HorizontalPager(
        state = pagerState,
        contentPadding = PaddingValues(start = tokens.sectionSpacingDp.dp, end = 36.dp),
        pageSpacing = tokens.cardSpacingDp.dp,
        verticalAlignment = Alignment.Top,
        modifier = modifier.fillMaxWidth(),
    ) { pageIndex ->
        HomeCompactYouTubeGridPage(
            pageItems = pages[pageIndex],
            pageIndex = pageIndex,
            mediaMetadata = mediaMetadata,
            isPlaying = isPlaying,
            navController = navController,
            playerConnection = playerConnection,
            menuState = menuState,
            scope = scope,
            revealSeenState = revealSeenState,
            revealKeyPrefix = revealKeyPrefix,
        )
    }
}

@Composable
private fun HomeCompactYouTubeGridPage(
    pageItems: List<YTItem>,
    pageIndex: Int,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    scope: CoroutineScope,
    revealSeenState: RevealSeenState?,
    revealKeyPrefix: String,
    modifier: Modifier = Modifier,
) {
    val rows = pageItems.chunked(2)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentGap),
    ) {
        rows.forEachIndexed { rowIndex, rowItems ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentGap),
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            ) {
                rowItems.forEachIndexed { columnIndex, item ->
                    val itemIndex = pageIndex * COMPACT_GRID_PAGE_SIZE + rowIndex * 2 + columnIndex
                    HomeCompactYouTubeGridCard(
                        item = item,
                        mediaMetadata = mediaMetadata,
                        isPlaying = isPlaying,
                        navController = navController,
                        playerConnection = playerConnection,
                        menuState = menuState,
                        scope = scope,
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .then(
                                    if (revealSeenState != null) {
                                        Modifier.revealOnAppear(
                                            key = "${revealKeyPrefix}_${item.id}_$itemIndex",
                                            seenState = revealSeenState,
                                            delayMillis = minOf(itemIndex, 4) * 60,
                                        )
                                    } else {
                                        Modifier
                                    },
                                ),
                    )
                }
                if (rowItems.size < 2) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HomeCompactYouTubeGridCard(
    item: YTItem,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    scope: CoroutineScope,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val haptics = rememberYumaHaptics()
    val shape = rememberYumaCardShape(
        tokens = tokens,
        radiusOverrideDp = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f),
    )
    val currentMetadata = mediaMetadata()

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .yumaClickable(
                    pressedScale = 0.96f,
                    onLongClick = {
                        haptics.longPress()
                        menuState.show {
                            when (item) {
                                is SongItem ->
                                    YouTubeSongMenu(
                                        song = item,
                                        navController = navController,
                                        onDismiss = menuState::dismiss,
                                    )
                                is AlbumItem ->
                                    YouTubeAlbumMenu(
                                        albumItem = item,
                                        navController = navController,
                                        onDismiss = menuState::dismiss,
                                    )
                                is ArtistItem ->
                                    YouTubeArtistMenu(
                                        artist = item,
                                        onDismiss = menuState::dismiss,
                                    )
                                is PlaylistItem ->
                                    YouTubePlaylistMenu(
                                        playlist = item,
                                        coroutineScope = scope,
                                        onDismiss = menuState::dismiss,
                                    )
                            }
                        }
                    },
                    onClick = {
                        when (item) {
                            is SongItem ->
                                playerConnection.playQueue(
                                    YouTubeQueue(
                                        item.endpoint ?: WatchEndpoint(videoId = item.id),
                                        item.toMediaMetadata(),
                                    ),
                                )
                            is AlbumItem -> navController.navigate("album/${item.id}")
                            is ArtistItem -> navController.navigate("artist/${item.id}")
                            is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
                        }
                    },
                )
                .yumaHardShadow(
                    shape = shape,
                    enabled = tokens.hardShadowEnabled,
                )
                .yumaGlassCard(
                    shape = shape,
                    backgroundColor = colors.glassBackground,
                    borderColor = colors.glassBorder,
                    strokeWidth = (tokens.borderWidthDp * 0.7f).dp,
                )
                .clip(shape)
                .padding(SettingsDimensions.SpaceS),
    ) {
        YouTubeGridItem(
            item = item,
            isActive = item.id in listOf(currentMetadata?.album?.id, currentMetadata?.id),
            isPlaying = isPlaying(),
            coroutineScope = scope,
            thumbnailRatio = 1f,
            thumbnailCornerRadius = HomeShelfThumbnailCornerRadius,
            thumbnailModifier =
                Modifier.containerTransformSource(
                    key =
                        when (item) {
                            is AlbumItem -> "album-${item.id}"
                            is ArtistItem -> "artist-${item.id}"
                            is PlaylistItem -> "playlist-${item.id}"
                            else -> null
                        },
                    cornerRadius = HomeShelfThumbnailCornerRadius,
                    coverUrl = item.thumbnail,
                    isCircle = item is ArtistItem,
                ),
            fillMaxWidth = true,
        )
    }
}
