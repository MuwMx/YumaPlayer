/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist.source

import moe.rukamori.archivetune.constants.PlaylistSongSortType
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.db.entities.SongEntity
import moe.rukamori.archivetune.innertube.models.Album
import moe.rukamori.archivetune.innertube.models.Artist
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.spotify.models.SpotifySimpleAlbum
import moe.rukamori.archivetune.spotify.models.SpotifySimpleArtist
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistTracksSourceTest {
    @Test
    fun `room source exposes the full capability set`() {
        val caps = PlaylistCapabilities.Room
        assertTrue(caps.editable)
        assertTrue(caps.reorderable)
        assertTrue(caps.sortable)
        assertTrue(caps.swipeDelete)
        assertTrue(caps.supportsDownload)
        assertFalse(caps.paginated)
    }

    @Test
    fun `innertube source is paginated and downloadable but not editable`() {
        val caps = PlaylistCapabilities.InnerTube
        assertTrue(caps.paginated)
        assertTrue(caps.supportsDownload)
        assertFalse(caps.editable)
        assertFalse(caps.reorderable)
        assertFalse(caps.sortable)
        assertFalse(caps.swipeDelete)
    }

    @Test
    fun `spotify source is read-only and non-paginated`() {
        val caps = PlaylistCapabilities.Spotify
        assertFalse(caps.paginated)
        assertFalse(caps.editable)
        assertFalse(caps.sortable)
        assertFalse(caps.supportsDownload)
    }

    @Test
    fun `auto source sorts and downloads but never reorders`() {
        val caps = PlaylistCapabilities.Auto
        assertTrue(caps.sortable)
        assertTrue(caps.supportsDownload)
        assertFalse(caps.reorderable)
        assertFalse(caps.swipeDelete)
        assertFalse(caps.paginated)
    }

    @Test
    fun `cache source sorts but never edits or reorders`() {
        val caps = PlaylistCapabilities.Cache
        assertTrue(caps.sortable)
        assertFalse(caps.editable)
        assertFalse(caps.reorderable)
        assertFalse(caps.paginated)
        assertFalse(caps.swipeDelete)
        assertFalse(caps.supportsDownload)
    }

    @Test
    fun `top source is read-only, downloadable, and shows track numbers`() {
        val caps = PlaylistCapabilities.Top
        assertFalse(caps.editable)
        assertFalse(caps.reorderable)
        assertFalse(caps.sortable)
        assertFalse(caps.paginated)
        assertFalse(caps.swipeDelete)
        assertTrue(caps.supportsDownload)
        assertTrue(caps.showsTrackNumbers)
    }

    @Test
    fun `playlistTrack wraps the origin item inside PlaylistTrackOrigin`() {
        val songItem =
            SongItem(
                id = "v1",
                title = "Song",
                artists = listOf(Artist(name = " Artist ", id = null)),
                album = Album(name = "A", id = "alb"),
                duration = 61,
                thumbnail = "t.jpg",
                explicit = true,
            )
        val track = songItem.toPlaylistTrack()
        assertEquals("v1", track.id)
        assertEquals("Song", track.title)
        assertEquals(listOf(" Artist "), track.artists)
        assertEquals(61_000L, track.durationMs)
        assertEquals("t.jpg", track.thumbnailUrl)
        assertTrue(track.explicit)
        assertTrue(track.origin is PlaylistTrackOrigin.Online)
        assertSame(songItem, (track.origin as PlaylistTrackOrigin.Online).songItem)
    }

    @Test
    fun `song mappers emit typed Auto and Top origins`() {
        val song =
            Song(
                song =
                    SongEntity(
                        id = "s1",
                        title = "Title",
                        duration = 30,
                        thumbnailUrl = "u.jpg",
                        explicit = false,
                    ),
                artists = emptyList(),
            )
        val autoTrack = song.toAutoPlaylistTrack()
        assertEquals("s1", autoTrack.id)
        assertEquals(30_000L, autoTrack.durationMs)
        assertTrue(autoTrack.origin is PlaylistTrackOrigin.Auto)
        assertSame(song, (autoTrack.origin as PlaylistTrackOrigin.Auto).song)

        val topTrack = song.toTopPlaylistTrack()
        assertTrue(topTrack.origin is PlaylistTrackOrigin.Top)
        assertSame(song, (topTrack.origin as PlaylistTrackOrigin.Top).song)
    }

    @Test
    fun `spotify mapper reads album art and clamps zero durations`() {
        val spotifyTrack =
            SpotifyTrack(
                id = "sp1",
                name = "Track",
                artists = listOf(SpotifySimpleArtist(name = "Artist")),
                album = SpotifySimpleAlbum(name = "Album"),
                durationMs = 0,
            )
        val track = spotifyTrack.toPlaylistTrack()
        assertEquals("sp1", track.id)
        assertNull(track.durationMs)
        assertNull(track.thumbnailUrl)
        assertTrue(track.origin is PlaylistTrackOrigin.Spotify)
        assertSame(spotifyTrack, (track.origin as PlaylistTrackOrigin.Spotify).track)
    }

    @Test
    fun `unsupported operations on read-only sources fail instead of throwing`() =
        kotlinx.coroutines.test.runTest {
            val database: moe.rukamori.archivetune.db.MusicDatabase = io.mockk.mockk(relaxed = true)
            val source = TopPlaylistSource("10", database)
            assertTrue(source.reorder(0, 1).isFailure)
            assertTrue(source.removeSong(0).isFailure)
            assertTrue(source.setSort(PlaylistSongSortType.NAME, false).isFailure)
            assertTrue(source.loadMore().isSuccess)
        }

    @Test
    fun `setSort on read-only sources never crashes and stays a failure`() =
        kotlinx.coroutines.test.runTest {
            val database: moe.rukamori.archivetune.db.MusicDatabase = io.mockk.mockk(relaxed = true)
            val source = TopPlaylistSource("10", database)
            assertTrue(source.setSort(PlaylistSongSortType.NAME, true).isFailure)
        }
}
