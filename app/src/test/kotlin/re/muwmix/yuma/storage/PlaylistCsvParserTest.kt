/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringReader

class PlaylistCsvParserTest {
    private val expected =
        listOf(
            "Bohemian Rhapsody" to listOf("Queen"),
            "Under Pressure, Live" to listOf("Queen", "David Bowie"),
        )

    private fun parse(csv: String): List<Pair<String, List<String>>> =
        parsePlaylistCsv(StringReader(csv)).map { song ->
            song.song.title to song.artists.map { it.name }
        }

    @Test
    fun exportify() {
        val csv =
            "\uFEFF\"Track URI\",\"Track Name\",\"Album Name\",\"Artist Name(s)\",\"Release Date\"\n" +
                "\"spotify:track:1\",\"Bohemian Rhapsody\",\"A Night at the Opera\",\"Queen\",\"1975-11-21\"\n" +
                "\"spotify:track:2\",\"Under Pressure, Live\",\"Hot Space\",\"Queen;David Bowie\",\"1982-05-21\"\n"

        assertEquals(expected, parse(csv))
    }

    @Test
    fun tuneMyMusic() {
        val csv =
            "Track name,Artist name,Album,Playlist name,Type,ISRC,Spotify - id\r\n" +
                "Bohemian Rhapsody,Queen,A Night at the Opera,Rock,Playlist,GBUM71029604,1\r\n" +
                "\"Under Pressure, Live\",Queen;David Bowie,Hot Space,Rock,Playlist,GBUM71029605,2\r\n"

        assertEquals(expected, parse(csv))
    }

    @Test
    fun googleTakeout() {
        val songsCsv =
            "Video ID,Song Title,Album Title,Artist Name 1,Artist Name 2\n" +
                "fJ9rUzIMcZQ,Bohemian Rhapsody,A Night at the Opera,Queen,\n"
        val olderSongsCsv =
            "Song URL,Song Title,Album Title,Artist Names\n" +
                "https://music.youtube.com/watch?v=fJ9rUzIMcZQ,Bohemian Rhapsody,A Night at the Opera,Queen\n"

        assertEquals(expected.take(1), parse(songsCsv))
        assertEquals(expected.take(1), parse(olderSongsCsv))
    }

    @Test
    fun titleAndArtistHeaderInAnyOrder() {
        val csv = "Artist,Title\nQueen,Bohemian Rhapsody\nQueen|David Bowie,\"Under Pressure, Live\"\n"

        assertEquals(expected, parse(csv))
    }

    @Test
    fun withoutHeaderTheFirstTwoColumnsAreUsed() {
        val csv = "Bohemian Rhapsody,Queen,A Night at the Opera\n\n\"Under Pressure, Live\",Queen;David Bowie\n"

        assertEquals(expected, parse(csv))
        assertTrue(parse("").isEmpty())
    }
}
