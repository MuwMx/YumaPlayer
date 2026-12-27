/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed as lazyRowItemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.ListItemHeight
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.extensions.togglePlayPause
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.playback.queues.ListQueue
import re.muwmix.yuma.playback.queues.YouTubeQueue
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.component.YumaTrackRow
import re.muwmix.yuma.ui.component.YumaTrackRowStyle
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.menu.SongMenu
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaSegmentPosition
import re.muwmix.yuma.ui.utils.SnapLayoutInfoProvider as buildSnapLayoutInfoProvider

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun QuickPicksListContent(
    distinctQuickPicks: List<Song>,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
) {
    val haptics = rememberYumaHaptics()
    val tokens = LocalYumaDesignTokens.current

    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
    ) {
        val widthFactor = if (maxWidth * 0.475f >= 320.dp) 0.475f else 0.9f
        val itemWidth = maxWidth * widthFactor
        if (tokens.pixelCornersEnabled) {
            val pages = remember(distinctQuickPicks) { distinctQuickPicks.chunked(4) }
            val listState = rememberLazyListState()
            LazyRow(
                state = listState,
                flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                lazyRowItemsIndexed(
                    items = pages,
                    key = { pageIndex, page -> "quick_pick_page_${page.firstOrNull()?.id ?: pageIndex}" },
                    contentType = { _, _ -> "quick_pick_page" },
                ) { _, pageSongs ->
                    val count = pageSongs.size
                    Column(
                        modifier = Modifier.width(itemWidth),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        pageSongs.forEachIndexed { index, song ->
                            val currentMetadata = mediaMetadata()
                            YumaTrackRow(
                                song = song,
                                onClick = {
                                    if (song.id == mediaMetadata()?.id) {
                                        playerConnection.player.togglePlayPause()
                                    } else {
                                        playerConnection.playQueue(
                                            if (song.song.isLocal) {
                                                ListQueue(items = listOf(song.toMediaItem()))
                                            } else {
                                                YouTubeQueue.radio(song.toMediaMetadata())
                                            },
                                        )
                                    }
                                },
                                onLongClick = {
                                    haptics.longPress()
                                    menuState.show {
                                        SongMenu(
                                            originalSong = song,
                                            navController = navController,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                },
                                onMenuClick = {
                                    menuState.show {
                                        SongMenu(
                                            originalSong = song,
                                            navController = navController,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                },
                                style = YumaTrackRowStyle.Segmented,
                                segmentPosition = yumaSegmentPosition(index, count),
                                segmentIndex = index,
                                segmentCount = count,
                                showInLibraryIcon = true,
                                isActive = song.id == currentMetadata?.id,
                                isPlaying = isPlaying(),
                                isSwipeable = false,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
            return@BoxWithConstraints
        }
        val lazyGridState = rememberLazyGridState()
        val snapLayoutInfoProvider =
            remember(lazyGridState, widthFactor) {
                buildSnapLayoutInfoProvider(
                    lazyGridState = lazyGridState,
                    positionInLayout = { layoutSize, itemSize ->
                        layoutSize * widthFactor / 2f - itemSize / 2f
                    },
                )
            }
        LazyHorizontalGrid(
            state = lazyGridState,
            rows = GridCells.Fixed(4),
            flingBehavior = rememberSnapFlingBehavior(snapLayoutInfoProvider),
            contentPadding =
                WindowInsets.systemBars
                    .only(WindowInsetsSides.Horizontal)
                    .asPaddingValues(),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(ListItemHeight * 4),
        ) {
            itemsIndexed(
                items = distinctQuickPicks,
                key = { index, song -> "${song.id}_$index" },
                contentType = { _, _ -> "quick_pick_song" },
            ) { index, song ->
                val currentMetadata = mediaMetadata()
                YumaTrackRow(
                    song = song,
                    onClick = {
                        if (song.id == mediaMetadata()?.id) {
                            playerConnection.player.togglePlayPause()
                        } else {
                            playerConnection.playQueue(
                                if (song.song.isLocal) {
                                    ListQueue(items = listOf(song.toMediaItem()))
                                } else {
                                    YouTubeQueue.radio(song.toMediaMetadata())
                                },
                            )
                        }
                    },
                    onLongClick = {
                        haptics.longPress()
                        menuState.show {
                            SongMenu(
                                originalSong = song,
                                navController = navController,
                                onDismiss = menuState::dismiss,
                            )
                        }
                    },
                    onMenuClick = {
                        menuState.show {
                            SongMenu(
                                originalSong = song,
                                navController = navController,
                                onDismiss = menuState::dismiss,
                            )
                        }
                    },
                    showInLibraryIcon = true,
                    isActive = song.id == currentMetadata?.id,
                    isPlaying = isPlaying(),
                    isSwipeable = false,
                    modifier = Modifier.width(itemWidth),
                )
            }
        }
    }
}
