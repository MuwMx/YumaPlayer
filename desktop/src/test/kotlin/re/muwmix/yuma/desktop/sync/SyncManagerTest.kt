/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import re.muwmix.yuma.desktop.data.DesktopPaths
import re.muwmix.yuma.desktop.data.DesktopSettings
import re.muwmix.yuma.desktop.data.EqualizerSettings
import re.muwmix.yuma.desktop.data.HistoryEntry
import re.muwmix.yuma.desktop.data.LocalPlaylist
import re.muwmix.yuma.desktop.data.SyncPayload
import re.muwmix.yuma.innertube.models.Artist
import re.muwmix.yuma.innertube.models.SongItem
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class SyncManagerTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun `folder sync pushes and merges remote payload`() {
        val dir = Files.createTempDirectory("yuma-sync-folder").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val settings = DesktopSettings(
                syncEnabled = true,
                syncFolder = dir.absolutePath,
                autoImportAndroidBackup = false,
                lanSyncEnabled = false,
                webDavUrl = "",
                lanPeerUrl = "",
                lastSyncAt = 0L,
            )
            var local = SyncPayload(
                deviceId = "dev-a",
                updatedAt = 10L,
                likedSongs = listOf(song("a")),
                playlists = listOf(LocalPlaylist(id = "local-1", title = "Local", songs = listOf(song("a")))),
                history = listOf(history("h1", "a")),
                equalizer = EqualizerSettings(enabled = true, bassBoost = 4f),
            )
            var appliedPreferences = false
            val pulledDevice = AtomicReference<String>()
            val syncedAt = AtomicLong(0L)
            val statuses = mutableListOf<String>()
            val manager = SyncManager(
                scope = scope,
                deviceId = "dev-a",
                getSettings = { settings },
                buildPayload = { local },
                pullApply = { payload, applyPreferences ->
                    pulledDevice.set(payload.deviceId)
                    appliedPreferences = applyPreferences
                    local = local.copy(
                        likedSongs = (local.likedSongs + payload.likedSongs).distinctBy { it.id },
                        playlists = (local.playlists + payload.playlists).distinctBy { it.id },
                        history = (local.history + payload.history).distinctBy { it.id },
                        equalizer = payload.equalizer ?: local.equalizer,
                    )
                },
                importBackup = { Result.failure(IllegalStateException("unused")) },
                onStatus = { statuses += it },
                onSynced = { syncedAt.set(it) },
            )

            runBlocking { manager.syncNow(forcePush = true) }
            val syncFile = File(dir, "yuma-sync.json")
            assertTrue(syncFile.exists())
            val pushed = json.decodeFromString<SyncPayload>(syncFile.readText())
            assertEquals("dev-a", pushed.deviceId)
            assertEquals(listOf("a"), pushed.likedSongs.map { it.id })
            assertEquals("Local", pushed.playlists.single().title)
            assertEquals(4f, pushed.equalizer!!.bassBoost)
            assertTrue(syncedAt.get() > 0L)
            assertTrue(statuses.last().startsWith("Synced"))

            // Another device writes to the shared folder; desktop pulls and merges it.
            val remote = SyncPayload(
                deviceId = "dev-b",
                updatedAt = System.currentTimeMillis() + 60_000L,
                likedSongs = listOf(song("b")),
                playlists = listOf(LocalPlaylist(id = "local-2", title = "Remote", songs = listOf(song("b")))),
                history = listOf(history("h2", "b")),
                equalizer = EqualizerSettings(enabled = true, bassBoost = 7f),
            )
            syncFile.writeText(json.encodeToString(remote))

            runBlocking { manager.syncNow() }
            assertEquals("dev-b", pulledDevice.get())
            assertTrue(appliedPreferences)
            assertEquals(7f, local.equalizer!!.bassBoost)
            val merged = json.decodeFromString<SyncPayload>(syncFile.readText())
            assertEquals(setOf("a", "b"), merged.likedSongs.map { it.id }.toSet())
            assertEquals(setOf("local-1", "local-2"), merged.playlists.map { it.id }.toSet())
            assertEquals(setOf("h1", "h2"), merged.history.map { it.id }.toSet())
            assertEquals("dev-a", merged.deviceId)
        } finally {
            scope.cancel()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `lan server serves payload and accepts phone push`() {
        val port = ServerSocket(0).use { it.localPort }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        var local = SyncPayload(deviceId = "dev-lan", updatedAt = 1L, likedSongs = listOf(song("x")))
        val latch = CountDownLatch(1)
        val pulled = AtomicReference<SyncPayload>()
        val settings = DesktopSettings(
            syncEnabled = false,
            autoImportAndroidBackup = false,
            lanSyncEnabled = true,
            lanSyncPort = port,
            webDavUrl = "",
            lanPeerUrl = "",
            lastSyncAt = 0L,
        )
        val manager = SyncManager(
            scope = scope,
            deviceId = "dev-lan",
            getSettings = { settings },
            buildPayload = { local.copy(deviceId = "dev-lan") },
            pullApply = { payload, _ ->
                pulled.set(payload)
                local = local.copy(likedSongs = (local.likedSongs + payload.likedSongs).distinctBy { it.id })
                latch.countDown()
            },
            importBackup = { Result.failure(IllegalStateException("unused")) },
            onStatus = {},
            onSynced = {},
        )
        try {
            runBlocking { manager.syncNow() }

            val getConn = (java.net.URI("http://127.0.0.1:$port/yuma/sync").toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 3_000
                readTimeout = 3_000
            }
            assertEquals(200, getConn.responseCode)
            val getBody = getConn.inputStream.bufferedReader().use { it.readText() }
            val served = json.decodeFromString<SyncPayload>(getBody)
            assertEquals("dev-lan", served.deviceId)
            assertEquals(listOf("x"), served.likedSongs.map { it.id })
            getConn.disconnect()

            val remote = SyncPayload(deviceId = "android-phone", updatedAt = 42L, likedSongs = listOf(song("y")))
            val postConn = (java.net.URI("http://127.0.0.1:$port/yuma/sync").toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 3_000
                readTimeout = 3_000
                setRequestProperty("Content-Type", "application/json")
            }
            postConn.outputStream.use { it.write(json.encodeToString(remote).toByteArray()) }
            assertEquals(200, postConn.responseCode)
            val postBody = postConn.inputStream.bufferedReader().use { it.readText() }
            assertTrue(postBody.contains("dev-lan"))
            postConn.disconnect()

            assertTrue("phone push was not applied", latch.await(4, TimeUnit.SECONDS))
            assertEquals("android-phone", pulled.get().deviceId)
            assertEquals("y", local.likedSongs.last().id)
        } finally {
            manager.stop()
            scope.cancel()
        }
    }

    @Test
    fun `auto import scans configured folder for backup files`() {
        val dir = Files.createTempDirectory("yuma-auto-backup").toFile()
        java.io.File(DesktopPaths.configDir, "last_android_import.txt").delete()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            // Android backup files use the `.backup` extension (zip container inside).
            val backup = File(dir, "Yuma_20261226220507.backup")
            backup.writeText("PK\u0003\u0004fake-backup")
            val imported = AtomicReference<File>()
            val settings = DesktopSettings(
                syncEnabled = false,
                autoImportAndroidBackup = true,
                androidBackupFolder = dir.absolutePath,
                lanSyncEnabled = false,
                lastSyncAt = 0L,
            )
            val manager = SyncManager(
                scope = scope,
                deviceId = "dev-auto",
                getSettings = { settings },
                buildPayload = { SyncPayload(deviceId = "dev-auto") },
                pullApply = { _, _ -> },
                importBackup = { file ->
                    imported.set(file)
                    Result.success("Imported test backup")
                },
                onStatus = {},
                onSynced = {},
            )
            runBlocking { manager.syncNow() }
            assertEquals(backup.name, imported.get()?.name)

            // Second sweep must not re-import the same unchanged file.
            imported.set(null)
            runBlocking { manager.syncNow() }
            assertEquals(null, imported.get())
        } finally {
            java.io.File(DesktopPaths.configDir, "last_android_import.txt").delete()
            scope.cancel()
            dir.deleteRecursively()
        }
    }

    private fun song(id: String) = SongItem(
        id = id,
        title = "Song $id",
        artists = listOf(Artist(name = "Artist", id = "artist-$id")),
        thumbnail = "",
    )

    private fun history(id: String, songId: String) = HistoryEntry(
        id = id,
        videoId = songId,
        title = "Song $songId",
        artist = "Artist",
        playedAtMs = 1_700_000_000_000L,
        listenedMs = 90_000L,
        durationMs = 180_000L,
    )
}
