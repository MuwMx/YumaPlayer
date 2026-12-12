/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.artist

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.CoroutineScope
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.CONTENT_TYPE_ALBUM
import re.muwmix.yuma.constants.CONTENT_TYPE_ARTIST
import re.muwmix.yuma.constants.CONTENT_TYPE_PLAYLIST
import re.muwmix.yuma.constants.CONTENT_TYPE_SONG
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
import re.muwmix.yuma.ui.component.YumaBackButton
import re.muwmix.yuma.ui.menu.YouTubeAlbumMenu
import re.muwmix.yuma.ui.menu.YouTubeArtistMenu
import re.muwmix.yuma.ui.menu.YouTubePlaylistMenu
import re.muwmix.yuma.ui.menu.YouTubeSongMenu
import re.muwmix.yuma.ui.utils.backToMain

@Composable
fun TopAppBarBackButton(
    navController: NavController,
    modifier: Modifier = Modifier,
) {
    YumaBackButton(
        onClick = navController::navigateUp,
        onLongClick = navController::backToMain,
        modifier = modifier.padding(start = 8.dp),
    )
}

@Composable
fun ArtistBackButton(
    navController: NavController,
    modifier: Modifier = Modifier,
) = TopAppBarBackButton(navController = navController, modifier = modifier)

val YTItem.contentKey: String
    get() {
        val type =
            when (this) {
                is SongItem -> "song"
                is AlbumItem -> "album"
                is ArtistItem -> "artist"
                is PlaylistItem -> "playlist"
            }
        return "${type}_$id"
    }

val YTItem.contentType: Int
    get() =
        when (this) {
            is SongItem -> CONTENT_TYPE_SONG
            is AlbumItem -> CONTENT_TYPE_ALBUM
            is ArtistItem -> CONTENT_TYPE_ARTIST
            is PlaylistItem -> CONTENT_TYPE_PLAYLIST
        }

fun YTItem.isActive(mediaMetadata: MediaMetadata?): Boolean =
    when (this) {
        is SongItem -> mediaMetadata?.id == id
        is AlbumItem -> mediaMetadata?.album?.id == id
        else -> false
    }

fun isYTItemActive(
    item: YTItem,
    mediaMetadata: MediaMetadata?,
): Boolean = item.isActive(mediaMetadata)

@Composable
fun YTItemMenu(
    item: YTItem,
    navController: NavController,
    coroutineScope: CoroutineScope,
    onDismiss: () -> Unit,
) {
    when (item) {
        is SongItem -> {
            YouTubeSongMenu(
                song = item,
                navController = navController,
                onDismiss = onDismiss,
            )
        }

        is AlbumItem -> {
            YouTubeAlbumMenu(
                albumItem = item,
                navController = navController,
                onDismiss = onDismiss,
            )
        }

        is ArtistItem -> {
            YouTubeArtistMenu(
                artist = item,
                onDismiss = onDismiss,
            )
        }

        is PlaylistItem -> {
            YouTubePlaylistMenu(
                playlist = item,
                coroutineScope = coroutineScope,
                onDismiss = onDismiss,
            )
        }
    }
}

fun showYTItemMenu(
    menuState: MenuState,
    item: YTItem,
    navController: NavController,
    coroutineScope: CoroutineScope,
) {
    menuState.show {
        YTItemMenu(
            item = item,
            navController = navController,
            coroutineScope = coroutineScope,
            onDismiss = menuState::dismiss,
        )
    }
}

fun onYTItemClick(
    item: YTItem,
    navController: NavController,
    playerConnection: PlayerConnection,
) {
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
}
