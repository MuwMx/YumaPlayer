// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.spotify.auth

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.security.MessageDigest

class SpotifyLogin5Test {
    @Test
    fun `proto round trip preserves strings ints and nested messages`() {
        val encoded =
            proto {
                writeString(1, "client-id")
                writeInt32(2, 42)
                writeInt64(3, 123_456_789_012L)
                writeBytes(
                    4,
                    proto {
                        writeString(1, "nested")
                        writeBytes(2, byteArrayOf(1, 2, 3))
                    },
                )
            }

        val decoded = SpotifyProto(encoded)
        assertEquals("client-id", decoded.text(1))
        assertEquals(42, decoded.number(2))
        assertEquals(123_456_789_012L, decoded.long(3))
        val nested = decoded.message(4)!!
        assertEquals("nested", nested.text(1))
        assertArrayEquals(byteArrayOf(1, 2, 3), nested.bytes(2))
    }

    @Test
    fun `solveHashcash produces valid 16-byte suffix with required trailing zero bits`() = runBlocking {
        val context = "test-context".encodeToByteArray()
        val prefix = byteArrayOf(0x10, 0x20, 0x30, 0x40)
        val bits = 10

        val suffix = solveHashcash(context, prefix, bits)
        assertEquals(16, suffix.size)

        val hash = MessageDigest.getInstance("SHA-1").digest(prefix + suffix)
        val tail = ByteBuffer.wrap(hash).getLong(12)
        assertTrue(java.lang.Long.numberOfTrailingZeros(tail) >= bits)
    }
}
