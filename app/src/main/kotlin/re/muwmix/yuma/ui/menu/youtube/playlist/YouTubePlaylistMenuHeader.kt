/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.menu.youtube.playlist

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import re.muwmix.yuma.R
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.db.entities.Playlist
import re.muwmix.yuma.db.entities.PlaylistEntity
import re.muwmix.yuma.db.entities.PlaylistSongMap
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.PlaylistItem
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.utils.completed
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.ui.component.YouTubeListItem
import re.muwmix.yuma.ui.component.YumaIconButton
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaGlassCard

@Composable
internal fun YouTubePlaylistMenuHeader(
    playlist: PlaylistItem,
    songs: List<SongItem>,
    dbPlaylist: Playlist?,
    database: MusicDatabase,
    coroutineScope: CoroutineScope,
) {
    val tokens = LocalYumaDesignTokens.current
    val headerShape = rememberYumaCardShape(
        tokens = tokens,
        radiusOverrideDp = (tokens.cornerRadiusDp * (28f / 16f)).coerceAtMost(32f),
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .yumaGlassCard(shape = headerShape),
    ) {
        YouTubeListItem(
            item = playlist,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            trailingContent = {
                if (playlist.id != "LM" && !playlist.isEditable) {
                    YumaIconButton(
                        onClick = {
                            if (dbPlaylist?.playlist == null) {
                                coroutineScope.launch(Dispatchers.IO) {
                                    val fetchedSongs =
                                        songs.ifEmpty {
                                            YouTube
                                                .playlist(playlist.id)
                                                .completed()
                                                .getOrNull()
                                                ?.songs
                                                .orEmpty()
                                        }
                                    database.withTransaction {
                                        val existingPlaylist = playlistEntityByBrowseId(playlist.id)
                                        val targetPlaylistId =
                                            if (existingPlaylist == null) {
                                                val playlistEntity =
                                                    PlaylistEntity(
                                                        name = playlist.title,
                                                        browseId = playlist.id,
                                                        thumbnailUrl = playlist.thumbnail,
                                                        isEditable = false,
                                                        remoteSongCount =
                                                            playlist.songCountText?.let {
                                                                Regex("""\d+""").find(it)?.value?.toIntOrNull()
                                                            },
                                                        playEndpointParams = playlist.playEndpoint?.params,
                                                        shuffleEndpointParams = playlist.shuffleEndpoint?.params,
                                                        radioEndpointParams = playlist.radioEndpoint?.params,
                                                    ).toggleLike()
                                                insert(playlistEntity)
                                                playlistEntityByBrowseId(playlist.id)?.id ?: playlistEntity.id
                                            } else {
                                                val refreshedPlaylist =
                                                    existingPlaylist.copy(
                                                        name = playlist.title,
                                                        browseId = playlist.id,
                                                        thumbnailUrl = playlist.thumbnail,
                                                        isEditable = playlist.isEditable,
                                                        remoteSongCount =
                                                            playlist.songCountText?.let {
                                                                Regex("""\d+""").find(it)?.value?.toIntOrNull()
                                                            },
                                                        playEndpointParams = playlist.playEndpoint?.params,
                                                        shuffleEndpointParams = playlist.shuffleEndpoint?.params,
                                                        radioEndpointParams = playlist.radioEndpoint?.params,
                                                    )
                                                update(
                                                    if (existingPlaylist.bookmarkedAt == null) {
                                                        refreshedPlaylist.toggleLike()
                                                    } else {
                                                        refreshedPlaylist
                                                    },
                                                )
                                                existingPlaylist.id
                                            }
                                        if (fetchedSongs.isNotEmpty()) {
                                            clearPlaylist(targetPlaylistId)
                                            fetchedSongs.forEach { song -> insert(song.toMediaMetadata()) }
                                            fetchedSongs
                                                .mapIndexed { index, song ->
                                                    PlaylistSongMap(
                                                        songId = song.id,
                                                        playlistId = targetPlaylistId,
                                                        position = index,
                                                        setVideoId = song.setVideoId,
                                                    )
                                                }.forEach(::insert)
                                        }
                                    }
                                }
                            } else {
                                database.transaction {
                                    val currentPlaylist = dbPlaylist.playlist
                                    update(currentPlaylist, playlist)
                                    update(currentPlaylist.toggleLike())
                                }
                            }
                        },
                    ) {
                        Icon(
                            painter =
                                painterResource(
                                    if (dbPlaylist?.playlist?.bookmarkedAt != null) {
                                        R.drawable.favorite
                                    } else {
                                        R.drawable.favorite_border
                                    },
                                ),
                            tint =
                                if (dbPlaylist?.playlist?.bookmarkedAt != null) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    LocalContentColor.current
                                },
                            contentDescription = null,
                        )
                    }
                }
            },
        )
    }
}
