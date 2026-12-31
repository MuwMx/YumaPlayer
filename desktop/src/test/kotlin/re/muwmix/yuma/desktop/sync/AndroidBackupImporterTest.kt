/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class AndroidBackupImporterTest {

    @Test
    fun `imports android backup with spotify mapping account and equalizer`() {
        val dir = Files.createTempDirectory("yuma-backup-test").toFile()
        try {
            val dbFile = File(dir, "song.db")
            createAndroidDatabase(dbFile)
            val spotifyJson = """{"credential":"${Base64.getEncoder().encodeToString("credential-bytes".toByteArray())}","username":"spotuser"}"""
            val settingsXml = """
                <?xml version='1.0' encoding='UTF-8' standalone='yes' ?>
                <ArchiveTuneBackup>
                  <Settings>
                    <string name="innerTubeCookie" value="SAPISID=sapisid123; __Secure-3PAPISID=sapisid123; SID=sid123" />
                    <string name="visitorData" value="visitor-123" />
                    <string name="dataSyncId" value="V12345678" />
                    <string name="accountName" value="Cat Account" />
                    <string name="accountEmail" value="cat@example.com" />
                    <string name="accountChannelHandle" value="@proudcat" />
                    <string name="spotify_account_name" value="Spotify Cat" />
                    <boolean name="equalizerEnabled" value="true" />
                    <string name="equalizerSelectedProfileId" value="manual" />
                    <string name="equalizerBandLevelsMb" value="[100,0,-100]" />
                    <boolean name="equalizerOutputGainEnabled" value="true" />
                    <int name="equalizerOutputGainMb" value="-300" />
                    <boolean name="equalizerBassBoostEnabled" value="true" />
                    <int name="equalizerBassBoostStrength" value="500" />
                    <string name="audioQuality" value="HIGHEST" />
                    <boolean name="enable_lossless" value="true" />
                    <string name="flacStreamingQuality" value="MAX" />
                    <string name="lossless_provider_order" value="monochrome,qbdlx" />
                    <boolean name="hideExplicit" value="false" />
                    <int name="repeatMode" value="2" />
                    <float name="playerVolume" value="1.0" />
                  </Settings>
                </ArchiveTuneBackup>
            """.trimIndent()
            val zipFile = File(dir, "Yuma_20261226.backup")
            ZipOutputStream(zipFile.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("YumaBackup/settings.xml"))
                zip.write(settingsXml.toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("YumaBackup/spotify_login5.json"))
                zip.write(spotifyJson.toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("YumaBackup/song.db"))
                dbFile.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }

            val result = AndroidBackupImporter.import(zipFile)
            assertTrue("import failed: ${result.exceptionOrNull()}", result.isSuccess)
            val data = result.getOrThrow()
            assertTrue(data.warnings.toString(), data.warnings.isEmpty())

            // Liked songs and spotify -> YouTube id mapping.
            assertEquals(listOf("ytA"), data.likedSongs.map { it.id })
            assertEquals("Alpha", data.likedSongs.first().title)
            assertEquals(listOf("ar1"), data.likedSongs.first().artists.map { it.id })

            // Playlists, including mapped Spotify tracks.
            val local = data.playlists.first { it.title == "Road Trip" }
            assertEquals("android-LP1", local.id)
            assertFalse(local.remote)
            assertEquals(listOf("ytA", "ytB"), local.songs.map { it.id })
            val remote = data.playlists.first { it.title == "YT Mix" }
            assertEquals("yt-LP2", remote.id)
            assertTrue(remote.remote)
            assertEquals("VLPL123", remote.youtubeId)
            assertEquals(listOf("ytC"), remote.songs.map { it.id })

            // History entries map spotify ids to the playable YouTube id.
            assertEquals(2, data.history.size)
            val mapped = data.history.first { it.title == "Beta" }
            assertEquals("ytB", mapped.videoId)
            assertEquals(150_000L, mapped.listenedMs)
            assertEquals(180_000L, mapped.durationMs)
            // 150s of 180s is past Android's 60% completion threshold.
            assertTrue(mapped.completed)

            // Account session extracted from settings.xml.
            assertNotNull(data.youtubeCookie)
            assertTrue(data.youtubeCookie!!.contains("SAPISID=sapisid123"))
            assertEquals("visitor-123", data.youtubeVisitorData)
            assertEquals("V12345678", data.youtubeDataSyncId)
            assertEquals("Cat Account", data.youtubeAccountName)
            assertEquals("cat@example.com", data.youtubeAccountEmail)
            assertEquals("@proudcat", data.youtubeChannelHandle)

            // Spotify credential.
            assertEquals("spotuser", data.spotifyUsername)
            assertEquals("Spotify Cat", data.spotifyAccountName)
            assertEquals("credential-bytes", String(Base64.getDecoder().decode(data.spotifyCredentialBase64)))

            // Equalizer.
            val eq = data.equalizer!!
            assertTrue(eq.enabled)
            assertEquals(10, eq.bands.size)
            assertEquals(1.0f, eq.bands.first(), 0.001f)
            assertEquals(1f / 9f, eq.bands[4], 0.001f)
            assertEquals(-1.0f, eq.bands.last(), 0.001f)
            assertEquals(5.0f, eq.bassBoost, 0.001f)
            assertEquals(-3.0f, eq.preamp, 0.001f)
            assertEquals("custom", eq.presetId)

            // Settings patch.
            val patch = data.settingsPatch!!
            assertEquals("HIGHEST", patch.audioQuality)
            assertEquals(true, patch.useLossless)
            assertEquals("MAX", patch.flacQuality)
            assertEquals("monochrome,qbdlx", patch.providerOrder)
            assertEquals(false, patch.explicitFilter)
            assertEquals("all", patch.repeatMode)
            assertEquals(100, patch.volume)
            assertFalse(data.isEmpty)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `imports json preference export and desktop sync payload`() {
        val prefs = AndroidBackupImporter.importText(
            """{"equalizerEnabled":"true","equalizerBandLevelsMb":"[50,100]","playerVolume":"0.5","audioQuality":"HIGH","enable_lossless":"false"}""",
        ).getOrThrow()
        assertTrue(prefs.equalizer!!.enabled)
        assertEquals(10, prefs.equalizer!!.bands.size)
        assertEquals(0.5f, prefs.equalizer!!.bands.first(), 0.001f)
        assertEquals(1.0f, prefs.equalizer!!.bands.last(), 0.001f)
        val patch = prefs.settingsPatch!!
        assertEquals("HIGH", patch.audioQuality)
        assertEquals(50, patch.volume)
        assertEquals(false, patch.useLossless)
        assertNull(patch.providerOrder)

        val syncJson = """
            {
              "schema": 1,
              "deviceId": "phone-1",
              "updatedAt": 1234,
              "likedSongs": [{"id":"ytLiked","title":"Liked","artists":[{"name":"A","id":null}],"thumbnail":""}],
              "playlists": [{"id":"local-p1","title":"Phone Mix","songs":[{"id":"ytLiked","title":"Liked","artists":[{"name":"A","id":null}],"thumbnail":""}]}],
              "equalizer": {"enabled":true,"bands":[1,0,0,0,0,0,0,0,0,0],"presetId":"custom","bassBoost":0,"preamp":0,"limiter":true}
            }
        """.trimIndent()
        val sync = AndroidBackupImporter.importText(syncJson).getOrThrow()
        assertNotNull(sync.syncPayload)
        assertEquals("phone-1", sync.syncPayload!!.deviceId)
        assertEquals(listOf("ytLiked"), sync.likedSongs.map { it.id })
        assertEquals("Phone Mix", sync.playlists.single().title)
        assertTrue(sync.equalizer!!.enabled)
    }

    @Test
    fun `rejects unsupported backup content`() {
        val result = AndroidBackupImporter.importText("not a backup")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("Unsupported backup format"))
    }

    private fun createAndroidDatabase(file: File) {
        Class.forName("org.sqlite.JDBC")
        DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate(
                    "CREATE TABLE song (id TEXT PRIMARY KEY, title TEXT, duration INTEGER, thumbnailUrl TEXT, " +
                        "albumId TEXT, albumName TEXT, explicit INTEGER, liked INTEGER, likedYtm INTEGER)",
                )
                st.executeUpdate("CREATE TABLE artist (id TEXT PRIMARY KEY, name TEXT)")
                st.executeUpdate("CREATE TABLE song_artist_map (songId TEXT, artistId TEXT, position INTEGER)")
                st.executeUpdate(
                    "CREATE TABLE playlist (id TEXT PRIMARY KEY, name TEXT, browseId TEXT, isLocal INTEGER, " +
                        "thumbnailUrl TEXT, createdAt TEXT, lastUpdateTime TEXT)",
                )
                st.executeUpdate("CREATE TABLE playlist_song_map (id INTEGER, playlistId TEXT, songId TEXT, position INTEGER)")
                st.executeUpdate("CREATE TABLE event (id INTEGER PRIMARY KEY, songId TEXT, timestamp INTEGER, playTime INTEGER)")
                st.executeUpdate(
                    "CREATE TABLE spotify_match (spotifyId TEXT PRIMARY KEY, youtubeId TEXT, title TEXT, " +
                        "artist TEXT, matchScore REAL, cachedAt INTEGER, isManualOverride INTEGER, isrc TEXT)",
                )
                st.executeUpdate("INSERT INTO song VALUES ('ytA','Alpha',200,'thumbA','alb1','Album A',0,1,0)")
                st.executeUpdate("INSERT INTO song VALUES ('spotify:sp1','Beta',180,'thumbB','alb2','Album B',1,0,0)")
                st.executeUpdate("INSERT INTO song VALUES ('ytC','Gamma',190,'thumbC',NULL,NULL,0,0,0)")
                st.executeUpdate("INSERT INTO artist VALUES ('ar1','Artist One')")
                st.executeUpdate("INSERT INTO song_artist_map VALUES ('ytA','ar1',0)")
                st.executeUpdate(
                    "INSERT INTO playlist VALUES ('LP1','Road Trip',NULL,0,'thumbP','2025-01-01T00:00:00','2025-02-01T00:00:00')",
                )
                st.executeUpdate(
                    "INSERT INTO playlist VALUES ('LP2','YT Mix','VLPL123',0,NULL,'2025-01-01T00:00:00','2025-02-01T00:00:00')",
                )
                st.executeUpdate("INSERT INTO playlist_song_map VALUES (1,'LP1','ytA',0)")
                st.executeUpdate("INSERT INTO playlist_song_map VALUES (2,'LP1','spotify:sp1',1)")
                st.executeUpdate("INSERT INTO playlist_song_map VALUES (3,'LP2','ytC',0)")
                st.executeUpdate("INSERT INTO event VALUES (1,'spotify:sp1',1700000000000,150000)")
                st.executeUpdate("INSERT INTO event VALUES (2,'ytA',1700000100000,200000)")
                st.executeUpdate("INSERT INTO spotify_match VALUES ('sp1','ytB','Beta','Artist',1.0,123,0,NULL)")
            }
        }
    }

}
