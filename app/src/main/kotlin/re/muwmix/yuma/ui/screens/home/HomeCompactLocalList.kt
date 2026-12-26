/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.CoroutineScope
import re.muwmix.yuma.db.entities.LocalItem
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.extensions.togglePlayPause
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.playback.queues.ListQueue
import re.muwmix.yuma.playback.queues.YouTubeQueue
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.component.RevealSeenState
import re.muwmix.yuma.ui.component.YumaTrackRow
import re.muwmix.yuma.ui.component.YumaTrackRowStyle
import re.muwmix.yuma.ui.component.revealOnAppear
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.menu.SongMenu
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaInPixelGroup
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.yumaPixelGroupContainer
import re.muwmix.yuma.ui.theme.yumaSegmentPosition

private const val HOME_COMPACT_PAGE_SIZE = 4

@Composable
fun HomeCompactLocalList(
    items: List<LocalItem>,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    scope: CoroutineScope,
    modifier: Modifier = Modifier,
    revealSeenState: RevealSeenState? = null,
    revealKeyPrefix: String = "compact_local",
) {
    val pages = remember(items) { items.chunked(HOME_COMPACT_PAGE_SIZE) }
    if (pages.isEmpty()) return

    if (pages.size == 1) {
        HomeCompactLocalPage(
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

    val pagerState = rememberPagerState(pageCount = { pages.size })
    HorizontalPager(
        state = pagerState,
        contentPadding = PaddingValues(start = 16.dp, end = 40.dp),
        pageSpacing = 12.dp,
        verticalAlignment = Alignment.Top,
        modifier = modifier.fillMaxWidth(),
    ) { pageIndex ->
        HomeCompactLocalPage(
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
private fun HomeCompactLocalPage(
    pageItems: List<LocalItem>,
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
    val count = pageItems.size
    val haptics = rememberYumaHaptics()
    val tokens = LocalYumaDesignTokens.current
    val colors = LocalYumaColors.current
    val groupCornerDp = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f)

    val groupSurfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
    val parentSurfaceColor = LocalYumaSurfaceColor.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                bottom = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 4.dp else 0.dp,
                end = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp,
            )
            .yumaPixelGroupContainer(
                backgroundColor = groupSurfaceColor,
                borderColor = colors.glassBorder,
                cornerRadiusDp = groupCornerDp,
                tokens = tokens,
            ),
        verticalArrangement = Arrangement.spacedBy(if (tokens.pixelCornersEnabled) 0.dp else SettingsDimensions.SegmentGap),
    ) {
        CompositionLocalProvider(
            LocalYumaInPixelGroup provides tokens.pixelCornersEnabled,
            LocalYumaSurfaceColor provides if (tokens.pixelCornersEnabled) groupSurfaceColor else parentSurfaceColor,
        ) {
        pageItems.forEachIndexed { index, item ->
            val globalIndex = pageIndex * HOME_COMPACT_PAGE_SIZE + index
            val position = yumaSegmentPosition(index, count)
            val itemModifier =
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (revealSeenState != null) {
                            Modifier.revealOnAppear(
                                key = "${revealKeyPrefix}_${item.id}_$globalIndex",
                                seenState = revealSeenState,
                                delayMillis = minOf(index, 4) * 60,
                            )
                        } else {
                            Modifier
                        },
                    )

            when (item) {
                is Song -> {
                    YumaTrackRow(
                        song = item,
                        onClick = {
                            if (item.id == mediaMetadata()?.id) {
                                playerConnection.player.togglePlayPause()
                            } else {
                                playerConnection.playQueue(
                                    if (item.song.isLocal) {
                                        ListQueue(items = listOf(item.toMediaItem()))
                                    } else {
                                        YouTubeQueue.radio(item.toMediaMetadata())
                                    },
                                )
                            }
                        },
                        onLongClick = {
                            haptics.longPress()
                            menuState.show {
                                SongMenu(
                                    originalSong = item,
                                    navController = navController,
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        },
                        onMenuClick = {
                            haptics.longPress()
                            menuState.show {
                                SongMenu(
                                    originalSong = item,
                                    navController = navController,
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        },
                        style = YumaTrackRowStyle.Segmented,
                        segmentPosition = position,
                        segmentIndex = index,
                        segmentCount = count,
                        showInLibraryIcon = true,
                        isActive = item.id == mediaMetadata()?.id,
                        isPlaying = isPlaying(),
                        isSwipeable = false,
                        modifier = itemModifier,
                    )
                }

                else -> {
                    HomeCompactLocalItemRow(
                        item = item,
                        index = index,
                        count = count,
                        position = position,
                        mediaMetadata = mediaMetadata,
                        isPlaying = isPlaying,
                        navController = navController,
                        menuState = menuState,
                        scope = scope,
                        modifier = itemModifier,
                    )
                }
            }
        }
        }
    }
}
