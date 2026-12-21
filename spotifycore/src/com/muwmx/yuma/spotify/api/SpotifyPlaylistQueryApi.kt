/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.spotify.api

import re.muwmix.yuma.spotify.auth.SpotifyProto
import re.muwmix.yuma.spotify.models.SpotifyImage
import re.muwmix.yuma.spotify.models.SpotifyLibraryItem
import re.muwmix.yuma.spotify.models.SpotifyPaging
import re.muwmix.yuma.spotify.models.SpotifyPlaylist
import re.muwmix.yuma.spotify.models.SpotifyPlaylistOwner
import re.muwmix.yuma.spotify.models.SpotifyPlaylistTrack
import re.muwmix.yuma.spotify.models.SpotifyPlaylistTracksRef
import re.muwmix.yuma.spotify.models.SpotifySimpleAlbum
import re.muwmix.yuma.spotify.models.SpotifySimpleArtist
import re.muwmix.yuma.spotify.models.SpotifyTrack
import re.muwmix.yuma.spotify.net.SpotifySpclientTransport
import re.muwmix.yuma.spotify.parser.SpotifyLocalFile
import java.net.URLEncoder

object SpotifyPlaylistQueryApi {
    private const val ROOTLIST_DECORATE = "revision,attributes,length,owner,capabilities,status_code"
    private const val PLAYLIST_DECORATE = "revision,attributes,length,owner,capabilities,status_code"
    private const val ROOTLIST_PAGE_LENGTH = 300
    private const val PLAYLIST_PAGE_LENGTH = 100

    suspend fun myPlaylists(
        limit: Int = 50,
        offset: Int = 0,
    ): Result<SpotifyPaging<SpotifyPlaylist>> =
        runCatching {
            val username = SpotifySpclientTransport.requireUsername()
            val encodedUser = URLEncoder.encode(username, "UTF-8")
            val safeOffset = offset.coerceAtLeast(0)
            val bytes =
                SpotifySpclientTransport.getBytes(
                    pathWithQuery =
                        "playlist/v2/user/$encodedUser/rootlist" +
                            "?decorate=$ROOTLIST_DECORATE&from=$safeOffset&length=$ROOTLIST_PAGE_LENGTH",
                    accept = "application/x-protobuf",
                )
            val response = SpotifyProto(bytes)
            val contents = response.message(5)
            val items = contents?.messages(3).orEmpty()
            val metadata = contents?.messages(4).orEmpty()
            val playlists =
                items.mapIndexedNotNull { index, item ->
                    val rawUri = item.text(1) ?: return@mapIndexedNotNull null
                    val uri = SpotifySpclientMetadata.canonicalMusicUri(rawUri) ?: return@mapIndexedNotNull null
                    if (!uri.startsWith("spotify:playlist:")) return@mapIndexedNotNull null
                    val info = metadata.getOrNull(index)
                    val status = info?.sint32(9) ?: 0
                    if (status in 400..599) return@mapIndexedNotNull null
                    val attrs = info?.message(2)
                    val name = attrs?.text(1)?.takeIf(String::isNotBlank) ?: "Playlist"
                    val description = attrs?.text(2)?.takeIf(String::isNotBlank)
                    val imageUrl = SpotifySpclientMetadata.playlistImage(attrs)
                    val ownerId = info?.text(5).orEmpty()
                    val trackCount = info?.number(3)
                    val isPublic = item.message(2)?.number(10) == 1
                    SpotifyPlaylist(
                        id = uri.substringAfterLast(':'),
                        name = name,
                        description = description,
                        images = listOfNotNull(imageUrl?.let { SpotifyImage(url = it) }),
                        owner =
                            SpotifyPlaylistOwner(
                                id = ownerId,
                                displayName = ownerId.ifBlank { null },
                                uri = ownerId.takeIf { it.isNotBlank() }?.let { "spotify:user:$it" },
                            ),
                        tracks = SpotifyPlaylistTracksRef(total = trackCount),
                        uri = uri,
                        public = isPublic,
                    )
                }
            val total = response.number(2) ?: playlists.size
            SpotifyPaging(
                items = if (limit > 0) playlists.take(limit) else emptyList(),
                total = total,
                limit = limit,
                offset = safeOffset,
            )
        }

    suspend fun myLibraryNode(
        folderUri: String? = null,
        limit: Int = 50,
        offset: Int = 0,
    ): Result<SpotifyPaging<SpotifyLibraryItem>> =
        runCatching {
            if (folderUri != null) {
                return@runCatching SpotifyPaging(items = emptyList(), total = 0, limit = limit, offset = offset)
            }
            val page = myPlaylists(limit = limit, offset = offset).getOrThrow()
            SpotifyPaging(
                items = page.items.map { SpotifyLibraryItem.Playlist(it) },
                total = page.total,
                limit = page.limit,
                offset = page.offset,
            )
        }

