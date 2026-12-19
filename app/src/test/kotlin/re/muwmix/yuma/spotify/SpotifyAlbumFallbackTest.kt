/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.spotify

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockkObject
import io.mockk.unmockkAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.innertube.models.Artist
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.pages.AlbumPage
import re.muwmix.yuma.innertube.pages.SearchResult
import re.muwmix.yuma.innertube.pages.SearchSummary
import re.muwmix.yuma.innertube.pages.SearchSummaryPage
import re.muwmix.yuma.spotify.matching.SpotifySearchScorer
import re.muwmix.yuma.spotify.matching.TrackMatcher
import re.muwmix.yuma.spotify.matching.TrackQuery
import re.muwmix.yuma.spotify.models.SpotifySimpleAlbum
import re.muwmix.yuma.spotify.models.SpotifySimpleArtist
import re.muwmix.yuma.spotify.models.SpotifyTrack
import java.io.IOException

class SpotifyAlbumFallbackTest {
    private val scorer = SpotifySearchScorer(TrackMatcher())

    @Before
    fun setUp() {
        mockkObject(YouTube)
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    private fun album(
        browseId: String,
        title: String,
        artist: String,
    ) = AlbumItem(
        browseId = browseId,
        playlistId = "OLAK5uy_$browseId",
        title = title,
        artists = listOf(Artist(name = artist, id = null)),
        thumbnail = "",
    )

    private fun song(
        id: String,
        title: String,
        artist: String,
        durationSec: Int,
    ) = SongItem(
        id = id,
        title = title,
        artists = listOf(Artist(name = artist, id = null)),
        duration = durationSec,
        thumbnail = "",
    )

    private fun decideFor(track: TrackQuery): (List<SongItem>) -> SpotifySearchScorer.CandidateDecision<SongItem>? =
        { candidates ->
            val strict =
                scorer.pickGeneric(
                    track = track,
                    candidates = candidates.filter { (it.duration ?: 0) > 0 },
                    titleOf = { it.title },
                    artistsOf = { it.artists.map { a -> a.name } },
                    durationMsOf = { (it.duration ?: 0) * 1000L },
                    explicitOf = { it.explicit },
                    idOf = { it.id },
                )
            if (strict.accepted != null) {
                strict
            } else {
                scorer.pickByTokenOverlap(
                    track = track,
                    candidates = candidates,
                    explicitOf = { it.explicit },
                    titleOf = { it.title },
                    artistsOf = { it.artists.map { a -> a.name } },
                    durationMsOf = { (it.duration ?: 0) * 1000L },
                    idOf = { it.id },
                ) ?: strict
            }
        }

    @Test
    fun `filters matching albums skips unrelated limits to 2 and picks song`() =
        runBlocking {
            val query =
                TrackQuery(
                    artist = "ICEDMANE, DYSMANE",
                    title = "MONTAGEM NOCHE",
                    album = "MONTAGEM NOCHE",
                    durationMs = 135_000L,
                )
            val candidates =
                listOf(
                    album("MPREb_foreign_cjk", "MONTAGEM NOCHE", "菜小花"),
                    album("MPREb_wrong_title", "Totally Different Album", "ICEDMANE"),
                    album("MPREb_match_1", "MONTAGEM NOCHE - Single", "ICEDMANE"),
                    album("MPREb_match_1", "MONTAGEM NOCHE - Single", "ICEDMANE"), // duplicate browseId
                    album("MPREb_match_2", "MONTAGEM NOCHE (Deluxe)", "DYSMANE"),
                    album("MPREb_match_3", "MONTAGEM NOCHE Vol 2", "ICEDMANE"),
                )
            val fetched = mutableListOf<String>()

            val decision =
                resolveFromAlbumCandidates(
                    albumCandidates = candidates,
                    trackTitle = query.title,
                    trackArtists = listOf("ICEDMANE", "DYSMANE"),
                    trackAlbum = query.album,
                    decide = decideFor(query),
                    fetchAlbumSongs = { browseId ->
                        fetched.add(browseId)
                        when (browseId) {
                            "MPREb_match_1" -> Result.success(listOf(song("yt-other", "Intro", "ICEDMANE", 60)))
                            "MPREb_match_2" -> Result.success(listOf(song("yt-target", "MONTAGEM NOCHE", "ICEDMANE", 135)))
                            else -> Result.success(listOf(song("yt-third", "MONTAGEM NOCHE", "ICEDMANE", 135)))
                        }
                    },
                )

            assertEquals(listOf("MPREb_match_1", "MPREb_match_2"), fetched)
            assertNotNull(decision?.accepted)
            assertEquals("yt-target", decision?.accepted?.id)
        }

    @Test
    fun `continues to next album when first album fetch fails`() =
        runBlocking {
            val query =
                TrackQuery(
                    artist = "ICEDMANE",
                    title = "MONTAGEM NOCHE",
                    album = "MONTAGEM NOCHE",
                    durationMs = 135_000L,
                )
            val candidates =
                listOf(
                    album("MPREb_fail", "MONTAGEM NOCHE", "ICEDMANE"),
                    album("MPREb_ok", "MONTAGEM NOCHE", "ICEDMANE"),
                )
            val fetched = mutableListOf<String>()

            val decision =
                resolveFromAlbumCandidates(
                    albumCandidates = candidates,
                    trackTitle = query.title,
                    trackArtists = listOf("ICEDMANE"),
                    trackAlbum = query.album,
                    decide = decideFor(query),
                    fetchAlbumSongs = { browseId ->
                        fetched.add(browseId)
                        if (browseId == "MPREb_fail") {
                            Result.failure(IOException("network error"))
                        } else {
                            Result.success(listOf(song("yt-recovered", "MONTAGEM NOCHE", "ICEDMANE", 135)))
                        }
                    },
                )

            assertEquals(listOf("MPREb_fail", "MPREb_ok"), fetched)
            assertEquals("yt-recovered", decision?.accepted?.id)
        }

    @Test
    fun `limits album fallback attempts to 2 even when more match`() =
        runBlocking {
            val query =
                TrackQuery(
                    artist = "Artist One",
                    title = "Track Alpha",
                    album = "Album Alpha",
                    durationMs = 180_000L,
                )
            val candidates =
                listOf(
                    album("MPREb_1", "Album Alpha", "Artist One"),
                    album("MPREb_2", "Album Alpha (Deluxe)", "Artist One"),
                    album("MPREb_3", "Album Alpha (Expanded)", "Artist One"),
                )
            val fetched = mutableListOf<String>()

            val decision =
                resolveFromAlbumCandidates(
                    albumCandidates = candidates,
                    trackTitle = query.title,
                    trackArtists = listOf("Artist One"),
                    trackAlbum = query.album,
                    decide = decideFor(query),
                    fetchAlbumSongs = { browseId ->
                        fetched.add(browseId)
                        Result.success(emptyList())
                    },
                )

            assertTrue(decision == null)
            assertEquals(2, fetched.size)
        }

    @Test
    fun `resolveToMetadata falls back to SUMMARY AlbumItem when song searches return empty`() =
        runBlocking {
            val targetAlbum = album("MPREb_summary", "Night Drive", "Synth Artist")
            val targetSong = song("yt-album-song", "Night Drive", "Synth Artist", 200)
            val track =
                SpotifyTrack(
                    id = "album-fallback-test-id",
                    name = "Night Drive",
                    artists = listOf(SpotifySimpleArtist(name = "Synth Artist")),
                    album = SpotifySimpleAlbum(name = "Night Drive"),
                    durationMs = 200_000,
                )

            coEvery { YouTube.search(any(), any()) } returns Result.success(SearchResult(items = emptyList(), continuation = null))
            coEvery { YouTube.search(any(), any(), any()) } returns Result.success(SearchResult(items = emptyList(), continuation = null))
            coEvery { YouTube.searchSummary(any()) } returns
                Result.success(SearchSummaryPage(summaries = listOf(SearchSummary(title = "Albums", items = listOf(targetAlbum)))))
            coEvery { YouTube.searchSummary(any(), any()) } returns
                Result.success(SearchSummaryPage(summaries = listOf(SearchSummary(title = "Albums", items = listOf(targetAlbum)))))
            coEvery { YouTube.album("MPREb_summary") } returns
                Result.success(AlbumPage(album = targetAlbum, songs = listOf(targetSong), otherVersions = emptyList()))

            val resolved = SpotifyPlaybackResolver.resolveToMetadata(track)

            assertNotNull(resolved)
            assertEquals("yt-album-song", resolved?.id)
            coVerify(exactly = 1) { YouTube.album("MPREb_summary") }
        }

    @Test
    fun `rejects instrumental album variant for slowed track and selects clean album`() {
        val candidates =
            listOf(
                album("MPREb_instrumental", "MONTAGEM ECLIPSE (Instrumental)", "Artist X"),
                album("MPREb_clean", "MONTAGEM ECLIPSE", "Artist X"),
            )

        val evaluations =
            evaluateAlbumCandidates(
                albumCandidates = candidates,
                trackTitle = "MONTAGEM ECLIPSE - Slowed",
                trackArtists = listOf("Artist X"),
                trackAlbum = "MONTAGEM ECLIPSE",
            )
        val byId = evaluations.associateBy { it.album.browseId }

        assertEquals("variantConflict:instrumental", byId["MPREb_instrumental"]?.reason)
        assertEquals(false, byId["MPREb_instrumental"]?.selected)
        assertEquals("selected", byId["MPREb_clean"]?.reason)
        assertEquals(true, byId["MPREb_clean"]?.selected)
        assertEquals(
            listOf("MPREb_clean"),
            filterMatchingAlbumCandidates(
                albumCandidates = candidates,
                trackTitle = "MONTAGEM ECLIPSE - Slowed",
                trackArtists = listOf("Artist X"),
                trackAlbum = "MONTAGEM ECLIPSE",
            ).map { it.browseId },
        )
    }

    @Test
    fun `allows instrumental album variant when spotify track title contains instrumental`() {
        val candidates =
            listOf(
                album("MPREb_instrumental", "MONTAGEM ECLIPSE (Instrumental)", "Artist X"),
            )

        val evaluations =
            evaluateAlbumCandidates(
                albumCandidates = candidates,
                trackTitle = "MONTAGEM ECLIPSE (Instrumental)",
                trackArtists = listOf("Artist X"),
                trackAlbum = "MONTAGEM ECLIPSE",
            )

        assertEquals(1, evaluations.size)
        assertEquals("selected", evaluations.single().reason)
        assertEquals(true, evaluations.single().selected)
    }
}
