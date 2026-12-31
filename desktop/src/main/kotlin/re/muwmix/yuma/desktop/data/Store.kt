/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.data

import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

object DesktopPaths {
    private val os = System.getProperty("os.name").lowercase()
    val isWindows = os.contains("win")
    val isMac = os.contains("mac")

    private fun envDir(name: String, fallback: File): File =
        System.getenv(name)?.takeIf { it.isNotBlank() }?.let(::File) ?: fallback

    val configDir: File by lazy {
        envDir(
            "YUMA_DESKTOP_CONFIG_DIR",
            when {
                isWindows -> File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "YumaPlayer")
                isMac -> File(System.getProperty("user.home"), "Library/Application Support/YumaPlayer")
                else -> File(
                    System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }
                        ?: File(System.getProperty("user.home"), ".config").path,
                    "yuma-desktop",
                )
            },
        ).also { it.mkdirs() }
    }

    val dataDir: File by lazy {
        envDir(
            "YUMA_DESKTOP_DATA_DIR",
            when {
                isWindows -> File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "YumaPlayer")
                isMac -> File(System.getProperty("user.home"), "Library/Application Support/YumaPlayer")
                else -> File(
                    System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
                        ?: File(System.getProperty("user.home"), ".local/share").path,
                    "yuma-desktop",
                )
            },
        ).also { it.mkdirs() }
    }

    val cacheDir: File by lazy {
        envDir(
            "YUMA_DESKTOP_CACHE_DIR",
            when {
                isWindows -> File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "YumaPlayer/Cache")
                isMac -> File(System.getProperty("user.home"), "Library/Caches/YumaPlayer")
                else -> File(
                    System.getenv("XDG_CACHE_HOME")?.takeIf { it.isNotBlank() }
                        ?: File(System.getProperty("user.home"), ".cache").path,
                    "yuma-desktop",
                )
            },
        ).also { it.mkdirs() }
    }

    val artworkCacheDir: File by lazy { File(cacheDir, "artwork").also { it.mkdirs() } }
    val moriCacheDir: File by lazy { File(cacheDir, "mori_cipher").also { it.mkdirs() } }
    val downloadDir: File by lazy { File(dataDir, "downloads").also { it.mkdirs() } }
}

class DesktopStore {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
        isLenient = true
    }

    private val settingsFile = File(DesktopPaths.configDir, "settings.json")
    private val accountsFile = File(DesktopPaths.configDir, "accounts.json")
    private val libraryFile = File(DesktopPaths.dataDir, "library.json")
    private val historyFile = File(DesktopPaths.dataDir, "history.json")
    private val spotifyFile = File(DesktopPaths.configDir, "spotify.json")
    private val flacKvFile = File(DesktopPaths.dataDir, "flac_kv.json")
    private val deviceIdFile = File(DesktopPaths.configDir, "device_id.txt")

    private var flacKvCache: MutableMap<String, String>? = null

    private inline fun <reified T> readJson(file: File, default: T): T {
        if (!file.exists()) return default
        return runCatching {
            json.decodeFromString<T>(file.readText())
        }.getOrElse {
            // Keep a copy of unreadable data so nothing is lost.
            runCatching {
                file.copyTo(File(file.parentFile, "${file.name}.corrupt-${System.currentTimeMillis()}"), overwrite = true)
            }
            default
        }
    }

    private inline fun <reified T> writeJson(file: File, value: T) {
        writeTextAtomic(file, json.encodeToString(value))
    }

    private fun writeTextAtomic(file: File, text: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(text)
        runCatching {
            Files.move(
                tmp.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        }.onFailure {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    @Synchronized
    fun loadSettings(): DesktopSettings = readJson(settingsFile, DesktopSettings())

    @Synchronized
    fun saveSettings(settings: DesktopSettings) = writeJson(settingsFile, settings)

    @Synchronized
    fun loadAccounts(): AccountsData = readJson(accountsFile, AccountsData())

    @Synchronized
    fun saveAccounts(accounts: AccountsData) = writeJson(accountsFile, accounts)

    @Synchronized
    fun loadLibrary(): LibraryData = readJson(libraryFile, LibraryData())

    @Synchronized
    fun saveLibrary(library: LibraryData) = writeJson(libraryFile, library)

    @Synchronized
    fun loadHistory(): HistoryData = readJson(historyFile, HistoryData())

    @Synchronized
    fun saveHistory(history: HistoryData) = writeJson(historyFile, history)

    @Synchronized
    fun loadSpotify(): SpotifySessionData = readJson(spotifyFile, SpotifySessionData())

    @Synchronized
    fun saveSpotify(session: SpotifySessionData) = writeJson(spotifyFile, session)

    @Synchronized
    fun getFlacKv(key: String): String? {
        val cache = flacKvCache ?: readJson(flacKvFile, emptyMap<String, String>()).toMutableMap().also { flacKvCache = it }
        return cache[key]
    }

    @Synchronized
    fun putFlacKv(key: String, value: String?) {
        val cache = flacKvCache ?: readJson(flacKvFile, emptyMap<String, String>()).toMutableMap().also { flacKvCache = it }
        if (value == null) cache.remove(key) else cache[key] = value
        writeJson(flacKvFile, cache)
    }

    @Synchronized
    fun deviceId(): String {
        val existing = if (deviceIdFile.exists()) deviceIdFile.readText().trim() else ""
        if (existing.isNotBlank()) return existing
        val id = "desktop-" + UUID.randomUUID().toString()
        writeTextAtomic(deviceIdFile, id)
        return id
    }

    fun rawJson(): Json = json

    fun dataSizeBytes(): Long =
        listOf(settingsFile, accountsFile, libraryFile, historyFile, spotifyFile, flacKvFile)
            .sumOf { if (it.exists()) it.length() else 0L }

    fun cacheSizeBytes(): Long =
        DesktopPaths.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun clearCache() {
        DesktopPaths.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        DesktopPaths.cacheDir.mkdirs()
        DesktopPaths.artworkCacheDir.mkdirs()
    }

    fun clearPlaybackCache() {
        DesktopPaths.artworkCacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    fun resetAllData() {
        listOf(settingsFile, accountsFile, libraryFile, historyFile, spotifyFile, flacKvFile).forEach { it.delete() }
        flacKvCache = null
        clearCache()
    }
}
