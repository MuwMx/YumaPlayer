/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.home

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.db.entities.Album
import re.muwmix.yuma.db.entities.Artist
import re.muwmix.yuma.db.entities.Playlist
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.innertube.models.ArtistItem
import re.muwmix.yuma.innertube.models.PlaylistItem
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.playback.queues.ListQueue
import re.muwmix.yuma.playback.queues.LocalAlbumRadio
import re.muwmix.yuma.playback.queues.YouTubeAlbumRadio
import re.muwmix.yuma.playback.queues.YouTubeQueue
import kotlin.random.Random

internal fun launchHomeShuffle(
    coroutineScope: CoroutineScope,
    homeViewModel: HomeViewModel,
    playerConnection: PlayerConnection?,
    database: MusicDatabase?,
) {
    val localItems = homeViewModel.allLocalItems.value
    val ytItems = homeViewModel.allYtItems.value
    val useLocalSource =
        when {
            localItems.isNotEmpty() && ytItems.isNotEmpty() -> {
                Random.nextFloat() < 0.5f
            }

            localItems.isNotEmpty() -> {
                true
            }

            else -> {
                false
            }
        }

    coroutineScope.launch(Dispatchers.Main) {
        if (useLocalSource) {
            when (val luckyItem = localItems.random()) {
                is Song -> {
                    playerConnection?.playQueue(
                        if (luckyItem.song.isLocal) {
                            ListQueue(items = listOf(luckyItem.toMediaItem()))
                        } else {
                            YouTubeQueue.radio(luckyItem.toMediaMetadata())
                        },
                    )
                }

                is Album -> {
                    val albumWithSongs =
                        if (database != null) {
                            withContext(Dispatchers.IO) {
                                database.albumWithSongs(luckyItem.id).first()
                            }
                        } else {
                            null
                        }

                    albumWithSongs?.let {
                        playerConnection?.playQueue(LocalAlbumRadio(it))
                    }
                }

                is Artist, is Playlist -> {}
            }
        } else {
            when (val luckyItem = ytItems.random()) {
                is SongItem -> {
                    playerConnection?.playQueue(
                        YouTubeQueue.radio(luckyItem.toMediaMetadata()),
                    )
                }

                is AlbumItem -> {
                    playerConnection?.playQueue(
                        YouTubeAlbumRadio(luckyItem.playlistId),
                    )
                }

                is ArtistItem -> {
                    luckyItem.radioEndpoint?.let {
                        playerConnection?.playQueue(YouTubeQueue(it))
                    }
                }

                is PlaylistItem -> {
                    luckyItem.playEndpoint?.let {
                        playerConnection?.playQueue(YouTubeQueue.playlist(it))
                    }
                }
            }
        }
    }
}
