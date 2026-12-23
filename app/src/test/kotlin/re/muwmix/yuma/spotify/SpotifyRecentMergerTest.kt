// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.spotify

import org.junit.Assert.assertEquals
import org.junit.Test
import re.muwmix.yuma.db.entities.AlbumEntity
import re.muwmix.yuma.db.entities.Event
import re.muwmix.yuma.db.entities.EventWithSong
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.db.entities.SongEntity
import re.muwmix.yuma.db.entities.SpotifyMatchEntity
import re.muwmix.yuma.spotify.models.SpotifySimpleArtist
import re.muwmix.yuma.spotify.models.SpotifyTrack
import java.time.LocalDateTime

class SpotifyRecentMergerTest {

    @Test
    fun `deduplicates by spotify id keeping newer timestamp`() {
        val older = timed(track("id-1", "Old Name", "Artist"), 1_000L)
        val newer = timed(track("id-1", "New Name", "Artist"), 2_000L)

        val merged = mergeRecentTracks(listOf(older), listOf(newer))

        assertEquals(1, merged.size)
        assertEquals("New Name", merged.first().name)
    }

    @Test
    fun `falls back to normalized title and primary artist for duplicates`() {
        val local = timed(track("id-1", "Song (Remastered)!", "Artist"), 1_000L)
        val remote = timed(track("id-2", "  song ", "Artist"), 2_000L)

        val merged = mergeRecentTracks(listOf(local), listOf(remote))

        assertEquals(1, merged.size)
        assertEquals("id-2", merged.first().id)
    }

    @Test
    fun `sorts merged tracks by descending timestamp`() {
        val oldest = timed(track("id-1", "One", "A"), 1_000L)
        val middle = timed(track("id-2", "Two", "B"), 2_000L)
        val newest = timed(track("id-3", "Three", "C"), 3_000L)

        val merged = mergeRecentTracks(listOf(oldest, newest), listOf(middle))

        assertEquals(listOf("id-3", "id-2", "id-1"), merged.map { it.id })
    }

    @Test
    fun `handles local only and remote only inputs`() {
        val localTrack = timed(track("id-1", "Local", "A"), 1_000L)
        val remoteTrack = timed(track("id-2", "Remote", "B"), 2_000L)

        val localOnly = mergeRecentTracks(local = listOf(localTrack), remote = emptyList())
        val remoteOnly = mergeRecentTracks(local = emptyList(), remote = listOf(remoteTrack))

        assertEquals(listOf(localTrack.track), localOnly)
        assertEquals(listOf(remoteTrack.track), remoteOnly)
    }

    @Test
    fun `maps local recent cover art from song thumbnail and album fallback`() {
        val songThumbEvent =
            eventWithSong(
                songId = "yt-1",
                thumbnailUrl = "https://song-thumb",
                album =
                    AlbumEntity(
                        id = "album-1",
                        title = "Album One",
                        thumbnailUrl = "https://album-thumb",
                        songCount = 1,
                        duration = 1,
                    ),
            )
        val albumFallbackEvent =
            eventWithSong(
                songId = "yt-2",
                thumbnailUrl = null,
                album =
                    AlbumEntity(
                        id = "album-2",
                        title = "Album Two",
                        thumbnailUrl = "https://album-thumb-2",
                        songCount = 1,
                        duration = 1,
                    ),
            )
        val albumlessEvent =
            eventWithSong(
                songId = "yt-3",
                thumbnailUrl = "https://song-thumb-3",
                album = null,
            )
        val matches =
            listOf(
                match("spotify-1", "yt-1"),
                match("spotify-2", "yt-2"),
                match("spotify-3", "yt-3"),
            )

        val mapped = mapLocalRecentEvents(listOf(songThumbEvent, albumFallbackEvent, albumlessEvent)) { matches }

        assertEquals(3, mapped.size)
        assertEquals(listOf("https://song-thumb"), mapped[0].track.album?.images?.map { it.url })
        assertEquals(listOf("https://album-thumb-2"), mapped[1].track.album?.images?.map { it.url })
        assertEquals(listOf("https://song-thumb-3"), mapped[2].track.album?.images?.map { it.url })
    }

    private fun eventWithSong(
        songId: String,
        thumbnailUrl: String?,
        album: AlbumEntity?,
    ) = EventWithSong(
        event =
            Event(
                songId = songId,
                timestamp = LocalDateTime.of(2026, 1, 1, 12, 0),
                playTime = 1_000,
            ),
        song =
            Song(
                song = SongEntity(id = songId, title = "Song $songId", thumbnailUrl = thumbnailUrl),
                artists = emptyList(),
                album = album,
            ),
    )

    private fun match(spotifyId: String, youtubeId: String) =
        SpotifyMatchEntity(
            spotifyId = spotifyId,
            youtubeId = youtubeId,
            title = "",
            artist = "",
            matchScore = 1.0,
        )

    private fun timed(track: SpotifyTrack, timestampMs: Long) =
        TimedSpotifyTrack(track = track, timestampMs = timestampMs)

    private fun track(id: String, name: String, artist: String) =
        SpotifyTrack(
            id = id,
            name = name,
            artists = listOf(SpotifySimpleArtist(name = artist)),
        )
}
