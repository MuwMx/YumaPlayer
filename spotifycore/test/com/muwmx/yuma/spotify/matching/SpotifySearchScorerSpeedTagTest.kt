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

    @Test
    fun `pickByTokenOverlap rejects foreign CJK uploader when duration delta exceeds 2s`() {
        val query = TrackQuery(
            artist = "ICEDMANE, DYSMANE",
            title = "MONTAGEM NOCHE - Slowed",
            durationMs = 135_000L,
        )
        val candidate = Candidate(
            id = "yt-cjk-mismatch",
            title = "MONTAGEM NOCHE - Slowed",
            artists = listOf("菜小花"),
            durationSec = 140L,
        )
        val rejections = mutableListOf<SpotifySearchScorer.CandidateRejectInfo>()

        val decision = scorer.pickByTokenOverlap(
            track = query,
            candidates = listOf(candidate),
            titleOf = { it.title },
            artistsOf = { it.artists },
            durationMsOf = { it.durationSec * 1000L },
            idOf = { it.id },
            onCandidateRejected = { rejections.add(it) },
        )

        assertNull("Expected foreign CJK uploader with >2s duration delta to be rejected", decision)
        assertTrue(rejections.any { it.reason == "artist" })
    }

    @Test
    fun `pickGeneric rejects super sped up mismatch against normal and slowed tracks`() {
        val artist = "SomeArtist"
        val normalQuery = TrackQuery(artist = artist, title = "NIGHT RUN", durationMs = 120_000L)
        val slowedQuery = TrackQuery(artist = artist, title = "NIGHT RUN - Slowed", durationMs = 120_000L)
        val superSpedUp = Candidate(
            id = "yt-super-sped-up",
            title = "NIGHT RUN - Super Sped Up",
            artists = listOf(artist),
            durationSec = 120L,
        )

        val normalRejections = mutableListOf<SpotifySearchScorer.CandidateRejectInfo>()
        val normalDecision = scorer.pickGeneric(
            track = normalQuery,
            candidates = listOf(superSpedUp),
            titleOf = { it.title },
            artistsOf = { it.artists },
            durationMsOf = { it.durationSec * 1000L },
            idOf = { it.id },
            onCandidateRejected = { normalRejections.add(it) },
        )
        assertNull("Expected Super Sped Up vs normal to be rejected", normalDecision.accepted)
        assertTrue(normalRejections.any { it.reason == "versionConflict" })

        val slowedRejections = mutableListOf<SpotifySearchScorer.CandidateRejectInfo>()
        val slowedDecision = scorer.pickGeneric(
            track = slowedQuery,
            candidates = listOf(superSpedUp),
            titleOf = { it.title },
            artistsOf = { it.artists },
            durationMsOf = { it.durationSec * 1000L },
            idOf = { it.id },
            onCandidateRejected = { slowedRejections.add(it) },
        )
        assertNull("Expected Super Sped Up vs Slowed to be rejected", slowedDecision.accepted)
        assertTrue(slowedRejections.any { it.reason == "versionConflict" })
    }

    @Test
    fun `speed up mismatch against slowed or normal track is rejected with versionConflict`() {
        val artist = "SomeArtist"
        val speedUpCand = Candidate(
            id = "yt-speed-up",
            title = "NIGHT RUN - Speed Up",
            artists = listOf(artist),
            durationSec = 120L,
        )

        val slowedQuery = TrackQuery(artist = artist, title = "NIGHT RUN - Slowed", durationMs = 120_000L)
        val genericRejections = mutableListOf<SpotifySearchScorer.CandidateRejectInfo>()
        val genericDecision = scorer.pickGeneric(
            track = slowedQuery,
            candidates = listOf(speedUpCand),
            titleOf = { it.title },
            artistsOf = { it.artists },
            durationMsOf = { it.durationSec * 1000L },
            idOf = { it.id },
            onCandidateRejected = { genericRejections.add(it) },
        )
        assertNull("Expected Speed Up vs Slowed to be rejected", genericDecision.accepted)
        assertTrue(genericRejections.any { it.reason == "versionConflict" })

        val normalQuery = TrackQuery(artist = artist, title = "NIGHT RUN", durationMs = 120_000L)
        val overlapRejections = mutableListOf<SpotifySearchScorer.CandidateRejectInfo>()
        val overlapDecision = scorer.pickByTokenOverlap(
            track = normalQuery,
            candidates = listOf(speedUpCand),
            titleOf = { it.title },
            artistsOf = { it.artists },
            durationMsOf = { it.durationSec * 1000L },
            idOf = { it.id },
            onCandidateRejected = { overlapRejections.add(it) },
        )
        assertNull("Expected Speed Up vs normal to be rejected in token overlap", overlapDecision)
        assertTrue(overlapRejections.any { it.reason == "versionConflict" })
    }

    @Test
    fun `cross script artist match still passes when titleSim at least 0_92 and durDelta at most 2s`() {
        assertTrue(
            scorer.hasArtistEvidence(
                trackArtists = listOf("Kino"),
                candidateTitle = "Gruppa Krovi",
                candidateArtists = listOf("Кино"),
                titleSim = 0.95,
                durDelta = 2L,
            ),
        )

        val query = TrackQuery(
            artist = "Kino",
            title = "Gruppa Krovi",
            durationMs = 240_000L,
        )
        val candidate = Candidate(
            id = "yt-cross-script-ok",
            title = "Gruppa Krovi",
            artists = listOf("Кино"),
            durationSec = 242L,
        )
        val decision = scorer.pickByTokenOverlap(
            track = query,
            candidates = listOf(candidate),
            titleOf = { it.title },
            artistsOf = { it.artists },
            durationMsOf = { it.durationSec * 1000L },
            idOf = { it.id },
        )
        assertNotNull("Expected valid cross-script match within 2s to pass", decision)
        assertEquals("yt-cross-script-ok", decision?.accepted?.id)
    }
}