    suspend fun playlist(playlistId: String): Result<SpotifyPlaylist> =
        runCatching {
            val cleanId = playlistId.substringAfterLast(':').trim()
            val bytes =
                SpotifySpclientTransport.getBytes(
                    pathWithQuery =
                        "playlist/v2/playlist/$cleanId" +
                            "?decorate=$PLAYLIST_DECORATE&from=0&length=0",
                    accept = "application/x-protobuf",
                )
            val list = SpotifyProto(bytes)
            val attrs = list.message(3)
            val name = attrs?.text(1)?.takeIf(String::isNotBlank) ?: ""
            val description = attrs?.text(2)
            val ownerId = list.text(16).orEmpty()
            val total = list.number(2) ?: 0
            val imageUrl =
                SpotifySpclientMetadata.playlistImage(attrs)
                    ?: if (total > 0) {
                        playlistTracks(cleanId, limit = 16, offset = 0)
                            .getOrNull()
                            ?.items
                            ?.map { it.track?.album?.images?.firstOrNull()?.url }
                            ?.let(SpotifySpclientMetadata::playlistMosaicUrl)
                    } else {
                        null
                    }
            val collaborative = list.number(4) == 1
            SpotifyPlaylist(
                id = cleanId,
                name = name,
                description = description,
                images = listOfNotNull(imageUrl?.let { SpotifyImage(url = it) }),
                owner =
                    SpotifyPlaylistOwner(
                        id = ownerId,
                        displayName = ownerId.ifBlank { null },
                        uri = ownerId.takeIf { it.isNotBlank() }?.let { "spotify:user:$it" },
                    ),
                tracks = SpotifyPlaylistTracksRef(total = total),
                uri = "spotify:playlist:$cleanId",
                collaborative = collaborative,
            )
        }

    suspend fun playlistMetadata(playlistId: String): Result<SpotifyPlaylist> = playlist(playlistId)

    suspend fun playlistTracks(
        playlistId: String,
        limit: Int = 100,
        offset: Int = 0,
    ): Result<SpotifyPaging<SpotifyPlaylistTrack>> =
        runCatching {
            val cleanId = playlistId.substringAfterLast(':').trim()
            val safeOffset = offset.coerceAtLeast(0)
            val bytes =
                SpotifySpclientTransport.getBytes(
                    pathWithQuery =
                        "playlist/v2/playlist/$cleanId" +
                            "?decorate=$PLAYLIST_DECORATE&from=$safeOffset&length=$PLAYLIST_PAGE_LENGTH",
                    accept = "application/x-protobuf",
                )
            val list = SpotifyProto(bytes)
            val contents = list.message(5)
            val rawItems = contents?.messages(3).orEmpty()
            val cappedRaw = if (limit > 0) rawItems.take(limit) else emptyList()

            val rowEntries =
                cappedRaw.mapNotNull { row ->
                    val rawUri = row.text(1) ?: return@mapNotNull null
                    val uid = row.message(2)?.bytes(12)?.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
                    when {
                        rawUri.startsWith("spotify:local:") -> RowEntry(uri = rawUri, isLocal = true, uid = uid)
                        else -> {
                            val canonical = SpotifySpclientMetadata.canonicalMusicUri(rawUri) ?: return@mapNotNull null
                            if (!canonical.startsWith("spotify:track:")) return@mapNotNull null
                            RowEntry(uri = canonical, isLocal = false, uid = uid)
                        }
                    }
                }

            val trackUris = rowEntries.filterNot { it.isLocal }.map { it.uri }
            val hydrated = SpotifySpclientMetadata.hydrateTracks(trackUris)

            val tracks =
                rowEntries.mapNotNull { entry ->
                    if (entry.isLocal) {
                        val local = SpotifyLocalFile.parse(entry.uri) ?: return@mapNotNull null
                        SpotifyPlaylistTrack(
                            track =
                                SpotifyTrack(
                                    id = local.id,
                                    name = local.title ?: "",
                                    artists = listOfNotNull(local.artist?.let { SpotifySimpleArtist(name = it) }),
                                    album = local.album?.let { SpotifySimpleAlbum(name = it) },
                                    durationMs = (local.durationSec ?: 0) * 1000,
                                    isLocal = true,
                                    uri = entry.uri,
                                ),
                            isLocal = true,
                            uid = entry.uid,
                        )
                    } else {
                        val track = hydrated[entry.uri] ?: return@mapNotNull null
                        SpotifyPlaylistTrack(track = track, isLocal = false, uid = entry.uid)
                    }
                }

            val total = list.number(2) ?: rawItems.size
            SpotifyPaging(
                items = tracks,
                total = total,
                limit = limit,
                offset = safeOffset,
            )
        }

    private class RowEntry(
        val uri: String,
        val isLocal: Boolean,
        val uid: String?,
    )
}
