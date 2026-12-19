/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.spotify.matching

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifySearchScorerSpeedTagTest {

    private val matcher = TrackMatcher()
    private val scorer = SpotifySearchScorer(matcher)

    private data class Candidate(
        val id: String,
        val title: String,
        val artists: List<String>,
        val durationSec: Long,
    )

    @Test
    fun `pickGeneric accepts super slowed query matching plain title within 2s`() {
        val query = TrackQuery(
            artist = "CHASHKAKEFIRA",
            title = "MONTAGEM CANTANDO - Super Slowed",
            durationMs = 108_000L,
        )
        val candidate = Candidate(
            id = "yt-1",
            title = "MONTAGEM CANTANDO",
            artists = listOf("CHASHKAKEFIRA"),
            durationSec = 109L,
        )

        val decision = scorer.pickGeneric(
            track = query,
            candidates = listOf(candidate),
            titleOf = { it.title },
            artistsOf = { it.artists },
            durationMsOf = { it.durationSec * 1000L },
            idOf = { it.id },
        )

        assertNotNull("Expected candidate to be accepted", decision.accepted)
        assertEquals("yt-1", decision.accepted?.id)
        assertEquals("accepted", decision.reason)
    }

    @Test
    fun `pickGeneric accepts slowed query matching plain title with same artists within 2s`() {
        val artists = listOf("TRXSHBXY", "Nxppy", "CLASYXX", "Fyex")
        val query = TrackQuery(
            artist = artists.joinToString(", "),
            title = "CANTA LA - Slowed",
            durationMs = 96_000L,
        )
        val candidate = Candidate(
            id = "yt-2",
            title = "CANTA LA",
            artists = artists,
            durationSec = 97L,
        )

        val decision = scorer.pickGeneric(
            track = query,
            candidates = listOf(candidate),
            titleOf = { it.title },
            artistsOf = { it.artists },
            durationMsOf = { it.durationSec * 1000L },
            idOf = { it.id },
        )

        assertNotNull("Expected candidate to be accepted", decision.accepted)
        assertEquals("yt-2", decision.accepted?.id)
        assertEquals("accepted", decision.reason)
    }

    @Test
    fun `pickGeneric rejects instrumental mismatch with versionConflict`() {
        val query = TrackQuery(
            artist = "SomeArtist",
            title = "TE CONOCÍ",
            durationMs = 180_000L,
        )
        val candidate = Candidate(
            id = "yt-inst",
            title = "TE CONOCÍ (Instrumental)",
            artists = listOf("SomeArtist"),
            durationSec = 180L,
        )
        val rejections = mutableListOf<SpotifySearchScorer.CandidateRejectInfo>()

        val decision = scorer.pickGeneric(
            track = query,
            candidates = listOf(candidate),
            titleOf = { it.title },
            artistsOf = { it.artists },
            durationMsOf = { it.durationSec * 1000L },
            idOf = { it.id },
            onCandidateRejected = { rejections.add(it) },
        )

        assertNull("Expected instrumental candidate to be rejected", decision.accepted)
        assertTrue(rejections.any { it.reason == "versionConflict" })
    }

    @Test
    fun `pickGeneric rejects speed tag mismatch when duration delta exceeds 2s`() {
        val query = TrackQuery(
            artist = "CHASHKAKEFIRA",
            title = "MONTAGEM CANTANDO - Super Slowed",
            durationMs = 108_000L,
        )
        val candidate = Candidate(
            id = "yt-dur",
            title = "MONTAGEM CANTANDO",
            artists = listOf("CHASHKAKEFIRA"),
            durationSec = 112L,
        )
        val rejections = mutableListOf<SpotifySearchScorer.CandidateRejectInfo>()

        val decision = scorer.pickGeneric(
            track = query,
            candidates = listOf(candidate),
            titleOf = { it.title },
            artistsOf = { it.artists },
            durationMsOf = { it.durationSec * 1000L },
            idOf = { it.id },
            onCandidateRejected = { rejections.add(it) },
        )

        assertNull("Expected candidate with 4s delta to be rejected", decision.accepted)
        assertTrue(rejections.any { it.reason == "versionConflict" })
    }

    @Test
    fun `pickGeneric rejects speed tag mismatch when artist does not match`() {
        val query = TrackQuery(
            artist = "CHASHKAKEFIRA",
            title = "MONTAGEM CANTANDO - Super Slowed",
            durationMs = 108_000L,
        )
        val candidate = Candidate(
            id = "yt-artist",
            title = "MONTAGEM CANTANDO",
            artists = listOf("CompletelyDifferentArtist"),
            durationSec = 109L,
        )
        val rejections = mutableListOf<SpotifySearchScorer.CandidateRejectInfo>()

        val decision = scorer.pickGeneric(
            track = query,
            candidates = listOf(candidate),
            titleOf = { it.title },
            artistsOf = { it.artists },
            durationMsOf = { it.durationSec * 1000L },
            idOf = { it.id },
            onCandidateRejected = { rejections.add(it) },
        )

        assertNull("Expected candidate with wrong artist to be rejected", decision.accepted)
        assertTrue(rejections.any { it.reason == "artist" })
    }
}
