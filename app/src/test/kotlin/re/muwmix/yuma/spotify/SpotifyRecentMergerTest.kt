// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.spotify

import org.junit.Assert.assertEquals
import org.junit.Test
import re.muwmix.yuma.spotify.models.SpotifySimpleArtist
import re.muwmix.yuma.spotify.models.SpotifyTrack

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

    private fun timed(track: SpotifyTrack, timestampMs: Long) =
        TimedSpotifyTrack(track = track, timestampMs = timestampMs)

    private fun track(id: String, name: String, artist: String) =
        SpotifyTrack(
            id = id,
            name = name,
            artists = listOf(SpotifySimpleArtist(name = artist)),
        )
}
