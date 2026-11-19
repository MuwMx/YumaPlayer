/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.shared

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import moe.rukamori.archivetune.data.repository.PlaylistBadgeRepositoryImpl
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.SpotifyMatchEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistBadgeStateHolderTest {
    private fun badges(
        liked: Set<String> = emptySet(),
        inLibrary: Set<String> = emptySet(),
        spotifyLiked: Set<String> = emptySet(),
        matches: Map<String, String> = emptyMap(),
    ) = PlaylistBadgesState(liked, inLibrary, spotifyLiked, matches)

    @Test
    fun `union liked and in-library membership key on the song id`() {
        val state = badges(liked = setOf("a"), inLibrary = setOf("b"))
        assertTrue(state.isLiked("a"))
        assertFalse(state.isLiked("b"))
        assertTrue(state.isInLibrary("b"))
        assertFalse(state.isInLibrary("a"))
    }

    @Test
    fun `spotify heart shows for a placeholder-id like row`() {
        val state = badges(spotifyLiked = setOf("spotify:raw1"))
        assertTrue(state.isSpotifyLiked("raw1"))
    }

    @Test
    fun `spotify heart shows for a spotify-track-prefixed like row`() {
        val state = badges(spotifyLiked = setOf("spotify:track:raw1"))
        assertTrue(state.isSpotifyLiked("raw1"))
    }

    @Test
    fun `spotify heart bridges the raw id to a liked resolved youtube id`() {
        val state =
            badges(
                spotifyLiked = setOf("ytVideo1"),
                matches = mapOf("raw1" to "ytVideo1"),
            )
        assertTrue(state.isSpotifyLiked("raw1"))
    }

    @Test
    fun `spotify heart bridges prefixed match keys too`() {
        val state =
            badges(
                spotifyLiked = setOf("ytVideo1"),
                matches = mapOf("spotify:track:raw1" to "ytVideo1"),
            )
        assertTrue(state.isSpotifyLiked("raw1"))
    }

    @Test
    fun `no heart when the matched youtube song is not spotify-liked`() {
        val state = badges(matches = mapOf("raw1" to "ytVideo1"))
        assertFalse(state.isSpotifyLiked("raw1"))
    }

    @Test
    fun `no heart without any like or match`() {
        val state = badges()
        assertFalse(state.isSpotifyLiked("raw1"))
        assertFalse(state.isSpotifyLiked(""))
    }

    @Test
    fun `repository skips spotify_match queries when no spotify tracks are visible`() =
        runTest {
            val database = mockk<MusicDatabase>()
            every { database.likedSongIds() } returns flowOf(listOf("yt1"))
            every { database.librarySongIds() } returns flowOf(listOf("yt2"))
            every { database.spotifyLikedSongIds() } returns flowOf(emptyList())

            val repo = PlaylistBadgeRepositoryImpl(database)
            val snapshot = repo.observeBadges(MutableStateFlow(emptySet())).first()

            assertEquals(setOf("yt1"), snapshot.likedIds)
            assertEquals(setOf("yt2"), snapshot.inLibraryIds)
            assertTrue(snapshot.matchBySpotifyId.isEmpty())
            verify(exactly = 0) { database.spotifyMatchesByIdsFlow(any()) }
        }

    @Test
    fun `repository scopes spotify_match queries to visible spotify ids`() =
        runTest {
            val database = mockk<MusicDatabase>()
            every { database.likedSongIds() } returns flowOf(emptyList())
            every { database.librarySongIds() } returns flowOf(emptyList())
            every { database.spotifyLikedSongIds() } returns flowOf(listOf("ytResolved"))
            every { database.spotifyMatchesByIdsFlow(listOf("raw1", "spotify:track:raw1")) } returns
                flowOf(
                    listOf(
                        SpotifyMatchEntity(
                            spotifyId = "raw1",
                            youtubeId = "ytResolved",
                            title = "T",
                            artist = "A",
                            matchScore = 1.0,
                        ),
                    ),
                )

            val repo = PlaylistBadgeRepositoryImpl(database)
            val snapshot = repo.observeBadges(MutableStateFlow(setOf("raw1"))).first()
            val state = PlaylistBadgesState.fromSnapshot(snapshot)

            assertTrue(state.isSpotifyLiked("raw1"))
            verify(exactly = 1) { database.spotifyMatchesByIdsFlow(listOf("raw1", "spotify:track:raw1")) }
        }
}
