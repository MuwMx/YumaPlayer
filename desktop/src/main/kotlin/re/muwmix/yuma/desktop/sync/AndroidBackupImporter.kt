/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.sync

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import org.w3c.dom.Element
import re.muwmix.yuma.desktop.data.DesktopSettings
import re.muwmix.yuma.desktop.data.EqualizerSettings
import re.muwmix.yuma.desktop.data.HistoryEntry
import re.muwmix.yuma.desktop.data.LocalPlaylist
import re.muwmix.yuma.desktop.data.SyncPayload
import re.muwmix.yuma.innertube.models.Album
import re.muwmix.yuma.innertube.models.Artist
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.utils.hasYouTubeLoginCookie
import java.io.File
import java.io.InputStream
import java.sql.Connection
import java.sql.DriverManager
import java.util.Base64
import java.util.UUID
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToInt

/**
 * Imports Android YumaPlayer/ArchiveTune backup archives (`settings.xml`,
 * `song.db`, `spotify_login5.json`) and desktop sync payloads.
 *
 * Android's backup zip contains:
 *  - `settings.xml`  – DataStore preferences serialized as XML (`ArchiveTuneBackup/Settings`)
 *  - `song.db`       – Room database with liked songs, playlists and listening events
 *  - `spotify_login5.json` – stored Spotify Login5 credential
 */
