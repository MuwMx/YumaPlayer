/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist.source

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.Artist
import moe.rukamori.archivetune.innertube.models.PlaylistItem
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.pages.PlaylistPage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

class InnerTubePlaylistSourceTest {
    private val database: MusicDatabase = mockk(relaxed = true)

    @Before
    fun setUp() {
        mockkObject(YouTube)
        every { database.playlistByBrowseId(any()) } returns flowOf(null)
        coEvery { database.getBlockedArtistIds() } returns emptyList()
    }

    @After
    fun tearDown() {
        unmockkObject(YouTube)
    }

    private fun samplePage(
        title: String = "Mix",
        continuation: String? = null,
    ): PlaylistPage =
        PlaylistPage(
            playlist =
                PlaylistItem(
                    id = "VL123",
                    title = title,
                    author = Artist(name = "Channel", id = "UC1"),
                    songCountText = "1 song",
                    thumbnail = "https://example.com/art.jpg",
                    playEndpoint = null,
                    shuffleEndpoint = null,
                    radioEndpoint = null,
                ),
            songs =
                listOf(
                    SongItem(
                        id = "vid1",
                        title = "Track 1",
                        artists = listOf(Artist(name = "A1", id = "ar1")),
                        album = null,
                        duration = 180,
                        thumbnail = "https://example.com/t1.jpg",
                        explicit = false,
                        setVideoId = "set1",
                    ),
                ),
            songsContinuation = continuation,
            continuation = null,
        )

    @Test
    fun `ensureLoaded returns failure on network error and retries on next call`() =
        runTest {
            coEvery { YouTube.playlist("VL123") } returnsMany
                listOf(
                    Result.failure(IOException("offline")),
                    Result.success(samplePage("Recovered")),
                )

            val source = InnerTubePlaylistSource("VL123", database)

            val firstResult = source.ensureLoaded()
            assertTrue(firstResult.isFailure)
            assertEquals("offline", firstResult.exceptionOrNull()?.message)
            val failedSnapshot = source.observe().first()
            assertEquals("offline", failedSnapshot.error)
            assertTrue(failedSnapshot.tracks.isEmpty())

            val retryResult = source.ensureLoaded()
            assertTrue(retryResult.isSuccess)
            val recoveredSnapshot = source.observe().first()
            assertNull(recoveredSnapshot.error)
            assertEquals("Recovered", recoveredSnapshot.header?.title)
            assertEquals(1, recoveredSnapshot.tracks.size)
            coVerify(exactly = 2) { YouTube.playlist("VL123") }
        }

    @Test
    fun `ensureLoaded skips redundant network call after initial success`() =
        runTest {
            coEvery { YouTube.playlist("VL123") } returns Result.success(samplePage())

            val source = InnerTubePlaylistSource("VL123", database)
            assertTrue(source.ensureLoaded().isSuccess)
            assertTrue(source.ensureLoaded().isSuccess)

            coVerify(exactly = 1) { YouTube.playlist("VL123") }
        }

    @Test
    fun `loadMore failure preserves loaded tracks and keeps continuation for retry`() =
        runTest {
            coEvery { YouTube.playlist("VL123") } returns Result.success(samplePage(continuation = "token1"))
            coEvery { YouTube.playlistContinuation("token1", "VL123") } returns Result.failure(IOException("timeout"))

            val source = InnerTubePlaylistSource("VL123", database)
            assertTrue(source.ensureLoaded().isSuccess)

            val moreResult = source.loadMore()
            assertTrue(moreResult.isFailure)

            val snapshot = source.observe().first()
            assertEquals(1, snapshot.tracks.size)
            assertNull(snapshot.error)
            assertTrue(snapshot.hasContinuation)
        }
}
