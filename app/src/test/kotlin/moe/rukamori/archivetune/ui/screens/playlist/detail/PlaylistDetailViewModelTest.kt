/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.lifecycle.SavedStateHandle
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.Playlist
import moe.rukamori.archivetune.db.entities.PlaylistEntity
import moe.rukamori.archivetune.downloads.DownloadRepository
import moe.rukamori.archivetune.playlist.source.PlaylistBadgeRepository
import moe.rukamori.archivetune.playlist.source.PlaylistBadgeSnapshot
import moe.rukamori.archivetune.playlist.source.PlaylistCoverPermissionManager
import moe.rukamori.archivetune.playlist.source.PlaylistSourceFactory
import moe.rukamori.archivetune.playlist.source.PlaylistTrackActionsRepository
import moe.rukamori.archivetune.playlist.source.RoomPlaylistSource
import moe.rukamori.archivetune.utils.SyncUtils
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaylistDetailViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `updateCover and deletePlaylist intents delegate to domain interfaces without Context`() =
        runTest(testDispatcher) {
            val database = mockk<MusicDatabase>(relaxed = true)
            val syncUtils = mockk<SyncUtils>(relaxed = true)
            val coverPermissionManager = mockk<PlaylistCoverPermissionManager>(relaxed = true)
            val downloadRepository = mockk<DownloadRepository>(relaxed = true)
            val badgeRepository = mockk<PlaylistBadgeRepository>()
            val trackActionsRepository = mockk<PlaylistTrackActionsRepository>(relaxed = true)

            val playlistRow =
                Playlist(
                    playlist = PlaylistEntity(id = "p1", name = "My List", isEditable = true, thumbnailUrl = "content://old"),
                    songCount = 0,
                    songThumbnails = emptyList(),
                )
            every { database.playlist("p1") } returns MutableStateFlow(playlistRow)
            every { database.playlistSongs("p1") } returns MutableStateFlow(emptyList())
            coEvery { database.getPlaylistById("p1") } returns playlistRow
            every { badgeRepository.observeBadges(any()) } returns flowOf(PlaylistBadgeSnapshot())

            val roomSource =
                RoomPlaylistSource(
                    playlistId = "p1",
                    database = database,
                    syncUtils = syncUtils,
                    coverPermissionManager = coverPermissionManager,
                    downloadRepository = downloadRepository,
                )
            val factory = mockk<PlaylistSourceFactory>()
            every { factory.sourceFor("local_playlist", "p1") } returns roomSource

            val viewModel =
                PlaylistDetailViewModel(
                    savedStateHandle =
                        SavedStateHandle(
                            mapOf(
                                PLAYLIST_DETAIL_ROUTE_KEY to "local_playlist",
                                "playlistId" to "p1",
                            ),
                        ),
                    sourceFactory = factory,
                    badgeRepository = badgeRepository,
                    trackActionsRepository = trackActionsRepository,
                )
            advanceUntilIdle()

            assertEquals("My List", viewModel.uiState.value.localPlaylistName)
            assertEquals(true, viewModel.uiState.value.editable)

            viewModel.onIntent(PlaylistDetailUiIntent.UpdateCover("content://new-cover"))
            advanceUntilIdle()

            coVerify(exactly = 1) { coverPermissionManager.persistReadGrant("content://new-cover") }
            coVerify(exactly = 1) { coverPermissionManager.releaseReadGrant("content://old") }

            viewModel.onIntent(PlaylistDetailUiIntent.DeletePlaylist)
            val effect = viewModel.effects.first()
            assertTrue(effect is PlaylistDetailUiEffect.PlaylistDeleted)
        }
}
