/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.spotify.api

import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.Spotify.PlaylistItemRef
import moe.rukamori.archivetune.spotify.SpotifyGraphqlClient
import moe.rukamori.archivetune.spotify.arr
import moe.rukamori.archivetune.spotify.int
import moe.rukamori.archivetune.spotify.obj
import moe.rukamori.archivetune.spotify.str
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylist

object SpotifyPlaylistMutationApi {
    suspend fun createPlaylist(
        name: String,
        description: String? = null,
        isPublic: Boolean = false,
    ): Result<SpotifyPlaylist> =
        SpotifyPlaylist4Api.createPlaylist(name, description, isPublic)

    suspend fun renamePlaylist(
        playlistId: String,
        newName: String,
    ): Result<Unit> =
        SpotifyPlaylist4Api.renamePlaylist(playlistId, newName)

    suspend fun addTracksToPlaylist(
        playlistId: String,
        trackUris: List<String>,
    ): Result<Unit> =
        SpotifyPlaylist4Api.addTracksToPlaylist(playlistId, trackUris)

    suspend fun removeTrackFromPlaylist(
        playlistId: String,
        trackUri: String,
        occurrence: Int = 0,
    ): Result<Unit> =
        SpotifyPlaylist4Api.removeTrackFromPlaylist(playlistId, trackUri, occurrence)

    suspend fun removeTracksFromPlaylist(
        playlistId: String,
        items: List<PlaylistItemRef>,
    ): Result<Unit> =
        SpotifyPlaylist4Api.removeTracksFromPlaylist(playlistId, items)

    suspend fun unfollowPlaylist(
        playlistId: String,
    ): Result<Unit> =
        SpotifyPlaylist4Api.unfollowPlaylist(playlistId)

    suspend fun moveItemsInPlaylist(
        playlistId: String,
        uids: List<String>,
        beforeUid: String?,
    ): Result<Unit> =
        runCatching {
            val vars =
                buildJsonObject {
                    put("playlistUri", "spotify:playlist:$playlistId")
                    putJsonArray("uids") {
                        uids.forEach { add(it) }
                    }
                    putJsonObject("newPosition") {
                        if (beforeUid != null) {
                            put("moveType", "BEFORE_UID")
                            put("fromUid", beforeUid)
                        } else {
                            put("moveType", "BOTTOM_OF_PLAYLIST")
                            put("fromUid", JsonNull)
                        }
                    }
                }
            SpotifyGraphqlClient.graphqlPost(
                operationName = "moveItemsInPlaylist",
                variables = vars,
            )
            SpotifyGraphqlClient.log("D", "moveItemsInPlaylist: moved ${uids.size} items (before=$beforeUid) in $playlistId")
        }

    suspend fun editPlaylistAttributes(
        playlistId: String,
        newName: String? = null,
        newDescription: String? = null,
    ): Result<Unit> =
        SpotifyPlaylist4Api.editPlaylistAttributes(playlistId, newName, newDescription)
}
