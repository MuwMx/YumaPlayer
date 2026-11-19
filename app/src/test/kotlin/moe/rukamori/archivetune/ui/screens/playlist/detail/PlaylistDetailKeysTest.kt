/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import moe.rukamori.archivetune.db.entities.PlaylistSong
import moe.rukamori.archivetune.db.entities.PlaylistSongMap
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.db.entities.SongEntity
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.playlist.source.toAutoPlaylistTrack
import moe.rukamori.archivetune.playlist.source.toPlaylistTrack
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PlaylistDetailKeysTest {
    private fun localTrack(
        mapId: Int,
        songId: String,
    ) = PlaylistSong(
        map = PlaylistSongMap(id = mapId, playlistId = "p1", songId = songId, position = 0),
        song = Song(song = SongEntity(id = songId, title = "Song $songId"), artists = emptyList()),
    ).toPlaylistTrack()

    private fun onlineTrack(
        videoId: String,
        setVideoId: String?,
    ) = SongItem(
        id = videoId,
        title = "YT $videoId",
        artists = emptyList(),
        album = null,
        duration = 120,
        thumbnail = "",
        explicit = false,
        setVideoId = setVideoId,
    ).toPlaylistTrack()

    private fun spotifyTrack(id: String) =
        SpotifyTrack(
            id = id,
            name = "SP $id",
            artists = emptyList(),
        ).toPlaylistTrack()

    @Test
    fun `local track keys remain stable when reordered`() {
        val a = localTrack(mapId = 101, songId = "sA")
        val b = localTrack(mapId = 202, songId = "sB")

        val before = playlistDetailTrackKeys(listOf(a, b))
        val after = playlistDetailTrackKeys(listOf(b, a))

        assertEquals(listOf<Any>(101, 202), before)
        assertEquals(listOf<Any>(202, 101), after)
    }

    @Test
    fun `online track keys use setVideoId when present and fall back to video id`() {
        val withSet = onlineTrack(videoId = "v1", setVideoId = "sv1")
        val withoutSet = onlineTrack(videoId = "v2", setVideoId = null)

        val keys = playlistDetailTrackKeys(listOf(withSet, withoutSet))
        assertEquals(listOf<Any>("sv1", "v2"), keys)
    }

    @Test
    fun `spotify duplicate tracks produce distinct keys while unique tracks stay index-independent`() {
        val t1 = spotifyTrack("abc")
        val t2 = spotifyTrack("def")
        val t1Dup = spotifyTrack("abc")

        val keys = playlistDetailTrackKeys(listOf(t1, t2, t1Dup))

        assertEquals("spotify_abc", keys[0])
        assertEquals("spotify_def", keys[1])
        assertEquals("spotify_abc_dup1", keys[2])
        assertNotEquals(keys[0], keys[2])

        // Moving unique track t2 before t1 keeps t2's key identical.
        val reordered = playlistDetailTrackKeys(listOf(t2, t1, t1Dup))
        assertEquals("spotify_def", reordered[0])
        assertEquals("spotify_abc", reordered[1])
        assertEquals("spotify_abc_dup1", reordered[2])
    }

    @Test
    fun `auto track keys stay stable across removals`() {
        val s1 = Song(song = SongEntity(id = "id1", title = "1"), artists = emptyList()).toAutoPlaylistTrack()
        val s2 = Song(song = SongEntity(id = "id2", title = "2"), artists = emptyList()).toAutoPlaylistTrack()

        val initial = playlistDetailTrackKeys(listOf(s1, s2))
        val afterDelete = playlistDetailTrackKeys(listOf(s2))

        assertEquals(initial[1], afterDelete[0])
    }
}
