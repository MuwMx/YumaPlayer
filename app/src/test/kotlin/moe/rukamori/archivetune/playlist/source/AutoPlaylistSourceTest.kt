/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist.source

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import moe.rukamori.archivetune.constants.HideYtmLikedSongsKey
import moe.rukamori.archivetune.constants.LikeSource
import moe.rukamori.archivetune.constants.SongSortType
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.download.DownloadUtil
import moe.rukamori.archivetune.utils.SyncUtils
import org.junit.Test

class AutoPlaylistSourceTest {
    @Test
    fun `liked playlist queries union likes (source = null) when HideYtmLikedSongsKey is false`() =
        runTest {
            val database = mockk<MusicDatabase>()
            val downloadUtil = mockk<DownloadUtil>(relaxed = true)
            val syncUtils = mockk<SyncUtils>(relaxed = true)
            val preferences = mockk<DataStore<Preferences>>()

            every { preferences.data } returns flowOf(emptyPreferences())
            every { database.likedSongs(SongSortType.CREATE_DATE, true, false, null) } returns flowOf(emptyList())

            val source = AutoPlaylistSource("liked", database, downloadUtil, syncUtils, preferences)
            source.observe().first()

            verify(exactly = 1) { database.likedSongs(SongSortType.CREATE_DATE, true, false, null) }
        }

    @Test
    fun `liked playlist restricts to Spotify likes when HideYtmLikedSongsKey is true`() =
        runTest {
            val database = mockk<MusicDatabase>()
            val downloadUtil = mockk<DownloadUtil>(relaxed = true)
            val syncUtils = mockk<SyncUtils>(relaxed = true)
            val preferences = mockk<DataStore<Preferences>>()

            every { preferences.data } returns flowOf(preferencesOf(HideYtmLikedSongsKey to true))
            every {
                database.likedSongs(SongSortType.CREATE_DATE, true, false, LikeSource.SPOTIFY)
            } returns flowOf(emptyList())

            val source = AutoPlaylistSource("liked", database, downloadUtil, syncUtils, preferences)
            source.observe().first()

            verify(exactly = 1) { database.likedSongs(SongSortType.CREATE_DATE, true, false, LikeSource.SPOTIFY) }
        }
}
