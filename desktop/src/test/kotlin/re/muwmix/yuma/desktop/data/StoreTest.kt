/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import re.muwmix.yuma.innertube.models.Album
import re.muwmix.yuma.innertube.models.Artist
import re.muwmix.yuma.innertube.models.SongItem
import java.io.File

class StoreTest {
    private val store = DesktopStore()

    @Test
    fun `round trips settings accounts library history spotify and flac kv`() {
        store.resetAllData()

        val eq = EqualizerSettings.PRESETS.first { it.id == "rock" }
        val settings = DesktopSettings(
            onboardingCompleted = true,
            themeMode = "light",
            audioQuality = "AUTO",
            volume = 73,
            equalizer = EqualizerSettings(
                enabled = true,
                bands = eq.bands,
                presetId = eq.id,
                bassBoost = eq.bassBoost,
                preamp = -1.5f,
                limiter = false,
            ),
            syncFolder = "/tmp/yuma-sync",
            lastSyncAt = 123_456L,
        )
        store.saveSettings(settings)
        assertEquals(settings, store.loadSettings())

        val account = AccountSession(
            id = "yt-V123",
            name = "Cat",
            email = "cat@example.com",
            channelHandle = "@proudcat",
            cookie = "SAPISID=abc",
            visitorData = "visitor",
            dataSyncId = "V123",
        )
        val accounts = AccountsData(accounts = listOf(account), selectedId = account.id)
        store.saveAccounts(accounts)
        assertEquals(accounts, store.loadAccounts())

        val song = SongItem(
            id = "ytSong",
            title = "Song",
            artists = listOf(Artist("Artist", "artist-1")),
            album = Album("Album", "album-1"),
            duration = 201,
            thumbnail = "https://example.invalid/thumb.jpg",
            explicit = true,
        )
        val library = LibraryData(
            likedSongs = listOf(song),
            playlists = listOf(
                LocalPlaylist(id = "local-1", title = "Mix", songs = listOf(song), updatedAt = 999L),
                LocalPlaylist(id = "yt-PL1", title = "Remote", remote = true, youtubeId = "PL1"),
            ),
            recentSearches = listOf("kesariya"),
            queue = listOf(song),
            queueIndex = 0,
            shuffleOrder = listOf(0),
        )
        store.saveLibrary(library)
        val loadedLibrary = store.loadLibrary()
        assertEquals(listOf(song), loadedLibrary.likedSongs)
        assertEquals(library.playlists, loadedLibrary.playlists)
        assertEquals(library.recentSearches, loadedLibrary.recentSearches)
        assertEquals(0, loadedLibrary.queueIndex)

        val history = HistoryData(
            entries = listOf(
                HistoryEntry(
                    id = "h1",
                    videoId = "ytSong",
                    title = "Song",
                    artist = "Artist",
                    album = "Album",
                    thumbnail = "thumb",
                    playedAtMs = 1_700_000_000_000L,
                    listenedMs = 180_000L,
                    durationMs = 201_000L,
                    completed = true,
                ),
            ),
        )
        store.saveHistory(history)
        assertEquals(history, store.loadHistory())

        val spotify = SpotifySessionData(
            connected = true,
            username = "spotuser",
            displayName = "Spot User",
            credentialBase64 = "Y3JlZA==",
            accessToken = "token",
            accessTokenExpiresAtMs = 42L,
        )
        store.saveSpotify(spotify)
        assertEquals(spotify, store.loadSpotify())

        store.putFlacKv("session", "value")
        store.putFlacKv("session", "updated")
        store.putFlacKv("other", "x")
        assertEquals("updated", store.getFlacKv("session"))
        store.putFlacKv("other", null)
        assertEquals(null, store.getFlacKv("other"))

        val firstDeviceId = store.deviceId()
        assertTrue(firstDeviceId.startsWith("desktop-"))
        assertEquals(firstDeviceId, store.deviceId())
        assertTrue(store.dataSizeBytes() > 0)
    }

    @Test
    fun `recovers from corrupt settings file keeping a copy`() {
        store.resetAllData()
        val file = File(DesktopPaths.configDir, "settings.json")
        file.writeText("{ not valid json")
        val loaded = store.loadSettings()
        assertEquals(DesktopSettings(), loaded)
        val backups = DesktopPaths.configDir.listFiles()?.filter { it.name.startsWith("settings.json.corrupt-") }.orEmpty()
        assertTrue(backups.isNotEmpty())
        backups.forEach { it.delete() }
    }

    @Test
    fun `reset all data clears persisted files`() {
        store.saveSettings(DesktopSettings(volume = 33))
        store.saveHistory(HistoryData())
        store.resetAllData()
        assertEquals(DesktopSettings(), store.loadSettings())
        assertEquals(HistoryData(), store.loadHistory())
        assertFalse(File(DesktopPaths.dataDir, "library.json").exists())
        val leftovers = DesktopPaths.configDir.listFiles()?.filter { it.name.endsWith(".tmp") }.orEmpty()
        assertTrue(leftovers.isEmpty())
        assertNotNull(DesktopPaths.cacheDir)
    }
}
