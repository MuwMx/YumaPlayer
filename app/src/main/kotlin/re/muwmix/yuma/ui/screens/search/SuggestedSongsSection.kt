/*
 * ArchiveTune (2026)
 * Â© Rukamori â€” github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package re.muwmix.yuma.ui.screens.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import re.muwmix.yuma.R
import re.muwmix.yuma.extensions.togglePlayPause
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.innertube.models.ArtistItem
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.playback.queues.YouTubeQueue
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.NavigationTitle
import re.muwmix.yuma.ui.component.RevealSeenState
import re.muwmix.yuma.ui.component.YouTubeGridItem
import re.muwmix.yuma.ui.component.YumaTrackRow
import re.muwmix.yuma.ui.component.YumaTrackRowStyle
import re.muwmix.yuma.ui.component.rememberRevealSeenState
import re.muwmix.yuma.ui.component.revealOnAppear
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.ui.menu.YouTubeAlbumMenu
import re.muwmix.yuma.ui.menu.YouTubeArtistMenu
import re.muwmix.yuma.ui.menu.YouTubeSongMenu
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.screens.home.HomeLayoutConfig
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.yumaCombinedClickable
import re.muwmix.yuma.ui.theme.yumaSegmentPosition
import re.muwmix.yuma.utils.joinByBullet

@Composable
internal fun SuggestedSongsSection(
    songs: List<SongItem>,
    navController: NavController,
    modifier: Modifier = Modifier,
) {
    if (songs.isEmpty()) return

    val playerConnection = LocalPlayerConnection.current ?: return
    val menuState = LocalMenuState.current
    val haptics = rememberYumaHaptics()
    val isPlaying by playerConnection.isPlaying.collectAsStateWithLifecycle()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()

    val sectionTitle = stringResource(R.string.search_suggested_songs)
    SectionContainer(
        title = sectionTitle,
        modifier = modifier,
    ) {
        val visibleSongs = remember(songs) { songs.take(6) }

        Column(
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentGap),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = SuggestedSongGroupHorizontalPadding,
                        vertical = SuggestedSongGroupVerticalPadding,
                    ),
        ) {
            visibleSongs.forEachIndexed { index, song ->
                val openSongMenu = {
                    menuState.show {
                        YouTubeSongMenu(
                            song = song,
                            navController = navController,
                            onDismiss = menuState::dismiss,
                        )
                    }
                }
                val segmentPosition =
                    remember(index, visibleSongs.size) {
                        yumaSegmentPosition(index, visibleSongs.size)
                    }
                YumaTrackRow(
                    title = song.title,
                    subtitle = joinByBullet(song.artists.joinToString { it.name }, song.viewCountText),
                    thumbnailUrl = song.thumbnail,
                    durationMs = (song.duration ?: 0) * 1000L,
                    isExplicit = song.explicit,
                    onClick = {
                        if (song.id == mediaMetadata?.id) {
                            playerConnection.player.togglePlayPause()
                        } else {
                            playerConnection.playQueue(YouTubeQueue.radio(song.toMediaMetadata()))
                        }
                    },
                    onLongClick = {
                        haptics.longPress()
                        openSongMenu()
                    },
                    onMenuClick = openSongMenu,
                    isActive = song.id == mediaMetadata?.id,
                    isPlaying = isPlaying,
                    style = YumaTrackRowStyle.Segmented,
                    segmentPosition = segmentPosition,
                    segmentIndex = index,
                    segmentCount = visibleSongs.size,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
@Composable
internal fun TrendingAlbumsSection(
    albums: List<AlbumItem>,
    navController: NavController,
    modifier: Modifier = Modifier,
    revealSeenState: RevealSeenState = rememberRevealSeenState(),
) {
    if (albums.isEmpty()) return

    val playerConnection = LocalPlayerConnection.current ?: return
    val menuState = LocalMenuState.current
    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    val isPlaying by playerConnection.isPlaying.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()

    NavigationTitle(
        title = stringResource(R.string.top_albums),
        modifier = modifier,
    )
    BoxWithConstraints {
        val cardWidth = HomeLayoutConfig.cardWidth(maxWidth)

        LazyRow(
            contentPadding = PaddingValues(horizontal = HomeLayoutConfig.shelfHorizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(HomeLayoutConfig.shelfSpacing),
        ) {
            itemsIndexed(
                items = albums,
                key = { _, album -> album.id },
                contentType = { _, _ -> "trending_album" },
            ) { index, album ->
                YouTubeGridItem(
                    item = album,
                    isActive = mediaMetadata?.album?.id == album.id,
                    isPlaying = isPlaying,
                    fillMaxWidth = false,
                    thumbnailRatio = 1f,
                    thumbnailHeight = cardWidth,
                    coroutineScope = coroutineScope,
                    modifier =
                        Modifier
                            .revealOnAppear(
                                key = "search_trending_album_${album.id}_$index",
                                seenState = revealSeenState,
                                delayMillis = minOf(index, 4) * 60,
                            )
                            .containerTransformSource(
                                key = "album-${album.id}",
                                coverUrl = album.thumbnail,
                            )
                            .yumaCombinedClickable(
                                onClick = {
                                    navController.navigate("album/${album.id}")
                                },
                                onLongClick = {
                                    menuState.show {
                                        YouTubeAlbumMenu(
                                            albumItem = album,
                                            navController = navController,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                },
                            ).animateItem(),
                )
            }
        }
    }
}

@Composable
internal fun SuggestedArtistsSection(
    artists: List<ArtistItem>,
    navController: NavController,
    modifier: Modifier = Modifier,
    revealSeenState: RevealSeenState = rememberRevealSeenState(),
) {
    if (artists.isEmpty()) return

    val menuState = LocalMenuState.current

    NavigationTitle(
        title = stringResource(R.string.stats_unique_artists),
        modifier = modifier,
    )
    BoxWithConstraints {
        val artistSize = HomeLayoutConfig.artistSize(maxWidth)

        LazyRow(
            contentPadding = PaddingValues(horizontal = HomeLayoutConfig.shelfHorizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(HomeLayoutConfig.shelfSpacing),
        ) {
            itemsIndexed(
                items = artists,
                key = { _, artist -> artist.id },
                contentType = { _, _ -> "trending_artist" },
            ) { index, artist ->
                YouTubeGridItem(
                    item = artist,
                    fillMaxWidth = false,
                    thumbnailRatio = 1f,
                    thumbnailHeight = artistSize,
                    modifier =
                        Modifier
                            .revealOnAppear(
                                key = "search_suggested_artist_${artist.id}_$index",
                                seenState = revealSeenState,
                                delayMillis = minOf(index, 4) * 60,
                            )
                            .yumaCombinedClickable(
                                onClick = {
                                    navController.navigate("artist/${artist.id}")
                                },
                                onLongClick = {
                                    menuState.show {
                                        YouTubeArtistMenu(
                                            artist = artist,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                },
                            ).animateItem(),
                )
            }
        }
    }
}
@Composable
private fun SectionContainer(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    NavigationTitle(
        title = title,
        modifier = modifier,
    )
    content()
}
