// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.aicontentfilter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiBlocklistParserTest {
    private val backoffMs = SPOTIFY_RETRY_BACKOFF_MILLIS
    private val nowMs = 10_000_000_000L
    private val spotifyId = "ABCDEFGHIJKLMNOPQRSTUV"

    @Test
    fun spotifyCsvParsesHeaderNamesIdsAndQuotedValues() {
        val raw =
            """
            artist,id
            Regular Artist,$spotifyId
            "Comma, Artist",spotify:artist:1234567890abcdefghijkl
            # comment line

            """.trimIndent()

        val parsed = parseSpotifyCsv(raw)

        assertTrue(spotifyId in parsed.ids)
        assertTrue("1234567890abcdefghijkl" in parsed.ids)
        assertTrue("regularartist" in parsed.names)
        assertTrue("commaartist" in parsed.names)
        assertEquals(2, parsed.entryCount)
        assertFalse(parsed.names.contains("artist"))
        assertFalse(parsed.names.contains("id"))
    }

    @Test
    fun spotifyCsvSkipsBlankAndCommentLines() {
        val raw =
            """
            # header comment

            $spotifyId
            """.trimIndent()

        val parsed = parseSpotifyCsv(raw)

        assertEquals(setOf(spotifyId), parsed.ids)
        assertEquals(1, parsed.entryCount)
    }

    @Test
    fun spotifyCsvAcceptsRowsWithoutHeader() {
        val parsed = parseSpotifyCsv("Artist One,$spotifyId")

        assertEquals(setOf(spotifyId), parsed.ids)
        assertEquals(setOf("artistone"), parsed.names)
        assertEquals(1, parsed.entryCount)
    }

    @Test
    fun spotifyBackoffSkipsInsideBackoffWindow() {
        val lastAttemptMs = nowMs - backoffMs + 1L

        assertFalse(
            shouldDownloadSpotifyList(
                spotifyMode = true,
                hasSpotifyCache = false,
                lastSpotifyAttemptMs = lastAttemptMs,
                nowMs = nowMs,
                force = false,
                backoffMillis = backoffMs,
            ),
        )
    }

    @Test
    fun spotifyBackoffRetriesAfterBackoffElapsed() {
        assertTrue(
            shouldDownloadSpotifyList(
                spotifyMode = true,
                hasSpotifyCache = false,
                lastSpotifyAttemptMs = nowMs - backoffMs,
                nowMs = nowMs,
                force = false,
                backoffMillis = backoffMs,
            ),
        )
        assertTrue(
            shouldDownloadSpotifyList(
                spotifyMode = true,
                hasSpotifyCache = false,
                lastSpotifyAttemptMs = 0L,
                nowMs = nowMs,
                force = false,
                backoffMillis = backoffMs,
            ),
        )
    }

    @Test
    fun spotifyBackoffForceRetriesImmediately() {
        assertTrue(
            shouldDownloadSpotifyList(
                spotifyMode = true,
                hasSpotifyCache = false,
                lastSpotifyAttemptMs = nowMs - 1L,
                nowMs = nowMs,
                force = true,
                backoffMillis = backoffMs,
            ),
        )
    }

    @Test
    fun spotifyBackoffWithExistingCacheDoesNotForceBypass() {
        assertFalse(
            shouldDownloadSpotifyList(
                spotifyMode = true,
                hasSpotifyCache = true,
                lastSpotifyAttemptMs = nowMs - 1L,
                nowMs = nowMs,
                force = false,
                backoffMillis = backoffMs,
            ),
        )
    }

    @Test
    fun spotifyBackoffNotDownloadedWhenSpotifyModeDisabled() {
        assertFalse(
            shouldDownloadSpotifyList(
                spotifyMode = false,
                hasSpotifyCache = false,
                lastSpotifyAttemptMs = 0L,
                nowMs = nowMs,
                force = false,
                backoffMillis = backoffMs,
            ),
        )
        assertFalse(
            shouldDownloadSpotifyList(
                spotifyMode = false,
                hasSpotifyCache = false,
                lastSpotifyAttemptMs = nowMs - 1L,
                nowMs = nowMs,
                force = true,
                backoffMillis = backoffMs,
            ),
        )
    }

    @Test
    fun spotifyBackoffAllowsRetryOnClockSkew() {
        assertTrue(
            shouldDownloadSpotifyList(
                spotifyMode = true,
                hasSpotifyCache = false,
                lastSpotifyAttemptMs = nowMs + backoffMs,
                nowMs = nowMs,
                force = false,
                backoffMillis = backoffMs,
            ),
        )
    }
}
