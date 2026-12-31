/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.sync

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import re.muwmix.yuma.desktop.data.DesktopPaths
import re.muwmix.yuma.desktop.data.DesktopSettings
import re.muwmix.yuma.desktop.data.SyncPayload
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Automatic desktop <-> Android/other-desktop sync without any cloud backend:
 *  - shared sync folder (Syncthing/Nextcloud/Dropbox/iCloud/OneDrive folder)
 *  - WebDAV (Nextcloud/OwnCloud/box)
 *  - LAN HTTP server + peer pull (direct transfer on the same network)
 *  - automatic Android backup archive import (`settings.xml` + `song.db`)
 */
class SyncManager(
    private val scope: CoroutineScope,
    private val deviceId: String,
    private val getSettings: () -> DesktopSettings,
    private val buildPayload: () -> SyncPayload,
    private val pullApply: suspend (payload: SyncPayload, applyPreferences: Boolean) -> Unit,
    private val importBackup: suspend (file: File) -> Result<String>,
    private val onStatus: (String) -> Unit,
    private val onSynced: (Long) -> Unit,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    private val syncMutex = Mutex()
    private val trigger = Channel<Boolean>(Channel.CONFLATED)
    private val failedFiles = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val markerFile = File(DesktopPaths.configDir, "last_android_import.txt")

    @Volatile private var loopJob: Job? = null
    @Volatile private var server: HttpServer? = null
    @Volatile private var serverPort: Int = -1

    fun start() {
        if (loopJob?.isActive == true) return
        loopJob = scope.launch(Dispatchers.IO) {
            // initial sync shortly after startup
            delay(1_500)
            while (isActive) {
                runCatching { syncNow() }
                syncLifetime@ while (isActive) {
                    val timeout = withTimeoutOrNullTrigger(getSettings().syncIntervalMinutes.coerceIn(1, 1440) * 60_000L)
                    if (timeout) {
                        break@syncLifetime
                    }
                    runCatching { syncNow() }
                }
            }
        }
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(8_000)
                runCatching { backupScanLoop() }
            }
        }
    }

    private suspend fun withTimeoutOrNullTrigger(ms: Long): Boolean {
        // Returns true if a trigger was received before timeout, false on timeout.
        val deadline = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < deadline) {
            val remaining = deadline - System.currentTimeMillis()
            val got = kotlinx.coroutines.withTimeoutOrNull(remaining.coerceAtLeast(1L)) { trigger.receive() }
            if (got != null) return true
            if (System.currentTimeMillis() >= deadline) break
        }
        return false
    }

    fun requestSync() {
        runCatching { trigger.trySend(true) }
    }

    fun requestPermission(permission: Boolean) {}
    private fun requestPermissionDummy() {}

    fun stop() {
        loopJob?.cancel()
        loopJob = null
        stopServer()
    }

    suspend fun syncNow(forcePush: Boolean = false): Unit = withContext(Dispatchers.IO) {
        if (!syncMutex.tryLock()) return@withContext
        try {
            val settings = getSettings()
            if (!settings.syncEnabled && !settings.lanSyncEnabled && !settings.autoImportAndroidBackup) {
                onStatus("Sync off")
                return@withContext
            }
            onStatus("Syncing…")
            val errors = mutableListOf<String>()
            val before = buildPayload().mergedKey()

            if (settings.autoImportAndroidBackup) {
                runCatching { scanAndroidBackups(settings, notify = false) }
                    .onFailure { errors += "Backup import: ${it.message}" }
            }

            var pulled = false
            var lastRemoteUpdatedAt = 0L

            suspend fun mergeRemote(payload: SyncPayload) {
                if (payload.deviceId.isNotBlank() && payload.deviceId == deviceId) return
                val applyPreferences = payload.updatedAt > (getSettings().lastSyncAt.takeIf { it > 0 } ?: 0L) ||
                    (before.isEmpty())
                pullApply(payload, applyPreferences)
                pulled = true
                lastRemoteUpdatedAt = maxOf(lastRemoteUpdatedAt, payload.updatedAt)
            }

            if (settings.syncEnabled && settings.syncFolder.isNotBlank()) {
                runCatching { syncFolder(settings, ::mergeRemote) }
                    .onFailure { errors += "Folder: ${it.message ?: it::class.simpleName}" }
            }
            if (settings.syncEnabled && settings.webDavUrl.isNotBlank()) {
                runCatching { syncWebDav(settings, ::mergeRemote) }
                    .onFailure { errors += "WebDAV: ${it.message ?: it::class.simpleName}" }
            }
            if (settings.syncEnabled && settings.lanPeerUrl.isNotBlank()) {
                runCatching { syncPeer(settings, ::mergeRemote) }
                    .onFailure { errors += "LAN peer: ${it.message ?: it::class.simpleName}" }
            }
            if (settings.lanSyncEnabled) {
                runCatching { ensureServer(settings.lanSyncPort) }
                    .onFailure { errors += "LAN server: ${it.message ?: it::class.simpleName}" }
            } else {
                stopServer()
            }

            val now = System.currentTimeMillis()
            onSynced(now)
            val after = buildPayload().mergedKey()
            if ((pulled || after != before || forcePush) && settings.syncEnabled) {
                if (settings.syncFolder.isNotBlank()) {
                    runCatching { pushFolder(settings, now) }
                        .onFailure { errors += "Folder write: ${it.message ?: it::class.simpleName}" }
                }
                if (settings.webDavUrl.isNotBlank()) {
                    runCatching { pushWebDav(settings, now) }
                        .onFailure { errors += "WebDAV write: ${it.message ?: it::class.simpleName}" }
                }
            }
            onStatus(
                when {
                    errors.isNotEmpty() -> "Sync issues: ${errors.joinToString("; ").take(180)}"
                    pulled -> "Synced ${java.time.LocalTime.now().withNano(0)}"
                    else -> "Synced ${java.time.LocalTime.now().withNano(0)}"
                },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            onStatus("Sync failed: ${e.message ?: e::class.simpleName}")
        } finally {
            syncMutex.unlock()
        }
    }

    private fun SyncPayload.mergedKey(): String = buildString {
        append(likedSongs.hashCode()).append('|')
        append(playlists.hashCode()).append('|')
        append(history.size).append('|')
        append(history.sumOf { it.listenedMs })
    }

    // ── Shared folder ────────────────────────────────────────────────────

    private fun syncFile(settings: DesktopSettings): File =
        File(settings.syncFolder.trim().trimEnd('/'), "yuma-sync.json")

    private suspend fun syncFolder(settings: DesktopSettings, mergeRemote: suspend (SyncPayload) -> Unit) {
        val file = syncFile(settings)
        if (file.exists() && file.length() > 0) {
            val text = withContext(Dispatchers.IO) { file.readText() }
            val payload = runCatching { json.decodeFromString<SyncPayload>(text) }.getOrNull()
            if (payload != null) mergeRemote(payload)
        }
    }

    private fun pushFolder(settings: DesktopSettings, now: Long) {
        val dir = File(settings.syncFolder.trim())
        if (!dir.exists()) dir.mkdirs()
        if (!dir.exists() || !dir.canWrite()) {
            throw IllegalStateException("Sync folder is not writable: ${dir.path}")
        }
        val file = syncFile(settings)
        val payload = buildPayload().copy(deviceId = deviceId, updatedAt = now)
        val tmp = File(dir, "yuma-sync.json.tmp-${System.nanoTime()}")
        tmp.writeText(json.encodeToString(payload))
        runCatching {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        }.onFailure {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    // ── WebDAV ───────────────────────────────────────────────────────────

    private fun davUrl(settings: DesktopSettings): String {
        val base = settings.webDavUrl.trim().trimEnd('/')
        return if (base.endsWith("yuma-sync.json")) base else "$base/yuma-sync.json"
    }

    private fun davRequest(url: String, settings: DesktopSettings): Request.Builder {
        val builder = Request.Builder().url(url)
        if (settings.webDavUser.isNotBlank()) {
            builder.header("Authorization", Credentials.basic(settings.webDavUser, settings.webDavPassword))
        }
        return builder
    }

    private suspend fun syncWebDav(settings: DesktopSettings, mergeRemote: suspend (SyncPayload) -> Unit) {
        val req = davRequest(davUrl(settings), settings).get().build()
        withContext(Dispatchers.IO) {
            http.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val text = resp.body?.string().orEmpty()
                    val payload = runCatching { json.decodeFromString<SyncPayload>(text) }.getOrNull()
                    if (payload != null) mergeRemote(payload)
                } else if (resp.code != 404) {
                    throw IllegalStateException("HTTP ${resp.code}")
                }
            }
        }
    }

    private suspend fun pushWebDav(settings: DesktopSettings, now: Long) {
        val payload = buildPayload().copy(deviceId = deviceId, updatedAt = now)
        val body = json.encodeToString(payload).toRequestBody("application/json; charset=utf-8".toMediaType())
        val req = davRequest(davUrl(settings), settings).put(body).build()
        withContext(Dispatchers.IO) {
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code}")
                }
            }
        }
    }

    // ── LAN peer pull ────────────────────────────────────────────────────

    private fun peerSyncUrl(raw: String): String {
        val base = raw.trim().trimEnd('/')
        return when {
            base.endsWith("/yuma/sync") -> base
            base.endsWith(".json") -> base
            else -> "$base/yuma/sync"
        }
    }

    private suspend fun syncPeer(settings: DesktopSettings, mergeRemote: suspend (SyncPayload) -> Unit) {
        val url = peerSyncUrl(settings.lanPeerUrl)
        val req = Request.Builder().url(url).get().build()
        var remote: SyncPayload? = null
        withContext(Dispatchers.IO) {
            http.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val text = resp.body?.string().orEmpty()
                    remote = runCatching { json.decodeFromString<SyncPayload>(text) }.getOrNull()
                } else {
                    throw IllegalStateException("HTTP ${resp.code}")
                }
            }
        }
        remote?.let { mergeRemote(it) }
        val now = System.currentTimeMillis()
        val payload = buildPayload().copy(deviceId = deviceId, updatedAt = now)
        val body = json.encodeToString(payload).toRequestBody("application/json; charset=utf-8".toMediaType())
        withContext(Dispatchers.IO) {
            runCatching {
                http.newCall(Request.Builder().url(url).post(body).build()).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val text = resp.body?.string().orEmpty()
                        val merged = runCatching { json.decodeFromString<SyncPayload>(text) }.getOrNull()
                        if (merged != null) mergeRemote(merged)
                    }
                }
            }
        }
    }

    // ── LAN HTTP server ──────────────────────────────────────────────────

    @Synchronized
    private fun ensureServer(port: Int) {
        if (server != null && serverPort == port) return
        stopServer()
        val srv = HttpServer.create(InetSocketAddress("0.0.0.0", port.coerceIn(1024, 65535)), 0)
        srv.executor = Executors.newFixedThreadPool(2) { r ->
            Thread(r, "yuma-lan-sync").apply { isDaemon = true }
        }
        srv.createContext("/yuma/ping") { exchange ->
            respondJson(exchange, 200, """{"app":"YumaPlayer","device":"$deviceId","name":"YumaPlayer Desktop"}""")
        }
        srv.createContext("/yuma/sync") { exchange -> handleSyncExchange(exchange) }
        srv.createContext("/") { exchange ->
            if (exchange.requestURI.path == "/yuma/sync.json") handleSyncExchange(exchange)
            else respondJson(exchange, 404, """{"error":"not found"}""")
        }
        srv.start()
        server = srv
        serverPort = port
    }

    private fun handleSyncExchange(exchange: HttpExchange) {
        runCatching {
            when (exchange.requestMethod.uppercase()) {
                "GET" -> {
                    val payload = buildPayload().copy(deviceId = deviceId, updatedAt = System.currentTimeMillis())
                    respondJson(exchange, 200, json.encodeToString(payload))
                }
                "POST" -> {
                    val body = exchange.requestBody.readBytes().decodeToString()
                    val remote = runCatching { json.decodeFromString<SyncPayload>(body) }.getOrNull()
                    if (remote == null) {
                        respondJson(exchange, 400, """{"error":"invalid payload"}""")
                        return@runCatching
                    }
                    scope.launch {
                        runCatching { pullApply(remote, true) }
                        requestSync()
                    }
                    val merged = buildPayload().copy(deviceId = deviceId, updatedAt = System.currentTimeMillis())
                    respondJson(exchange, 200, json.encodeToString(merged))
                }
                else -> respondJson(exchange, 405, """{"error":"method not allowed"}""")
            }
        }.onFailure {
            runCatching { respondJson(exchange, 500, """{"error":"${it.message?.replace("\"", "'")}"}""") }
        }
    }

    private fun respondJson(exchange: HttpExchange, code: Int, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        exchange.responseHeaders.add("Access-Control-Allow-Origin", "*")
        runCatching { exchange.sendResponseHeaders(code, bytes.size.toLong()) }
        runCatching { exchange.responseBody.use { it.write(bytes) } }
        runCatching { exchange.close() }
    }

    @Synchronized
    private fun stopServer() {
        runCatching { server?.stop(0) }
        server = null
        serverPort = -1
    }

    // ── Android backup auto-import ───────────────────────────────────────

    private suspend fun backupScanLoop() {
        val settings = getSettings()
        if (settings.autoImportAndroidBackup) {
            scanAndroidBackups(settings, notify = true)
        }
    }

    private suspend fun scanAndroidBackups(settings: DesktopSettings, notify: Boolean) {
        val candidates = findBackupCandidates(settings)
        if (candidates.isEmpty()) return
        val marker = runCatching { markerFile.readText().trim() }.getOrNull().orEmpty()
        for (file in candidates.sortedByDescending { it.lastModified() }) {
            val fingerprint = "${file.absolutePath}|${file.lastModified()}|${file.length()}"
            if (fingerprint == marker) continue
            val failedAt = failedFiles[fingerprint]
            if (failedAt != null && System.currentTimeMillis() - failedAt < 120_000) continue
            val result = runCatching { importBackup(file) }.getOrElse { Result.failure(it) }
            if (result.isSuccess) {
                runCatching { markerFile.writeText(fingerprint) }
                if (notify) {
                    onStatus(result.getOrNull() ?: "Imported Android backup")
                    requestSync()
                }
                return
            } else {
                failedFiles[fingerprint] = System.currentTimeMillis()
            }
        }
    }

    private fun findBackupCandidates(settings: DesktopSettings): List<File> {
        val dirs = linkedSetOf<File>()
        if (settings.androidBackupFolder.isNotBlank()) dirs += File(settings.androidBackupFolder.trim())
        if (settings.syncFolder.isNotBlank()) {
            val syncDir = File(settings.syncFolder.trim())
            if (syncDir.exists()) {
                // Files placed inside a `backups` subfolder or directly in sync folder.
                dirs += File(syncDir, "backups")
                dirs += syncDir
            }
        }
        val home = File(System.getProperty("user.home"))
        val common = listOf("Downloads", "Sync", "Nextcloud", "Dropbox", "Google Drive", "OneDrive")
        // Only scan well-known folders for clearly named Yuma backups.
        val commonCandidates = common.map { File(home, it) }.filter { it.isDirectory }
        val result = linkedSetOf<File>()
        val configured = settings.androidBackupFolder.isNotBlank()
        dirs.filter { it.isDirectory }.forEach { dir ->
            dir.walkTopDown().maxDepth(3).filter { f ->
                f.isFile && isBackupCandidate(f, strict = !configured && dir != File(home, "Downloads"))
            }.take(20).forEach { result += it }
        }
        if (dirs.isEmpty()) {
            // No explicit folder/sync folder configured: fall back to well-known
            // locations for clearly named Yuma backups.
            commonCandidates.forEach { dir ->
                dir.listFiles()?.filter { f ->
                    f.isFile && isBackupCandidate(f, strict = true)
                }?.sortedByDescending { it.lastModified() }?.take(5)?.forEach { result += it }
            }
            // Backups pulled with `adb pull` often land directly in the home directory.
            home.listFiles()?.filter { f ->
                f.isFile && isBackupCandidate(f, strict = true)
            }?.sortedByDescending { it.lastModified() }?.take(5)?.forEach { result += it }
        }
        return result.toList()
    }

    private fun isBackupCandidate(file: File, strict: Boolean): Boolean {
        val name = file.name.lowercase()
        val isJsonOrZip = name.endsWith(".zip") || name.endsWith(".json") || name.endsWith(".backup")
        if (!isJsonOrZip) return false
        if (name.startsWith("yuma-sync.json")) return false
        val looksLikeYuma = name.contains("yuma") || name.contains("archivetune") || name.contains("backup")
        if (strict && !looksLikeYuma) return false
        // For configured folder, accept any recent zip/json except sync file; for common dirs require the name hint.
        val ageMs = System.currentTimeMillis() - file.lastModified()
        if (strict && ageMs > 45L * 24 * 60 * 60 * 1000) return false
        return true
    }
}
