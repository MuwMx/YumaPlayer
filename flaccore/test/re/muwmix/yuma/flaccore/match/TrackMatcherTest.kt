// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.flaccore.match

import re.muwmix.yuma.flaccore.model.TrackQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackMatcherTest {

    @Test
    fun `isrc match yields perfect score 1_0`() {
        val query = TrackQuery(artist = "Taylor Swift", title = "Cardigan", isrc = " USUG12002345 ")
        val candidate = CatalogTrack(id = "1", title = "Different Title", artist = "Unknown", isrc = "usug12002345")
        val ranked = TrackMatcher.ranked(query, listOf(candidate))
        assertEquals(1, ranked.size)
        assertEquals(1.0f, ranked[0].score, 0.001f)
    }

    @Test
    fun `blank isrc does not short-circuit scoring`() {
        val query = TrackQuery(artist = "Taylor Swift", title = "Cardigan", isrc = "  ")
        val candidate = CatalogTrack(id = "1", title = "Different Title", artist = "Unknown", isrc = "  ")
        assertTrue(TrackMatcher.ranked(query, listOf(candidate)).isEmpty())
    }

    @Test
    fun `diacritics fold to ascii in core and scoring`() {
        assertEquals("cafe del mar", TrackMatcher.core("Café del Mar"))
        assertEquals("beyonce - gutes", TrackMatcher.foldText("Beyoncé — Gütes"))
        assertEquals("hello", TrackMatcher.foldText("Ｈｅｌｌｏ"))

        val query = TrackQuery(artist = "José González", title = "Café del Mar", durationMs = 200000)
        val candidate = CatalogTrack(id = "1", title = "Cafe del Mar", artist = "Jose Gonzalez", durationMs = 200000)
        assertEquals(0.98f, TrackMatcher.score(query, candidate), 0.005f)
        assertTrue(TrackMatcher.ranked(query, listOf(candidate)).isNotEmpty())
    }

    @Test
    fun `feat credit in title is stripped from core and credited as artist`() {
        assertEquals("song title", TrackMatcher.core("Song Title (feat. Drake) - Remastered 2020"))
        assertEquals("song title", TrackMatcher.core("Song Title feat. Drake"))

        val queryWithFeat = TrackQuery(artist = "Lead Artist", title = "Midnight City (feat. Guest Star)", durationMs = 200000)
        val plainCandidate = CatalogTrack(id = "1", title = "Midnight City", artist = "Lead Artist", durationMs = 200000)
        assertTrue(TrackMatcher.score(queryWithFeat, plainCandidate) > 0.8f)
        assertTrue(TrackMatcher.ranked(queryWithFeat, listOf(plainCandidate)).isNotEmpty())

        val plainQuery = TrackQuery(artist = "Lead Artist", title = "Midnight City", durationMs = 200000)
        val candidateWithFeat = CatalogTrack(id = "2", title = "Midnight City (feat. Guest Star)", artist = "Lead Artist", durationMs = 200000)
        assertEquals(0.98f, TrackMatcher.score(plainQuery, candidateWithFeat), 0.005f)
    }

    @Test
    fun `topic suffix is stripped from artist`() {
        val query = TrackQuery(artist = "Lead Artist", title = "Midnight City", durationMs = 200000)
        val candidate = CatalogTrack(id = "1", title = "Midnight City", artist = "Lead Artist - Topic", durationMs = 200000)
        assertEquals(0.98f, TrackMatcher.score(query, candidate), 0.005f)
    }

    @Test
    fun `version words mismatch incurs penalty and falls below accept threshold`() {
        val query = TrackQuery(artist = "Daft Punk", title = "Get Lucky", durationMs = 248000)
        val original = CatalogTrack(id = "1", title = "Get Lucky", artist = "Daft Punk", durationMs = 248000)
        val scoreOriginal = TrackMatcher.score(query, original)

        for (altTitle in listOf("Get Lucky (Remix)", "Get Lucky (Live)", "Get Lucky (Sped Up)")) {
            val alt = CatalogTrack(id = "2", title = altTitle, artist = "Daft Punk", durationMs = 248000)
            assertTrue(altTitle, scoreOriginal - TrackMatcher.score(query, alt) >= 0.24f)
            assertTrue(altTitle, TrackMatcher.ranked(query, listOf(alt)).isEmpty())
        }
    }

    @Test
    fun `remix query prefers remix candidate over plain`() {
        val query = TrackQuery(artist = "Daft Punk", title = "Get Lucky (Remix)", durationMs = 248000)
        val remix = CatalogTrack(id = "r", title = "Get Lucky (Remix)", artist = "Daft Punk", durationMs = 248000)
        val plain = CatalogTrack(id = "p", title = "Get Lucky", artist = "Daft Punk", durationMs = 248000)
        val ranked = TrackMatcher.ranked(query, listOf(plain, remix))
        assertEquals(1, ranked.size)
        assertEquals("r", ranked[0].track.id)
    }

    @Test
    fun `edition mismatch incurs only the small penalty`() {
        val query = TrackQuery(artist = "Lead Artist", title = "Song Title (Explicit)", durationMs = 200000)
        val explicit = CatalogTrack(id = "1", title = "Song Title (Explicit)", artist = "Lead Artist", durationMs = 200000)
        val plain = CatalogTrack(id = "2", title = "Song Title", artist = "Lead Artist", durationMs = 200000)
        val explicitScore = TrackMatcher.score(query, explicit)
        val plainScore = TrackMatcher.score(query, plain)
        assertEquals(0.04f, explicitScore - plainScore, 0.002f)
        // a soft edition difference alone must not reject an otherwise exact match
        assertTrue(TrackMatcher.ranked(query, listOf(plain)).isNotEmpty())
    }

    @Test
    fun `duration scoring follows the gaussian curve`() {
        val query = TrackQuery(artist = "Lead Artist", title = "Midnight City", durationMs = 200000)
        fun candidate(durationMs: Long?) =
            CatalogTrack(id = "1", title = "Midnight City", artist = "Lead Artist", durationMs = durationMs)

        assertEquals(0.98f, TrackMatcher.score(query, candidate(200000)), 0.002f)
        assertEquals(0.98f, TrackMatcher.score(query, candidate(202500)), 0.002f)
        assertEquals(0.9092f, TrackMatcher.score(query, candidate(210000)), 0.002f)
        assertEquals(0.917f, TrackMatcher.score(query, candidate(null)), 0.002f)
        assertEquals(0.80f, TrackMatcher.score(query, candidate(225000)), 0.002f)
        assertEquals(0.80f, TrackMatcher.score(query, candidate(260000)), 0.002f)
    }

    @Test
    fun `lead artist carries most of the artist weight`() {
        assertEquals(1.0f, TrackMatcher.artistSimilarity(listOf("aaaa", "bbbb"), listOf("aaaa", "bbbb")), 0.001f)
        assertEquals(0.72f, TrackMatcher.artistSimilarity(listOf("aaaa", "bbbb"), listOf("aaaa")), 0.001f)
        assertEquals(0.28f, TrackMatcher.artistSimilarity(listOf("aaaa", "bbbb"), listOf("bbbb")), 0.001f)

        val query = TrackQuery(artist = "Aaaa, Bbbb", title = "Some Song", durationMs = 200000)
        val leadOnly = CatalogTrack(id = "1", title = "Some Song", artist = "Aaaa", durationMs = 200000)
        val guestOnly = CatalogTrack(id = "2", title = "Some Song", artist = "Bbbb", durationMs = 200000)
        assertTrue(TrackMatcher.ranked(query, listOf(leadOnly)).isNotEmpty())
        assertEquals(0f, TrackMatcher.score(query, guestOnly), 0.001f)
    }

    @Test
    fun `multi artist separators parse equivalently`() {
        val candidate = CatalogTrack(id = "1", title = "Some Song", artist = "Alpha Singer, Beta Rapper", durationMs = 200000)
        for (artist in listOf("Alpha Singer & Beta Rapper", "Alpha Singer × Beta Rapper", "Alpha Singer x Beta Rapper", "Alpha Singer feat. Beta Rapper")) {
            val query = TrackQuery(artist = artist, title = "Some Song", durationMs = 200000)
            assertEquals(artist, 0.98f, TrackMatcher.score(query, candidate), 0.005f)
        }
    }

    @Test
    fun `album match adds its small bonus`() {
        val query = TrackQuery(artist = "Lead Artist", title = "Midnight City", album = "Midnight Album", durationMs = 200000)
        val sameAlbum = CatalogTrack(id = "1", title = "Midnight City", artist = "Lead Artist", album = "Midnight Album", durationMs = 200000)
        val noAlbum = CatalogTrack(id = "2", title = "Midnight City", artist = "Lead Artist", durationMs = 200000)
        val otherAlbum = CatalogTrack(id = "3", title = "Midnight City", artist = "Lead Artist", album = "Totally Different Release", durationMs = 200000)
        val sameScore = TrackMatcher.score(query, sameAlbum)
        val noAlbumScore = TrackMatcher.score(query, noAlbum)
        val otherScore = TrackMatcher.score(query, otherAlbum)
        assertTrue(sameScore > noAlbumScore)
        assertTrue(noAlbumScore > otherScore)
        assertTrue(sameScore - otherScore > 0.03f)
    }

    @Test
    fun `hard cutoffs reject weak title and weak artist matches`() {
        val query = TrackQuery(artist = "Alpha Singer", title = "Blinding Lights", durationMs = 200000)
        val wrongTitle = CatalogTrack(id = "1", title = "Completely Other Song", artist = "Alpha Singer", durationMs = 200000)
        val wrongArtist = CatalogTrack(id = "2", title = "Blinding Lights", artist = "Zzzz Qqqq", durationMs = 200000)
        assertEquals(0f, TrackMatcher.score(query, wrongTitle), 0.001f)
        assertEquals(0f, TrackMatcher.score(query, wrongArtist), 0.001f)
    }

    @Test
    fun `title similarity handles exact, empty and typo cases`() {
        assertEquals(0f, TrackMatcher.titleSimilarity("", "some song"), 0.001f)
        assertEquals(1.0f, TrackMatcher.titleSimilarity("some song", "some song"), 0.001f)
        assertTrue(TrackMatcher.titleSimilarity("blinding lights", "blinding light") > 0.8f)
        assertTrue(TrackMatcher.titleSimilarity("some song", "some song tonight") > 0.5f)
    }

    @Test
    fun `core strips catalog decorations`() {
        assertEquals("song", TrackMatcher.core("Song - Official Video"))
        assertEquals("song", TrackMatcher.core("Song (Official Audio)"))
        assertEquals("song", TrackMatcher.core("Song [Deluxe Edition]"))
        assertEquals("song", TrackMatcher.core("Song - Remastered 2020"))
    }

    @Test
    fun `ranked filters out low confidence and sorts descending`() {
        val query = TrackQuery(artist = "The Weeknd", title = "Blinding Lights", durationMs = 200000)
        val good = CatalogTrack(id = "1", title = "Blinding Lights", artist = "The Weeknd", durationMs = 200000)
        val slightlyOffDuration = CatalogTrack(id = "2", title = "Blinding Lights", artist = "The Weeknd", durationMs = 205000)
        val bad = CatalogTrack(id = "3", title = "Completely Other Song", artist = "Another Artist", durationMs = 120000)

        val ranked = TrackMatcher.ranked(query, listOf(bad, slightlyOffDuration, good))
        assertEquals(2, ranked.size)
        assertEquals("1", ranked[0].track.id)
        assertEquals("2", ranked[1].track.id)
        assertTrue(ranked[0].score >= ranked[1].score)
        assertEquals("1", TrackMatcher.best(query, listOf(bad, slightlyOffDuration, good))?.track?.id)
    }
}
