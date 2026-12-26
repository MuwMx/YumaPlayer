/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed as lazyRowItemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import re.muwmix.yuma.constants.ListItemHeight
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
import re.muwmix.yuma.ui.component.rememberRevealSeenState
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.menu.SongMenu
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaInPixelGroup
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.YdsInsets
import re.muwmix.yuma.ui.theme.yumaPixelGroupContainer
import re.muwmix.yuma.ui.theme.yumaSegmentPosition

@Composable
fun KeepListeningSection(
    keepListening: List<LocalItem>,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    scope: CoroutineScope,
    modifier: Modifier = Modifier,
    revealSeenState: RevealSeenState = rememberRevealSeenState(),
) {
    HomeCompactLocalList(
        items = keepListening,
        mediaMetadata = mediaMetadata,
        isPlaying = isPlaying,
        navController = navController,
        playerConnection = playerConnection,
        menuState = menuState,
        scope = scope,
        modifier = modifier,
        revealSeenState = revealSeenState,
        revealKeyPrefix = "keep_listening",
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ForgottenFavoritesSection(
    forgottenFavorites: List<Song>,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    horizontalLazyGridItemWidth: Dp,
    lazyGridState: LazyGridState,
    snapLayoutInfoProvider: SnapLayoutInfoProvider,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    modifier: Modifier = Modifier,
) {
    val rows = min(4, forgottenFavorites.size)
    val distinctForgottenFavorites = remember(forgottenFavorites) { forgottenFavorites.distinctBy { it.id } }
    val haptics = rememberYumaHaptics()
    val tokens = LocalYumaDesignTokens.current
    val colors = LocalYumaColors.current

    if (tokens.pixelCornersEnabled && rows > 0) {
        val pages = remember(distinctForgottenFavorites, rows) { distinctForgottenFavorites.chunked(rows) }
        val groupCornerDp = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f)
        val groupSurfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
        LazyRow(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = if (tokens.hardShadowEnabled) 4.dp else 0.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = modifier.fillMaxWidth(),
        ) {
            lazyRowItemsIndexed(
                items = pages,
                key = { pageIndex, page -> "forgotten_page_${page.firstOrNull()?.id ?: pageIndex}" },
                contentType = { _, _ -> "forgotten_favorite_page" },
            ) { _, pageSongs ->
                val count = pageSongs.size
                Column(
                    modifier = Modifier
                        .width(horizontalLazyGridItemWidth)
                        .yumaPixelGroupContainer(
                            backgroundColor = groupSurfaceColor,
                            borderColor = colors.glassBorder,
                            cornerRadiusDp = groupCornerDp,
                            tokens = tokens,
                        ),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    CompositionLocalProvider(
                        LocalYumaInPixelGroup provides true,
                        LocalYumaSurfaceColor provides groupSurfaceColor,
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
                                    haptics.longPress()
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
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .focusable(),
                            )
                        }
                    }
                }
            }
        }
        return
    }

    LazyHorizontalGrid(
        state = lazyGridState,
        rows = GridCells.Fixed(rows),
        flingBehavior = rememberSnapFlingBehavior(snapLayoutInfoProvider),
        contentPadding =
            YdsInsets.stableSystemBars
                .only(WindowInsetsSides.Horizontal)
                .asPaddingValues(),
        modifier =
            modifier
                .fillMaxWidth()
                .height(ListItemHeight * rows),
    ) {
        itemsIndexed(
            items = distinctForgottenFavorites,
            key = { index, song -> "${song.id}_$index" },
            contentType = { _, _ -> "forgotten_favorite_song" },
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
                    haptics.longPress()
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
                modifier =
                    Modifier
                        .width(horizontalLazyGridItemWidth)
                        .focusable(),
            )
        }
    }
}
