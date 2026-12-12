/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.spotify

import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.spotify.library.CachedPlaylistTracks
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylist
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylistOwner
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylistTracksRef
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpotifyCacheStoreCompatTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    @Test
    fun legacyCachedPlaylistTracksJson_decodesWithNullPlaylist() {
        val legacyJson =
            """
            {
              "revisionId": "rev-1",
              "tracks": [
                {"id": "track-1", "name": "Song One", "duration_ms": 180000}
              ]
            }
            """.trimIndent()

        val decoded = json.decodeFromString(CachedPlaylistTracks.serializer(), legacyJson)

        assertEquals("rev-1", decoded.revisionId)
        assertEquals(1, decoded.tracks.size)
        assertEquals("track-1", decoded.tracks.first().id)
        assertNull(decoded.playlist)
    }

    @Test
    fun cachedPlaylistTracksWithPlaylist_roundTripsFullMetadata() {
        val playlist =
            SpotifyPlaylist(
                id = "pl-42",
                name = "Night Drive",
                description = "Synthwave mix",
                owner = SpotifyPlaylistOwner(id = "user-1", displayName = "MuwMix"),
                tracks = SpotifyPlaylistTracksRef(total = 1),
                snapshotId = "snap-9",
            )
        val track = SpotifyTrack(id = "track-1", name = "Song One", durationMs = 180000)
        val original =
            CachedPlaylistTracks(
                revisionId = "snap-9",
                tracks = listOf(track),
                playlist = playlist,
            )

        val encoded = json.encodeToString(CachedPlaylistTracks.serializer(), original)
        val decoded = json.decodeFromString(CachedPlaylistTracks.serializer(), encoded)

        assertEquals(original, decoded)
        assertEquals("Night Drive", decoded.playlist?.name)
        assertEquals("MuwMix", decoded.playlist?.owner?.displayName)
    }
}
