/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.home

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.navigation.NavController
import kotlinx.coroutines.CoroutineScope
import moe.rukamori.archivetune.constants.GridThumbnailHeight
import moe.rukamori.archivetune.db.entities.Album
import moe.rukamori.archivetune.db.entities.Artist
import moe.rukamori.archivetune.db.entities.LocalItem
import moe.rukamori.archivetune.db.entities.Playlist
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.extensions.togglePlayPause
import moe.rukamori.archivetune.innertube.models.AlbumItem
import moe.rukamori.archivetune.innertube.models.ArtistItem
import moe.rukamori.archivetune.innertube.models.PlaylistItem
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.WatchEndpoint
import moe.rukamori.archivetune.innertube.models.YTItem
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.models.toMediaMetadata
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.queues.YouTubeQueue
import moe.rukamori.archivetune.ui.component.AlbumGridItem
import moe.rukamori.archivetune.ui.component.ArtistGridItem
import moe.rukamori.archivetune.ui.component.MenuState
import moe.rukamori.archivetune.ui.component.SongGridItem
import moe.rukamori.archivetune.ui.component.YouTubeGridItem
import moe.rukamori.archivetune.ui.haptics.rememberYumaHaptics
import moe.rukamori.archivetune.ui.menu.AlbumMenu
import moe.rukamori.archivetune.ui.menu.ArtistMenu
import moe.rukamori.archivetune.ui.menu.SongMenu
import moe.rukamori.archivetune.ui.menu.YouTubeAlbumMenu
import moe.rukamori.archivetune.ui.menu.YouTubeArtistMenu
import moe.rukamori.archivetune.ui.menu.YouTubePlaylistMenu
import moe.rukamori.archivetune.ui.menu.YouTubeSongMenu
import moe.rukamori.archivetune.ui.navigation.containerTransformSource
import moe.rukamori.archivetune.ui.theme.yumaClickable

@Composable
internal fun YouTubeGridItemWrapper(
    item: YTItem,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    scope: CoroutineScope,
    modifier: Modifier = Modifier,
    visibleItems: List<YTItem>? = null,
    clickedIndex: Int = -1,
    sectionTitle: String? = null,
    cardWidth: Dp = GridThumbnailHeight,
    artistSize: Dp = GridThumbnailHeight,
) {
    val haptics = rememberYumaHaptics()
    val thumbnailHeight =
        when (item) {
            is ArtistItem -> artistSize
            else -> cardWidth
        }

    val currentMetadata = mediaMetadata()
    YouTubeGridItem(
        item = item,
        isActive = item.id in listOf(currentMetadata?.album?.id, currentMetadata?.id),
        isPlaying = isPlaying(),
        coroutineScope = scope,
        thumbnailRatio = 1f,
        thumbnailHeight = thumbnailHeight,
        modifier =
            modifier
                .containerTransformSource(
                    key =
                        when (item) {
                            is AlbumItem -> "album-${item.id}"
                            is ArtistItem -> "artist-${item.id}"
                            is PlaylistItem -> "playlist-${item.id}"
                            else -> null
                        },
                    coverUrl = item.thumbnail,
                )
                .focusable()
                .yumaClickable(
                    pressedScale = 0.96f,
                    onLongClick = {
                        haptics.longPress()
                        menuState.show {
                            when (item) {
                                is SongItem -> {
                                    YouTubeSongMenu(
                                        song = item,
                                        navController = navController,
                                        onDismiss = menuState::dismiss,
                                    )
                                }

                                is AlbumItem -> {
                                    YouTubeAlbumMenu(
                                        albumItem = item,
                                        navController = navController,
                                        onDismiss = menuState::dismiss,
                                    )
                                }

                                is ArtistItem -> {
                                    YouTubeArtistMenu(
                                        artist = item,
                                        onDismiss = menuState::dismiss,
                                    )
                                }

                                is PlaylistItem -> {
                                    YouTubePlaylistMenu(
                                        playlist = item,
                                        coroutineScope = scope,
                                        onDismiss = menuState::dismiss,
                                    )
                                }
                            }
                        }
                    },
                    onClick = {
                        when (item) {
                            is SongItem -> {
                                playerConnection.playQueue(
                                    YouTubeQueue(
                                        item.endpoint ?: WatchEndpoint(videoId = item.id),
                                        item.toMediaMetadata(),
                                    ),
                                )
                            }

                            is AlbumItem -> {
                                navController.navigate("album/${item.id}")
                            }

                            is ArtistItem -> {
                                navController.navigate("artist/${item.id}")
                            }

                            is PlaylistItem -> {
                                navController.navigate("online_playlist/${item.id}")
                            }
                        }
                    },
                ),
    )
}

@Composable
internal fun LocalGridItem(
    item: LocalItem,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    scope: CoroutineScope,
    modifier: Modifier = Modifier,
    cardWidth: Dp = GridThumbnailHeight,
    artistSize: Dp = GridThumbnailHeight,
) {
    val haptics = rememberYumaHaptics()
    when (item) {
        is Song -> {
            SongGridItem(
                song = item,
                thumbnailHeight = cardWidth,
                modifier =
                    modifier
                        .fillMaxWidth()
                        .focusable()
                        .yumaClickable(
                            pressedScale = 0.96f,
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
                            onClick = {
                                if (item.id == mediaMetadata()?.id) {
                                    playerConnection.player.togglePlayPause()
                                } else {
                                    playerConnection.playQueue(YouTubeQueue.radio(item.toMediaMetadata()))
                                }
                            },
                        ),
                isActive = item.id == mediaMetadata()?.id,
                isPlaying = isPlaying(),
            )
        }

        is Album -> {
            AlbumGridItem(
                album = item,
                isActive = item.id == mediaMetadata()?.album?.id,
                isPlaying = isPlaying(),
                coroutineScope = scope,
                thumbnailHeight = cardWidth,
                modifier =
                    modifier
                        .fillMaxWidth()
                        .containerTransformSource(
                            key = "album-${item.id}",
                            coverUrl = item.album.thumbnailUrl,
                        )
                        .focusable()
                        .yumaClickable(
                            pressedScale = 0.96f,
                            onLongClick = {
                                haptics.longPress()
                                menuState.show {
                                    AlbumMenu(
                                        originalAlbum = item,
                                        navController = navController,
                                        onDismiss = menuState::dismiss,
                                    )
                                }
                            },
                            onClick = { navController.navigate("album/${item.id}") },
                        ),
            )
        }

        is Artist -> {
            ArtistGridItem(
                artist = item,
                thumbnailHeight = artistSize,
                modifier =
                    modifier
                        .fillMaxWidth()
                        .containerTransformSource(
                            key = "artist-${item.id}",
                            coverUrl = item.artist.thumbnailUrl,
                        )
                        .focusable()
                        .yumaClickable(
                            pressedScale = 0.96f,
                            onLongClick = {
                                haptics.longPress()
                                menuState.show {
                                    ArtistMenu(
                                        originalArtist = item,
                                        coroutineScope = scope,
                                        onDismiss = menuState::dismiss,
                                    )
                                }
                            },
                            onClick = { navController.navigate("artist/${item.id}") },
                        ),
            )
        }

        is Playlist -> { /* Not displayed */ }
    }
}