object AndroidBackupImporter {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }

    data class ImportData(
        val likedSongs: List<SongItem> = emptyList(),
        val playlists: List<LocalPlaylist> = emptyList(),
        val history: List<HistoryEntry> = emptyList(),
        val equalizer: EqualizerSettings? = null,
        val settingsPatch: SettingsPatch? = null,
        val spotifyUsername: String? = null,
        val spotifyAccountName: String? = null,
        val spotifyCredentialBase64: String? = null,
        val youtubeCookie: String? = null,
        val youtubeVisitorData: String? = null,
        val youtubeDataSyncId: String? = null,
        val youtubeAccountName: String? = null,
        val youtubeAccountEmail: String? = null,
        val youtubeChannelHandle: String? = null,
        val syncPayload: SyncPayload? = null,
        val warnings: List<String> = emptyList(),
    ) {
        val isEmpty: Boolean
            get() = likedSongs.isEmpty() && playlists.isEmpty() && history.isEmpty() &&
                equalizer == null && settingsPatch == null && spotifyCredentialBase64 == null &&
                youtubeCookie == null && syncPayload == null
    }

    data class SettingsPatch(
        val explicitFilter: Boolean? = null,
        val videoFilter: Boolean? = null,
        val audioQuality: String? = null,
        val useLossless: Boolean? = null,
        val flacQuality: String? = null,
        val qobuzEnabled: Boolean? = null,
        val monochromeEnabled: Boolean? = null,
        val monochromeServers: String? = null,
        val providerOrder: String? = null,
        val qobuzAppId: String? = null,
        val qobuzAppSecret: String? = null,
        val qobuzTokenPool: String? = null,
        val themeMode: String? = null,
        val showLyrics: Boolean? = null,
        val repeatMode: String? = null,
        val volume: Int? = null,
        val gridView: Boolean? = null,
    ) {
        fun applyTo(settings: DesktopSettings): DesktopSettings = settings.copy(
            explicitFilter = explicitFilter ?: settings.explicitFilter,
            videoFilter = videoFilter ?: settings.videoFilter,
            audioQuality = audioQuality ?: settings.audioQuality,
            useLossless = useLossless ?: settings.useLossless,
            flacQuality = flacQuality ?: settings.flacQuality,
            qobuzEnabled = qobuzEnabled ?: settings.qobuzEnabled,
            monochromeEnabled = monochromeEnabled ?: settings.monochromeEnabled,
            monochromeServers = monochromeServers ?: settings.monochromeServers,
            providerOrder = providerOrder ?: settings.providerOrder,
            qobuzAppId = qobuzAppId ?: settings.qobuzAppId,
            qobuzAppSecret = qobuzAppSecret ?: settings.qobuzAppSecret,
            qobuzTokenPool = qobuzTokenPool ?: settings.qobuzTokenPool,
            themeMode = themeMode ?: settings.themeMode,
            showLyrics = showLyrics ?: settings.showLyrics,
            repeatMode = repeatMode ?: settings.repeatMode,
            volume = volume ?: settings.volume,
            gridView = gridView ?: settings.gridView,
        )
    }

    fun import(file: File): Result<ImportData> = runCatching {
        require(file.exists() && file.isFile) { "Backup file not found: ${file.path}" }
        when {
            file.name.lowercase().endsWith(".zip") -> importZip(file.inputStream())
            file.name.lowercase().endsWith(".json") -> importText(file.readText(), file.name).getOrThrow()
            else -> {
                val head = file.inputStream().use { input ->
                    val bytes = ByteArray(4)
                    val count = input.read(bytes)
                    if (count >= 4) bytes else bytes.copyOf(count.coerceAtLeast(0))
                }
                if (head.size >= 4 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()) {
                    importZip(file.inputStream())
                } else {
                    importText(file.readText(), file.name).getOrThrow()
                }
            }
        }
    }

    fun importText(text: String, name: String = "backup.json"): Result<ImportData> = runCatching {
        val trimmed = text.trim()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val payload = runCatching { json.decodeFromString<SyncPayload>(trimmed) }.getOrNull()
            if (payload != null && (payload.playlists.isNotEmpty() || payload.likedSongs.isNotEmpty() || payload.history.isNotEmpty() || payload.equalizer != null)) {
                return@runCatching ImportData(
                    likedSongs = payload.likedSongs,
                    playlists = payload.playlists,
                    history = payload.history,
                    equalizer = payload.equalizer,
                    settingsPatch = payload.settings?.toPatch(),
                    syncPayload = payload,
                )
            }
            // Android settings export as JSON object of preferences.
            val obj = runCatching { json.parseToJsonElement(trimmed) }.getOrNull()
            if (obj is kotlinx.serialization.json.JsonObject) {
                val prefs = mutableMapOf<String, String>()
                obj.forEach { (k, v) ->
                    val value = when (v) {
                        is JsonPrimitive -> v.contentOrNull
                        is JsonArray -> v.toString()
                        else -> null
                    }
                    if (value != null) prefs[k] = value
                }
                val parsed = parsePreferences(prefs)
                return@runCatching ImportData(
                    equalizer = parsed.first,
                    settingsPatch = parsed.second,
                )
            }
        }
        throw IllegalArgumentException("Unsupported backup format ($name). Expected Android backup .zip or desktop .json.")
    }

    private fun importZip(input: InputStream): ImportData = input.use { raw ->
        val tempDir = File(System.getProperty("java.io.tmpdir"), "yuma-import-${UUID.randomUUID()}").also { it.mkdirs() }
        try {
            var settingsXml: String? = null
            var spotifyJson: String? = null
            var syncJson: String? = null
            var dbFile: File? = null
            val sqliteSidecars = mutableMapOf<String, ByteArray>()
            val warnings = mutableListOf<String>()
            ZipInputStream(raw).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val name = entry.name.substringAfterLast('/')
                    when {
                        name == "settings.xml" || entry.name.endsWith("settings.xml") -> settingsXml = zip.readBytes().decodeToString()
                        name == "spotify_login5.json" || entry.name.endsWith("spotify_login5.json") -> spotifyJson = zip.readBytes().decodeToString()
                        name == "yuma-sync.json" || name == "sync.json" || name == "yuma_sync.json" -> syncJson = zip.readBytes().decodeToString()
                        name.endsWith("-wal") && entry.name.contains(".db") -> sqliteSidecars[name] = zip.readBytes()
                        name.endsWith("-shm") && entry.name.contains(".db") -> sqliteSidecars[name] = zip.readBytes()
                        name == "song.db" || name.endsWith(".db") && dbFile == null -> {
                            val target = File(tempDir, name)
                            target.outputStream().use { out -> zip.copyTo(out) }
                            dbFile = target
                        }
                    }
                    zip.closeEntry()
                }
            }
            // Keep SQLite WAL/journal sidecar files next to song.db so recent writes replay.
            dbFile?.let { db ->
                sqliteSidecars[db.name + "-wal"]?.let { File(tempDir, db.name + "-wal").writeBytes(it) }
                sqliteSidecars[db.name + "-shm"]?.let { File(tempDir, db.name + "-shm").writeBytes(it) }
            }
            if (settingsXml == null && spotifyJson == null && dbFile == null && syncJson == null) {
                throw IllegalArgumentException(
                    "This zip does not look like a Yuma/ArchiveTune backup (missing settings.xml, song.db or spotify_login5.json).",
                )
            }
            var liked = emptyList<SongItem>()
            var playlists = emptyList<LocalPlaylist>()
            var history = emptyList<HistoryEntry>()
            var eq: EqualizerSettings? = null
            var patch: SettingsPatch? = null
            var spotifyUser: String? = null
            var spotifyCred: String? = null
            var accountPrefs: Map<String, String>? = null
            var syncPayload: SyncPayload? = null

            settingsXml?.let { xml ->
                runCatching { parseSettingsXml(xml) }
                    .onSuccess { prefs ->
                        accountPrefs = prefs
                        val parsed = parsePreferences(prefs)
                        eq = parsed.first
                        patch = parsed.second
                    }
                    .onFailure { warnings += "settings.xml parse failed: ${it.message}" }
            }
            spotifyJson?.let { rawJson ->
                runCatching {
                    val obj = json.parseToJsonElement(rawJson) as? kotlinx.serialization.json.JsonObject
                    val user = (obj?.get("username") as? JsonPrimitive)?.contentOrNull
                    val cred = (obj?.get("credential") as? JsonPrimitive)?.contentOrNull
                    if (!user.isNullOrBlank() && !cred.isNullOrBlank()) {
                        // Validate base64; store credential bytes as base64 for desktop vault.
                        val bytes = Base64.getDecoder().decode(cred)
                        if (bytes.isNotEmpty()) {
                            spotifyUser = user
                            spotifyCred = Base64.getEncoder().encodeToString(bytes)
                        }
                    }
                }.onFailure { warnings += "spotify_login5.json parse failed: ${it.message}" }
            }
            syncJson?.let { text ->
                runCatching { json.decodeFromString<SyncPayload>(text) }
                    .onSuccess { payload ->
                        syncPayload = payload
                        if (payload.likedSongs.isNotEmpty()) liked = payload.likedSongs
                        if (payload.playlists.isNotEmpty()) playlists = payload.playlists
                        if (payload.history.isNotEmpty()) history = payload.history
                        if (payload.equalizer != null) eq = payload.equalizer
                        payload.settings?.let { s ->
                            patch = s.toPatch().mergeWith(patch)
                        }
                    }
                    .onFailure { warnings += "sync payload parse failed: ${it.message}" }
            }
            dbFile?.let { db ->
                runCatching { importDatabase(db) }
                    .onSuccess { dbData ->
                        if (dbData.likedSongs.isNotEmpty()) liked = mergeSongs(liked, dbData.likedSongs)
                        if (dbData.playlists.isNotEmpty()) {
                            val byId = LinkedHashMap<String, LocalPlaylist>()
                            playlists.forEach { byId[it.id] = it }
                            dbData.playlists.forEach { byId[it.id] = it }
                            playlists = byId.values.toList()
                        }
                        if (dbData.history.isNotEmpty()) {
                            val byId = LinkedHashMap<String, HistoryEntry>()
                            history.forEach { byId[it.id] = it }
                            dbData.history.forEach { byId[it.id] = it }
                            history = byId.values.toList()
                        }
                    }
                    .onFailure { warnings += "song.db import failed: ${it.message}" }
            }
            val rawCookie = accountPrefs?.get("innerTubeCookie")?.trim()?.takeIf { hasYouTubeLoginCookie(it) }
            ImportData(
                likedSongs = liked,
                playlists = playlists,
                history = history,
                equalizer = eq,
                settingsPatch = patch,
                spotifyUsername = spotifyUser,
                spotifyAccountName = accountPrefs?.get("spotify_account_name")?.takeIf { spotifyUser != null && it.isNotBlank() },
                spotifyCredentialBase64 = spotifyCred,
                youtubeCookie = rawCookie,
                youtubeVisitorData = accountPrefs?.get("visitorData")?.takeIf { rawCookie != null && it.isNotBlank() },
                youtubeDataSyncId = accountPrefs?.get("dataSyncId")?.takeIf { rawCookie != null && it.isNotBlank() },
                youtubeAccountName = accountPrefs?.get("accountName")?.takeIf { rawCookie != null && it.isNotBlank() },
                youtubeAccountEmail = accountPrefs?.get("accountEmail")?.takeIf { rawCookie != null && it.isNotBlank() },
                youtubeChannelHandle = accountPrefs?.get("accountChannelHandle")?.takeIf { rawCookie != null && it.isNotBlank() },
                syncPayload = syncPayload,
                warnings = warnings,
            )
        } finally {
            runCatching { tempDir.deleteRecursively() }
        }
    }

    private fun re.muwmix.yuma.desktop.data.SyncSettings.toPatch(): SettingsPatch = SettingsPatch(
        explicitFilter = explicitFilter,
        videoFilter = videoFilter,
        audioQuality = audioQuality,
        useLossless = useLossless,
        flacQuality = flacQuality,
        providerOrder = providerOrder,
        themeMode = themeMode,
        showLyrics = showLyrics,
        gridView = gridView,
    )

    private fun SettingsPatch?.mergeWith(other: SettingsPatch?): SettingsPatch? {
        if (this == null) return other
        if (other == null) return this
        return SettingsPatch(
            explicitFilter = explicitFilter ?: other.explicitFilter,
            videoFilter = videoFilter ?: other.videoFilter,
            audioQuality = audioQuality ?: other.audioQuality,
            useLossless = useLossless ?: other.useLossless,
            flacQuality = flacQuality ?: other.flacQuality,
            qobuzEnabled = qobuzEnabled ?: other.qobuzEnabled,
            monochromeEnabled = monochromeEnabled ?: other.monochromeEnabled,
            monochromeServers = monochromeServers ?: other.monochromeServers,
            providerOrder = providerOrder ?: other.providerOrder,
            qobuzAppId = qobuzAppId ?: other.qobuzAppId,
            qobuzAppSecret = qobuzAppSecret ?: other.qobuzAppSecret,
            qobuzTokenPool = qobuzTokenPool ?: other.qobuzTokenPool,
            themeMode = themeMode ?: other.themeMode,
            showLyrics = showLyrics ?: other.showLyrics,
            repeatMode = repeatMode ?: other.repeatMode,
            volume = volume ?: other.volume,
            gridView = gridView ?: other.gridView,
        )
    }

    private fun mergeSongs(existing: List<SongItem>, incoming: List<SongItem>): List<SongItem> {
        if (existing.isEmpty()) return incoming
        val byId = LinkedHashMap<String, SongItem>()
        incoming.forEach { byId[it.id] = it }
        existing.forEach { byId.putIfAbsent(it.id, it) }
        return byId.values.toList()
    }

    fun parseSettingsXml(xml: String): Map<String, String> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            isNamespaceAware = false
        }
        val doc = factory.newDocumentBuilder().parse(xml.byteInputStream())
        val result = LinkedHashMap<String, String>()
        val settings = doc.documentElement
        fun walk(node: org.w3c.dom.Node) {
            var child = node.firstChild
            while (child != null) {
                if (child is Element) {
                    val name = child.getAttribute("name")
                    val value = child.getAttribute("value")
                    when {
                        child.tagName == "string-set" -> {
                            val items = mutableListOf<String>()
                            val itemNodes = child.getElementsByTagName("item")
                            for (i in 0 until itemNodes.length) {
                                items += itemNodes.item(i).textContent.orEmpty()
                            }
                            if (name.isNotBlank()) result[name] = items.joinToString("\u001F")
                        }
                        name.isNotBlank() -> result[name] = value
                    }
                }
                child = child.nextSibling
            }
        }
        if (settings != null) {
            val settingsNode = settings.getElementsByTagName("Settings").item(0) as? Element
            walk(settingsNode ?: settings)
        }
        return result
    }

    private fun parsePreferences(prefs: Map<String, String>): Pair<EqualizerSettings?, SettingsPatch?> {
        var eq: EqualizerSettings? = null
        if (prefs.keys.any { it.startsWith("equalizer") }) {
            val enabled = prefs["equalizerEnabled"]?.toBooleanStrictOrNull() ?: false
            val rawLevels = prefs["equalizerBandLevelsMb"]
            val levelsDb = parseLevels(rawLevels)
            val gainEnabled = prefs["equalizerOutputGainEnabled"]?.toBooleanStrictOrNull() ?: false
            val gainMb = prefs["equalizerOutputGainMb"]?.toIntOrNull() ?: 0
            val preamp = if (gainEnabled) (gainMb / 100f).coerceIn(-12f, 12f) else 0f
            val bassEnabled = prefs["equalizerBassBoostEnabled"]?.toBooleanStrictOrNull() ?: false
            val bassStrength = prefs["equalizerBassBoostStrength"]?.toIntOrNull() ?: 0
            val bassBoost = if (bassEnabled) (bassStrength.coerceIn(0, 1000) / 1000f * 10f) else 0f
            val presetId = prefs["equalizerSelectedProfileId"]?.takeIf { id ->
                EqualizerSettings.PRESETS.any { it.id == id }
            } ?: "custom"
            eq = EqualizerSettings(
                enabled = enabled,
                bands = levelsDb ?: List(10) { 0f },
                presetId = presetId,
                bassBoost = bassBoost,
                preamp = preamp,
                limiter = true,
            )
        }

        val patch = SettingsPatch(
            explicitFilter = prefs["hideExplicit"]?.toBooleanStrictOrNull(),
            videoFilter = prefs["hideVideo"]?.toBooleanStrictOrNull(),
            audioQuality = prefs["audioQuality"]?.takeIf { it in setOf("LOW", "HIGH", "HIGHEST", "AUTO") },
            useLossless = prefs["enable_lossless"]?.toBooleanStrictOrNull(),
            flacQuality = (prefs["flacStreamingQuality"] ?: prefs["flacDownloadQuality"])
                ?.uppercase()?.takeIf { it in setOf("CD", "HI_RES", "MAX") },
            qobuzEnabled = prefs["enable_qobuz"]?.toBooleanStrictOrNull(),
            monochromeEnabled = prefs["enable_monochrome"]?.toBooleanStrictOrNull(),
            monochromeServers = prefs["monochrome_servers"]?.takeIf { it.isNotBlank() },
            providerOrder = prefs["lossless_provider_order"]?.takeIf { it.isNotBlank() },
            qobuzAppId = prefs["qobuz_app_id"]?.takeIf { it.isNotBlank() },
            qobuzAppSecret = prefs["qobuz_app_secret"]?.takeIf { it.isNotBlank() },
            qobuzTokenPool = prefs["qobuz_user_auth_token"]?.takeIf { it.isNotBlank() },
            themeMode = when (prefs["darkMode"]?.uppercase()) {
                "ON", "DARK" -> "dark"
                "OFF", "LIGHT" -> "light"
                "AUTO", "SYSTEM" -> "system"
                else -> null
            },
            showLyrics = prefs["showLyrics"]?.toBooleanStrictOrNull(),
            repeatMode = when (prefs["repeatMode"]?.toIntOrNull()) {
                0 -> "off"
                1 -> "one"
                2 -> "all"
                else -> null
            },
            volume = prefs["playerVolume"]?.toFloatOrNull()?.let { v ->
                val percent = if (v <= 1f) (v * 100f).roundToInt() else v.roundToInt()
                percent.coerceIn(0, 130)
            },
        ).let { p ->
            if (p == SettingsPatch()) null else p
        }
        return eq to patch
    }

    private fun parseLevels(raw: String?): List<Float>? {
        if (raw.isNullOrBlank()) return null
        val values = runCatching {
            val element = json.parseToJsonElement(raw)
            (element as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.intOrNull ?: (it as? JsonPrimitive)?.floatOrNull?.roundToInt() }
        }.getOrNull() ?: return null
        if (values.isEmpty()) return null
        val db = values.map { (it / 100f).coerceIn(-15f, 15f) }
        return resample(db, 10)
    }

    private fun resample(values: List<Float>, target: Int): List<Float> {
        if (values.size == target) return values
        if (values.isEmpty()) return List(target) { 0f }
        if (values.size == 1) return List(target) { values[0] }
        val last = (values.size - 1).toFloat()
        return List(target) { i ->
            val pos = i * last / (target - 1).toFloat()
            val lo = kotlin.math.floor(pos).toInt().coerceIn(0, values.lastIndex)
            val hi = kotlin.math.ceil(pos).toInt().coerceIn(0, values.lastIndex)
            val t = (pos - lo)
            values[lo] + (values[hi] - values[lo]) * t
        }
    }

    // ── Android Room database import ─────────────────────────────────────

    private data class DbData(
        val likedSongs: List<SongItem>,
        val playlists: List<LocalPlaylist>,
        val history: List<HistoryEntry>,
    )

    private fun tableColumns(conn: Connection, table: String): Set<String> = runCatching {
        val cols = linkedSetOf<String>()
        conn.createStatement().use { st ->
            st.executeQuery("PRAGMA table_info($table)").use { rs ->
                while (rs.next()) cols += rs.getString("name")
            }
        }
        cols
    }.getOrDefault(emptySet())

    private fun importDatabase(file: File): DbData {
        Class.forName("org.sqlite.JDBC")
        val conn = DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}")
        try {
            val songCols = tableColumns(conn, "song")
            if (songCols.isEmpty()) return DbData(emptyList(), emptyList(), emptyList())

            // Artist names per song.
            val artistsBySong = mutableMapOf<String, MutableList<Artist>>()
            val artistCols = tableColumns(conn, "artist")
            val mapCols = tableColumns(conn, "song_artist_map")
            if (artistCols.contains("id") && artistCols.contains("name") && mapCols.containsAll(listOf("songId", "artistId"))) {
                conn.createStatement().use { st ->
                    st.executeQuery(
                        "SELECT m.songId AS songId, a.id AS artistId, a.name AS name " +
                            "FROM song_artist_map m JOIN artist a ON a.id = m.artistId ORDER BY m.songId",
                    ).use { rs ->
                        while (rs.next()) {
                            val songId = rs.getString("songId") ?: continue
                            val artistId = rs.getString("artistId") ?: ""
                            val name = rs.getString("name") ?: ""
                            if (name.isNotBlank()) {
                                artistsBySong.getOrPut(songId) { mutableListOf() }.add(Artist(name = name, id = artistId))
                            }
                        }
                    }
                }
            }

            // Spotify -> YouTube mappings cached by ArchiveTune/Yuma Android.
            val spotifyMatches = mutableMapOf<String, String>()
            val matchCols = tableColumns(conn, "spotify_match")
            if (matchCols.containsAll(listOf("spotifyId", "youtubeId"))) {
                conn.createStatement().use { st ->
                    st.executeQuery("SELECT spotifyId, youtubeId FROM spotify_match").use { rs ->
                        while (rs.next()) {
                            val spotifyId = rs.getString("spotifyId") ?: continue
                            val youtubeId = rs.getString("youtubeId")?.trim().orEmpty()
                            if (spotifyId.isNotBlank() && youtubeId.isNotBlank()) spotifyMatches[spotifyId] = youtubeId
                        }
                    }
                }
            }

            fun column(row: java.sql.ResultSet, name: String): String? {
                if (name !in songCols) return null
                return runCatching { row.getString(name) }.getOrNull()
            }

            // Room stores booleans as SQLite integers (0/1); also accept text booleans.
            fun dbBool(raw: String?): Boolean = when (raw?.trim()?.lowercase()) {
                "1", "true" -> true
                else -> false
            }

            fun playableId(rawId: String): String {
                if (!rawId.startsWith("spotify:")) return rawId
                val spotifyId = rawId.removePrefix("spotify:")
                return spotifyMatches[spotifyId] ?: rawId
            }

            val songsById = LinkedHashMap<String, SongItem>()
            val likedSongs = ArrayList<SongItem>()
            conn.createStatement().use { st ->
                st.executeQuery("SELECT * FROM song").use { rs ->
                    while (rs.next()) {
                        val id = column(rs, "id") ?: continue
                        val title = column(rs, "title") ?: continue
                        val duration = column(rs, "duration")?.toIntOrNull()?.takeIf { it > 0 }
                        val thumbnail = column(rs, "thumbnailUrl") ?: ""
                        val albumId = column(rs, "albumId")
                        val albumName = column(rs, "albumName")
                        val explicit = dbBool(column(rs, "explicit"))
                        val liked = dbBool(column(rs, "liked")) || dbBool(column(rs, "likedYtm"))
                        val artists = artistsBySong[id]?.toList().orEmpty().ifEmpty { listOf(Artist(name = "Unknown Artist", id = null)) }
                        val song = SongItem(
                            id = playableId(id),
                            title = title,
                            artists = artists,
                            album = albumName?.takeIf { it.isNotBlank() }?.let { Album(name = it, id = albumId.orEmpty()) },
                            duration = duration,
                            thumbnail = thumbnail,
                            explicit = explicit,
                        )
                        songsById[id] = song
                        if (liked) likedSongs += song
                    }
                }
            }

            val playlists = ArrayList<LocalPlaylist>()
            val playlistCols = tableColumns(conn, "playlist")
            val psMapCols = tableColumns(conn, "playlist_song_map")
            if (playlistCols.isNotEmpty() && psMapCols.isNotEmpty()) {
                val songsByPlaylist = mutableMapOf<String, MutableList<SongItem>>()
                val orderClause = if (psMapCols.contains("position")) " ORDER BY position" else ""
                conn.createStatement().use { st ->
                    st.executeQuery("SELECT playlistId, songId FROM playlist_song_map$orderClause").use { rs ->
                        while (rs.next()) {
                            val pid = rs.getString("playlistId") ?: continue
                            val sid = rs.getString("songId") ?: continue
                            songsByPlaylist.getOrPut(pid) { mutableListOf() }.add(songsById[sid] ?: continue)
                        }
                    }
                }
                conn.createStatement().use { st ->
                    st.executeQuery("SELECT * FROM playlist").use { rs ->
                        fun col(name: String): String? = if (name in playlistCols) runCatching { rs.getString(name) }.getOrNull() else null
                        while (rs.next()) {
                            val id = col("id") ?: continue
                            if (id == "LP_LIKED" || id == "LP_DOWNLOADED") continue
                            val name = col("name") ?: continue
                            if (name.isBlank()) continue
                            val browseId = col("browseId")?.takeIf { it.isNotBlank() }
                            val isLocal = dbBool(col("isLocal"))
                            val songs = songsByPlaylist[id].orEmpty().distinctBy { it.id }
                            val remote = browseId != null && !isLocal
                            if (!remote && songs.isEmpty()) continue
                            playlists += LocalPlaylist(
                                id = if (remote) "yt-$id" else "android-$id",
                                title = name,
                                thumbnail = col("thumbnailUrl")?.takeIf { it.isNotBlank() } ?: songs.firstOrNull()?.thumbnail,
                                songs = songs,
                                remote = remote,
                                youtubeId = if (remote) browseId else null,
                                createdAt = parseLocalDateTime(col("createdAt")) ?: System.currentTimeMillis(),
                                updatedAt = parseLocalDateTime(col("lastUpdateTime")) ?: System.currentTimeMillis(),
                            )
                        }
                    }
                }
            }

            val history = ArrayList<HistoryEntry>()
            val eventCols = tableColumns(conn, "event")
            if (eventCols.isNotEmpty() && eventCols.containsAll(listOf("songId", "timestamp"))) {
                conn.createStatement().use { st ->
                    st.executeQuery("SELECT * FROM event ORDER BY timestamp DESC").use { rs ->
                        var count = 0
                        while (rs.next() && count < 20_000) {
                            val songId = rs.getString("songId") ?: continue
                            val timestamp = rs.getLong("timestamp")
                            val playTime = if ("playTime" in eventCols) runCatching { rs.getLong("playTime") }.getOrDefault(0L) else 0L
                            val song = songsById[songId]
                            val durationMs = (song?.duration ?: 0).toLong() * 1000L
                            val entry = HistoryEntry(
                                id = "android:${rs.getLong("id").takeIf { "id" in eventCols } ?: timestamp}:$songId",
                                videoId = song?.id ?: playableId(songId),
                                title = song?.title ?: "Unknown title",
                                artist = song?.artists?.joinToString(", ") { it.name } ?: "Unknown artist",
                                album = song?.album?.name,
                                thumbnail = song?.thumbnail,
                                playedAtMs = timestamp,
                                listenedMs = playTime.coerceAtLeast(0L),
                                durationMs = durationMs,
                                // Android counts a listen as complete at 60% of the track duration.
                                completed = if (durationMs > 0) playTime >= durationMs * 600L / 1000L else playTime >= 60_000L,
                                source = "android-import",
                            )
                            history += entry
                            count++
                        }
                    }
                }
            }
            return DbData(likedSongs, playlists, history)
        } finally {
            runCatching { conn.close() }
        }
    }

    /** Room stores LocalDateTime as UTC epoch millis. */
    private fun parseLocalDateTime(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        raw.toLongOrNull()?.let { return it }
        return runCatching {
            java.time.LocalDateTime.parse(raw.replace(' ', 'T')).toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
        }.getOrNull()
    }
}
