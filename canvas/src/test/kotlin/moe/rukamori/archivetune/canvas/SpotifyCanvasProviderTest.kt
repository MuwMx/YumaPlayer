/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.canvas

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream

class SpotifyCanvasProviderTest {

    @Test
    fun encodeCanvazRequestEncodesNestedEntityUri() {
        val trackUri = "spotify:track:4uLU6hMCjMI75M1A2tKUQC"
        val encoded = SpotifyCanvasProvider.encodeCanvazRequest(trackUri)

        val expectedInner = protoMessage {
            writeString(1, trackUri)
        }
        val expectedOuter = protoMessage {
            writeBytes(1, expectedInner)
        }

        assertArrayEquals(expectedOuter, encoded)
    }

    @Test
    fun decodeCanvazResponseSelectsValidMp4WithSupportedType() {
        val expectedUrl = "https://canvaz.scdn.co/upload/artist/abc/video/sample.mp4?token=1"
        val response = protoMessage {
            writeBytes(
                1,
                protoMessage {
                    writeString(2, "https://canvaz.scdn.co/upload/artist/abc/image/static.jpg")
                    writeVarintField(4, 2)
                },
            )
            writeBytes(
                1,
                protoMessage {
                    writeString(2, "https://canvaz.scdn.co/upload/artist/abc/video/ignored.mp4")
                    writeVarintField(4, 99)
                },
            )
            writeBytes(
                1,
                protoMessage {
                    writeString(2, expectedUrl)
                    writeVarintField(4, 1)
                },
            )
        }

        assertEquals(expectedUrl, SpotifyCanvasProvider.decodeCanvazResponse(response))
    }

    @Test
    fun decodeCanvazResponseReturnsNullWhenNoMatchingCanvaz() {
        val response = protoMessage {
            writeBytes(
                1,
                protoMessage {
                    writeString(2, "https://canvaz.scdn.co/upload/artist/abc/video/sample.mp4")
                    writeVarintField(4, 0)
                },
            )
        }

        assertNull(SpotifyCanvasProvider.decodeCanvazResponse(response))
    }

    @Test
    fun decodeCanvazResponseThrowsOnMalformedProtobuf() {
        assertThrows(IllegalArgumentException::class.java) {
            SpotifyCanvasProvider.decodeCanvazResponse(byteArrayOf(0x0A, 0x10, 0x01))
        }
    }

    @Test
    fun decodeSearchTrackExtractsMatchingTrackUriAndMetadata() {
        val albumUri = "spotify:album:1234567890123456789012"
        val fallbackTrackUri = "spotify:track:1111111111111111111111"
        val matchedTrackUri = "spotify:track:4uLU6hMCjMI75M1A2tKUQC"
        val imageHash = "ab67616d0000b2730123456789abcdef01234567"

        val response = protoMessage {
            writeBytes(
                1,
                protoMessage {
                    writeString(1, albumUri)
                    writeString(2, "Album Name")
                },
            )
            writeBytes(
                1,
                protoMessage {
                    writeString(1, fallbackTrackUri)
                    writeString(2, "Different Song")
                    writeBytes(
                        5,
                        protoMessage {
                            writeBytes(
                                4,
                                protoMessage {
                                    writeString(2, "Other Artist")
                                },
                            )
                        },
                    )
                },
            )
            writeBytes(
                1,
                protoMessage {
                    writeString(1, matchedTrackUri)
                    writeString(2, "Never Gonna Give You Up")
                    writeString(3, "spotify:image:$imageHash")
                    writeBytes(
                        5,
                        protoMessage {
                            writeBytes(
                                4,
                                protoMessage {
                                    writeString(2, "Rick Astley")
                                },
                            )
                        },
                    )
                },
            )
        }

        val resolved = SpotifyCanvasProvider.decodeSearchTrack(
            bytes = response,
            song = "Never Gonna Give You Up",
            artist = "Rick Astley",
        )

        assertNotNull(resolved)
        assertEquals(matchedTrackUri, resolved?.uri)
        assertEquals("Never Gonna Give You Up", resolved?.name)
        assertEquals("Rick Astley", resolved?.artist)
        assertEquals("https://i.scdn.co/image/$imageHash", resolved?.coverUrl)
    }

    @Test
    fun decodeSearchTrackFallsBackToFirstValidTrackUri() {
        val firstTrackUri = "spotify:track:2222222222222222222222"
        val response = protoMessage {
            writeBytes(
                1,
                protoMessage {
                    writeString(1, firstTrackUri)
                    writeString(2, "Track Title")
                },
            )
        }

        val resolved = SpotifyCanvasProvider.decodeSearchTrack(
            bytes = response,
            song = "Unrelated Query",
            artist = "Unknown Artist",
        )

        assertEquals(firstTrackUri, resolved?.uri)
        assertEquals("Track Title", resolved?.name)
    }

    @Test
    fun decodeSearchTrackThrowsOnMalformedProtobuf() {
        assertThrows(IllegalArgumentException::class.java) {
            SpotifyCanvasProvider.decodeSearchTrack(
                bytes = byteArrayOf(0x0A, 0x7F, 0x01),
                song = "Song",
                artist = "Artist",
            )
        }
    }

    private fun protoMessage(block: TestProtoWriter.() -> Unit): ByteArray =
        TestProtoWriter().apply(block).toByteArray()

    private class TestProtoWriter {
        private val out = ByteArrayOutputStream()

        fun writeBytes(field: Int, value: ByteArray) {
            writeVarint((field shl 3) or 2)
            writeVarint(value.size)
            out.write(value)
        }

        fun writeString(field: Int, value: String) {
            writeBytes(field, value.toByteArray(Charsets.UTF_8))
        }

        fun writeVarintField(field: Int, value: Int) {
            writeVarint(field shl 3)
            writeVarint(value)
        }

        fun toByteArray(): ByteArray = out.toByteArray()

        private fun writeVarint(raw: Int) {
            var value = raw
            while (value and 0x7F.inv() != 0) {
                out.write((value and 0x7F) or 0x80)
                value = value ushr 7
            }
            out.write(value and 0x7F)
        }
    }
}
