// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.spotify.api

import re.muwmix.yuma.spotify.auth.SpotifyProto
import re.muwmix.yuma.spotify.auth.proto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpotifyPlaylist4ProtoTest {
    @Test
    fun createPlaylistRequestEncodesNameAndOptionalDescription() {
        val bytes = SpotifyPlaylist4Api.createPlaylistRequest("Road Trip", "Night drive")
        val opList = SpotifyProto(bytes)
        val op = opList.message(1)!!
        assertEquals(6, op.number(1))
        val attrs = op.message(6)!!.message(1)!!.message(1)!!
        assertEquals("Road Trip", attrs.text(1))
        assertEquals("Night drive", attrs.text(2))
    }

    @Test
    fun listChangesEncodesRevisionOpsAndUser() {
        val rev = byteArrayOf(1, 2, 3, 4)
        val op = SpotifyPlaylist4Api.addOp(listOf("spotify:track:abc", "spotify:track:def"), first = false, now = 123456L)
        val changes = SpotifyProto(SpotifyPlaylist4Api.listChanges(rev, listOf(op), "user123", now = 123456L))

        assertArrayEquals(rev, changes.bytes(1))
        val delta = changes.message(2)!!
        assertArrayEquals(rev, delta.bytes(1))
        assertEquals(1, delta.messages(2).size)
        val info = delta.message(4)!!
        assertEquals("user123", info.text(1))
        assertEquals(123456L, info.long(2))

        val decodedOp = delta.messages(2).single()
        assertEquals(2, decodedOp.number(1))
        val add = decodedOp.message(2)!!
        assertEquals(listOf("spotify:track:abc", "spotify:track:def"), add.messages(2).map { it.text(1) })
        assertEquals(1, add.number(4))
    }

    @Test
    fun decodePlaylistRowsAndRemoveOpPreserveItemId() {
        val itemId = byteArrayOf(9, 8, 7, 6)
        val pageBytes =
            proto {
                writeBytes(
                    5,
                    proto {
                        writeInt32(1, 10)
                        writeBytes(
                            3,
                            proto {
                                writeString(1, "spotify:track:track1")
                                writeBytes(2, proto { writeBytes(12, itemId) })
                            },
                        )
                    },
                )
            }
        val rows = SpotifyPlaylist4Api.decodePlaylistRows(SpotifyProto(pageBytes), from = 0)
        assertEquals(1, rows.size)
        assertEquals(10, rows[0].index)
        assertEquals("spotify:track:track1", rows[0].uri)
        assertArrayEquals(itemId, rows[0].itemId)

        val remOp = SpotifyProto(SpotifyPlaylist4Api.removeOp(rows[0]))
        assertEquals(3, remOp.number(1))
        val rem = remOp.message(3)!!
        assertEquals(10, rem.number(1))
        assertEquals(1, rem.number(2))
        assertEquals(1, rem.number(7))
        val item = rem.message(3)!!
        assertEquals("spotify:track:track1", item.text(1))
        assertArrayEquals(itemId, item.message(2)!!.bytes(12))
    }

    @Test
    fun normalizeEntryUriAcceptsTracksLocalAndValidBareIds() {
        val validSpotifyId = "4iV5W9uYEdYUVa79Axb7Rh"
        assertEquals("spotify:track:$validSpotifyId", SpotifyPlaylist4Api.normalizeEntryUri(validSpotifyId))
        assertEquals("spotify:track:123", SpotifyPlaylist4Api.normalizeEntryUri("spotify:track:123"))
        assertEquals("spotify:local:a:b:c:10", SpotifyPlaylist4Api.normalizeEntryUri("spotify:local:a:b:c:10"))
        assertNull(SpotifyPlaylist4Api.normalizeEntryUri("spotify:episode:123"))
        assertNull(SpotifyPlaylist4Api.normalizeEntryUri("123"))
        assertNull(SpotifyPlaylist4Api.normalizeEntryUri("dQw4w9WgXcQ"))
        assertNull(SpotifyPlaylist4Api.normalizeEntryUri("local-abc123"))
    }
}
