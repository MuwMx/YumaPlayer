// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.spotify.api

import kotlinx.coroutines.runBlocking
import moe.rukamori.archivetune.spotify.SpotifyGraphqlClient
import moe.rukamori.archivetune.spotify.SpotifySearchApi
import moe.rukamori.archivetune.spotify.auth.SpotifyProto
import moe.rukamori.archivetune.spotify.auth.proto
import moe.rukamori.archivetune.spotify.net.SpotifyGqlExecutor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SpotifySpclientReadTest {
    @Test
    fun `sint32 decodes ZigZag varints accurately`() {
        val bytes =
            proto {
                writeInt32(1, 0)
                writeInt32(2, 1)
                writeInt32(3, 2)
                writeInt32(4, 3)
                writeInt32(5, 420000) // ZigZag for 210000
                writeInt32(6, 419999) // ZigZag for -210000
            }
        val decoded = SpotifyProto(bytes)
        assertEquals(0, decoded.sint32(1))
        assertEquals(-1, decoded.sint32(2))
        assertEquals(1, decoded.sint32(3))
        assertEquals(-2, decoded.sint32(4))
        assertEquals(210000, decoded.sint32(5))
        assertEquals(-210000, decoded.sint32(6))
    }

    @Test
    fun `gidUri converts 16-byte gid to canonical base62 uri`() {
        val gid = ByteArray(16) { index -> (index + 1).toByte() }
        val uri = SpotifySpclientMetadata.gidUri("track", gid)
        assertNotNull(uri)
        assertEquals(true, uri!!.startsWith("spotify:track:"))
        assertEquals(22, uri.substringAfterLast(':').length)
        assertNull(SpotifySpclientMetadata.gidUri("track", ByteArray(8)))
    }

    @Test
    fun `canonicalMusicUri normalizes user playlist and validates length`() {
        val id = "0123456789abcdefghijkl"
        assertEquals("spotify:playlist:$id", SpotifySpclientMetadata.canonicalMusicUri("spotify:user:alice:playlist:$id"))
        assertEquals("spotify:track:$id", SpotifySpclientMetadata.canonicalMusicUri("spotify:track:$id"))
        assertNull(SpotifySpclientMetadata.canonicalMusicUri("spotify:track:short"))
        assertNull(SpotifySpclientMetadata.canonicalMusicUri("spotify:episode:$id"))
    }

    @Test
    fun `decodeMetadataTrack decodes name artists album and zigzag duration`() {
        val trackGid = ByteArray(16) { 0x11 }
        val albumGid = ByteArray(16) { 0x22 }
        val artistGid = ByteArray(16) { 0x33 }
        val imageFileId = ByteArray(20) { 0xAB.toByte() }
        val trackBytes =
            proto {
                writeBytes(1, trackGid)
                writeString(2, "Midnight City")
                writeBytes(
                    3,
                    proto {
                        writeBytes(1, albumGid)
                        writeString(2, "Hurry Up, We're Dreaming")
                        writeBytes(
                            6,
                            proto {
                                writeInt32(1, 2011 shl 1) // ZigZag 2011
                            },
                        )
                        writeBytes(
                            9,
                            proto {
                                writeBytes(1, imageFileId)
                                writeInt32(3, 640 shl 1)
                            },
                        )
                    },
                )
                writeBytes(
                    4,
                    proto {
                        writeBytes(1, artistGid)
                        writeString(2, "M83")
                    },
                )
                writeInt32(5, 3 shl 1) // trackNumber 3
                writeInt32(7, 243000 shl 1) // durationMs 243000
                writeBool(9, true)
            }
        val track = SpotifySpclientMetadata.decodeMetadataTrack(SpotifyProto(trackBytes))
        assertNotNull(track)
        assertEquals("Midnight City", track!!.name)
        assertEquals(243000, track.durationMs)
        assertEquals(3, track.trackNumber)
        assertEquals(true, track.explicit)
        assertEquals("M83", track.artists.single().name)
        assertEquals("Hurry Up, We're Dreaming", track.album?.name)
        assertEquals("2011", track.album?.releaseDate)
        assertEquals(
            "https://i.scdn.co/image/${"ab".repeat(20)}",
            track.album?.images?.single()?.url,
        )
    }

    @Test
    fun `decodeSearch parses entities and filters video tracks`() {
        val trackId = "4uLU6hMCjMI75M1A2tKUQC"
        val videoTrackId = "1uLU6hMCjMI75M1A2tKUQC"
        val artistId = "0TnOYISbd1XYRBk9myaseg"
        val responseBytes =
            proto {
                writeBytes(
                    1,
                    proto {
                        writeString(1, "spotify:track:$trackId")
                        writeString(2, "Never Gonna Give You Up")
                        writeString(3, "spotify:image:${"ab67616d00004851" + "0".repeat(24)}")
                        writeBytes(
                            5,
                            proto {
                                writeBytes(4, proto { writeString(2, "Rick Astley") })
                                writeInt32(14, 0)
                                writeBytes(18, proto { writeInt32(1, 213) })
                            },
                        )
                    },
                )
                writeBytes(
                    1,
                    proto {
                        writeString(1, "spotify:track:$videoTrackId")
                        writeString(2, "Video Only")
                        writeBytes(5, proto { writeInt32(14, 3) })
                    },
                )
                writeBytes(
                    1,
                    proto {
                        writeString(1, "spotify:artist:$artistId")
                        writeString(2, "Rick Astley")
                    },
                )
            }
        val result = SpotifySearchApi.decodeSearch(responseBytes, listOf("track", "artist"), limit = 20, offset = 0)
        assertEquals(1, result.tracks?.items?.size)
        val track = result.tracks!!.items.single()
        assertEquals(trackId, track.id)
        assertEquals(213_000, track.durationMs)
        assertEquals(
            "https://i.scdn.co/image/ab67616d0000b273${"0".repeat(24)}",
            track.album?.images?.single()?.url,
        )
        assertEquals(1, result.artists?.items?.size)
        assertEquals("Rick Astley", result.artists!!.items.single().name)
    }

    @Test
    fun `resolveClientToken prefers provider over cached static token`() =
        runBlocking {
            val prevToken = SpotifyGraphqlClient.clientToken
            val prevProvider = SpotifyGraphqlClient.clientTokenProvider
            try {
                SpotifyGraphqlClient.clientToken = "stale-static-token"
                SpotifyGraphqlClient.clientTokenProvider = { "fresh-provider-token" }
                assertEquals("fresh-provider-token", SpotifyGqlExecutor.resolveClientToken())

                SpotifyGraphqlClient.clientTokenProvider = null
                assertEquals("stale-static-token", SpotifyGqlExecutor.resolveClientToken())
            } finally {
                SpotifyGraphqlClient.clientToken = prevToken
                SpotifyGraphqlClient.clientTokenProvider = prevProvider
            }
        }
}
