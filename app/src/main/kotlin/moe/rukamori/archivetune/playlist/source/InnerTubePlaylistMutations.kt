/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist.source

import kotlinx.coroutines.flow.first
import moe.rukamori.archivetune.db.entities.PlaylistEntity
import moe.rukamori.archivetune.db.entities.PlaylistSongMap
import moe.rukamori.archivetune.models.toMediaMetadata

/**
 * ONLINE PLAYLIST SLOT — the playlist-bookmark toggle ported from legacy
 * `toggleOnlinePlaylistLike` so the hero's leading heart saves/unsaves online
 * playlists in Room via the ViewModel (never from a Composable).
 */
internal suspend fun InnerTubePlaylistSource.togglePlaylistBookmark(): Result<Unit> =
    runSuspendCatching {
        val playlist = playlistMenuItem ?: return@runSuspendCatching
        val dbPlaylist = database.playlistByBrowseId(browseId).first()
        if (dbPlaylist?.playlist == null) {
            database.transaction {
                val existingPlaylist = playlistEntityByBrowseId(playlist.id)
                val targetPlaylistId =
                    if (existingPlaylist == null) {
                        val playlistEntity =
                            PlaylistEntity(
                                name = playlist.title,
                                browseId = playlist.id,
                                thumbnailUrl = playlist.thumbnail,
                                isEditable = playlist.isEditable,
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
                val songs =
                    currentTracks.mapNotNull { track ->
                        (track.origin as? PlaylistTrackOrigin.Online)?.songItem
                    }
                if (songs.isNotEmpty()) {
                    clearPlaylist(targetPlaylistId)
                    songs
                        .onEach { song -> insert(song.toMediaMetadata()) }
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
        } else {
            database.transaction {
                val currentPlaylist = dbPlaylist.playlist
                update(currentPlaylist, playlist)
                update(currentPlaylist.toggleLike())
            }
        }
    }
