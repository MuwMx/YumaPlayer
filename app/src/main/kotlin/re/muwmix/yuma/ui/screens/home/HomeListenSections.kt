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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.width
import re.muwmix.yuma.ui.theme.YdsInsets
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.navigation.NavController
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import re.muwmix.yuma.constants.ListItemHeight
import re.muwmix.yuma.db.entities.Album
import re.muwmix.yuma.db.entities.Artist
import re.muwmix.yuma.db.entities.LocalItem
import re.muwmix.yuma.db.entities.Playlist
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
import re.muwmix.yuma.ui.component.rememberRevealSeenState
import re.muwmix.yuma.ui.component.revealOnAppear
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.menu.SongMenu

@OptIn(ExperimentalFoundationApi::class)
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
                items = keepListening,
                key = { _, item ->
                    when (item) {
                        is Song -> "song_${item.id}"
                        is Album -> "album_${item.id}"
                        is Artist -> "artist_${item.id}"
                        is Playlist -> "playlist_${item.id}"
                    }
                },
                contentType = { _, item -> item::class },
            ) { index, item ->
                val itemKey = when (item) {
                    is Song -> "song_${item.id}"
                    is Album -> "album_${item.id}"
                    is Artist -> "artist_${item.id}"
                    is Playlist -> "playlist_${item.id}"
                }
                LocalGridItem(
                    item = item,
                    mediaMetadata = mediaMetadata,
                    isPlaying = isPlaying,
                    navController = navController,
                    playerConnection = playerConnection,
                    menuState = menuState,
                    scope = scope,
                    cardWidth = cardWidth,
                    artistSize = artistSize,
                    modifier = Modifier.revealOnAppear(
                        key = "keep_listening_${itemKey}_$index",
                        seenState = revealSeenState,
                        delayMillis = minOf(index, 4) * 60,
                    ),
                )
            }
        }
    }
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
