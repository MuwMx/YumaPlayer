/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.home

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.CoroutineScope
import re.muwmix.yuma.constants.GridThumbnailHeight
import re.muwmix.yuma.constants.HomeShelfThumbnailCornerRadius
import re.muwmix.yuma.db.entities.Album
import re.muwmix.yuma.db.entities.Artist
import re.muwmix.yuma.db.entities.LocalItem
import re.muwmix.yuma.db.entities.Playlist
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.extensions.togglePlayPause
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
import re.muwmix.yuma.ui.component.AlbumGridItem
import re.muwmix.yuma.ui.component.ArtistGridItem
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.component.SongGridItem
import re.muwmix.yuma.ui.component.YouTubeGridItem
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.menu.AlbumMenu
import re.muwmix.yuma.ui.menu.ArtistMenu
import re.muwmix.yuma.ui.menu.SongMenu
import re.muwmix.yuma.ui.menu.YouTubeAlbumMenu
import re.muwmix.yuma.ui.menu.YouTubeArtistMenu
import re.muwmix.yuma.ui.menu.YouTubePlaylistMenu
import re.muwmix.yuma.ui.menu.YouTubeSongMenu
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard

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
    val tokens = LocalYumaDesignTokens.current
    val outerCardShape = rememberYumaCardShape(tokens = tokens)
    val pixelCardBg = MaterialTheme.colorScheme.surfaceContainerLow
    val thumbnailHeight =
        when (item) {
            is ArtistItem -> artistSize
            else -> cardWidth
        }

    val currentMetadata = mediaMetadata()
    val gridItemContent: @Composable () -> Unit = {
        YouTubeGridItem(
            item = item,
            isActive = item.id in listOf(currentMetadata?.album?.id, currentMetadata?.id),
            isPlaying = isPlaying(),
            coroutineScope = scope,
            thumbnailRatio = 1f,
            thumbnailHeight = thumbnailHeight,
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
                    isCircle = item is ArtistItem && !tokens.pixelCornersEnabled,
                ),
            modifier =
                modifier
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
                    )
                    .then(
                        if (tokens.pixelCornersEnabled) {
                            Modifier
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
            gridItemContent()
        }
    } else {
        gridItemContent()
    }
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
                thumbnailCornerRadius = HomeShelfThumbnailCornerRadius,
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
                thumbnailCornerRadius = HomeShelfThumbnailCornerRadius,
                thumbnailModifier =
                    Modifier.containerTransformSource(
                        key = "album-${item.id}",
                        cornerRadius = HomeShelfThumbnailCornerRadius,
                        coverUrl = item.album.thumbnailUrl,
                    ),
                modifier =
                    modifier
                        .fillMaxWidth()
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
                thumbnailModifier =
                    Modifier.containerTransformSource(
                        key = "artist-${item.id}",
                        coverUrl = item.artist.thumbnailUrl,
                        isCircle = true,
                    ),
                modifier =
                    modifier
                        .fillMaxWidth()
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
