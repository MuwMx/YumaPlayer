/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.spotify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import re.muwmix.yuma.spotify.matching.SpotifySearchScorer
import re.muwmix.yuma.spotify.matching.TrackMatcher
import re.muwmix.yuma.spotify.matching.TrackQuery
import re.muwmix.yuma.spotify.models.SpotifySimpleArtist
import re.muwmix.yuma.spotify.models.SpotifyTrack

class SpotifyCrossScriptMatchingTest {
    private val scorer = SpotifySearchScorer(TrackMatcher())

    @Test
    fun `cyrillic to latin artist matches when titleSim at least 0_92 and durDelta at most 2s`() {
        val query = TrackQuery(artist = "Kino", title = "Gruppa Krovi", durationMs = 240_000L)
        val candidate =
            SpotifyTrack(
                id = "yt-kino",
                name = "Gruppa Krovi",
                artists = listOf(SpotifySimpleArtist(name = "Кино")),
                durationMs = 242_000,
            )

        val decision =
            scorer.pickGeneric(
                track = query,
                candidates = listOf(candidate),
                titleOf = { it.name },
                artistsOf = { it.artists.map { artist -> artist.name } },
                durationMsOf = { it.durationMs.toLong() },
                idOf = { it.id },
            )
        assertNotNull(decision.accepted)
        assertEquals("yt-kino", decision.accepted?.id)
    }

    @Test
    fun `latin to cyrillic artist matches when titleSim at least 0_92 and durDelta at most 2s`() {
        val query = TrackQuery(artist = "Кино", title = "Спокойная ночь", durationMs = 360_000L)
        val candidate =
            SpotifyTrack(
                id = "yt-kino-2",
                name = "Спокойная ночь",
                artists = listOf(SpotifySimpleArtist(name = "Kino")),
                durationMs = 359_000,
            )

        assertEquals("yt-kino-2", scorer.pick(query, listOf(candidate)).accepted?.id)
    }

    @Test
    fun `cyrillic to latin artist rejects when durDelta exceeds 2s`() {
        val query = TrackQuery(artist = "Kino", title = "Gruppa Krovi", durationMs = 240_000L)
        val candidate =
            SpotifyTrack(
                id = "yt-kino-dur",
                name = "Gruppa Krovi",
                artists = listOf(SpotifySimpleArtist(name = "Кино")),
                durationMs = 243_000,
            )

        val rejected = mutableListOf<SpotifySearchScorer.CandidateRejectInfo>()
        val decision =
            scorer.pickGeneric(
                track = query,
                candidates = listOf(candidate),
                titleOf = { it.name },
                artistsOf = { it.artists.map { artist -> artist.name } },
                durationMsOf = { it.durationMs.toLong() },
                idOf = { it.id },
                onCandidateRejected = { rejected.add(it) },
            )
        assertNull(decision.accepted)
        assertEquals(1, rejected.size)
        assertEquals("artist", rejected.first().reason)
        assertEquals(3L, rejected.first().durDeltaSec)
    }

    @Test
    fun `cyrillic to latin artist rejects when titleSim is below 0_92`() {
        val query = TrackQuery(artist = "Kino", title = "Gruppa Krovi", durationMs = 240_000L)
        val candidate =
            SpotifyTrack(
                id = "yt-kino-title",
                name = "Gruppa X",
                artists = listOf(SpotifySimpleArtist(name = "Кино")),
                durationMs = 240_000,
            )

        val rejected = mutableListOf<SpotifySearchScorer.CandidateRejectInfo>()
        val decision =
            scorer.pickGeneric(
                track = query,
                candidates = listOf(candidate),
                titleOf = { it.name },
                artistsOf = { it.artists.map { artist -> artist.name } },
                durationMsOf = { it.durationMs.toLong() },
                idOf = { it.id },
                onCandidateRejected = { rejected.add(it) },
            )
        assertNull(decision.accepted)
        assertEquals(1, rejected.size)
        assertEquals("titleSim", rejected.first().reason)
        assertTrue(rejected.first().titleSim < 0.92)
    }

    @Test
    fun `mixed cyrillic and latin artist does not qualify as cross script`() {
        val query = TrackQuery(artist = "Кино Kino", title = "Gruppa Krovi", durationMs = 240_000L)
        val candidate =
            SpotifyTrack(
                id = "yt-other",
                name = "Gruppa Krovi",
                artists = listOf(SpotifySimpleArtist(name = "Someone Else")),
                durationMs = 240_000,
            )

        assertNull(scorer.pick(query, listOf(candidate)).accepted)
    }
}
