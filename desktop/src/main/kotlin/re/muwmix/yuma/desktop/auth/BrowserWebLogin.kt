/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.auth

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import re.muwmix.yuma.innertube.utils.hasYouTubeLoginCookie
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.WebSocket
import java.nio.file.Files
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Desktop sign-in using an installed Chromium-based browser controlled through
 * the DevTools protocol. Google blocks embedded JavaFX WebKit logins with
 * "This browser or app may not be secure", so we launch a real browser window
 * with an isolated temporary profile, read the authenticated YouTube cookies
 * over CDP, scrape VISITOR_DATA/DATASYNC_ID/PO_TOKEN and close the browser.
 */
object BrowserWebLogin {
    const val DEFAULT_LOGIN_URL =
        "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"

    private val active = AtomicBoolean(false)

    fun isActive(): Boolean = active.get()

    /**
     * Starts the external-browser login flow. Returns false when no suitable
     * Chromium-based browser is installed, so the caller can fall back to the
     * embedded JavaFX WebView.
     */
    fun open(
        startUrl: String,
        onResult: (cookie: String, visitorData: String?, dataSyncId: String?, poToken: String?) -> Unit,
        onClosed: () -> Unit,
        onError: (String) -> Unit,
    ): Boolean {
        val browser = findBrowser()
        if (browser == null) return false
        if (!active.compareAndSet(false, true)) return true

        val profileDir = runCatching { Files.createTempDirectory("yuma-login-profile-").toFile() }.getOrNull()
        val port = runCatching { freePort() }.getOrNull()
        if (profileDir == null || port == null) {
            active.set(false)
            onError("Could not prepare a temporary browser profile for sign-in.")
            return true
        }

        val command = mutableListOf(
            browser,
            "--user-data-dir=${profileDir.absolutePath}",
            "--remote-debugging-port=$port",
            "--remote-allow-origins=*",
            "--no-first-run",
            "--no-default-browser-check",
            "--disable-search-engine-choice-screen",
            "--disable-sync",
            "--new-window",
            startUrl.ifBlank { DEFAULT_LOGIN_URL },
        )
        val process = try {
            ProcessBuilder(command)
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start()
        } catch (t: Throwable) {
            active.set(false)
            cleanupProfile(profileDir)
            onError("Could not launch browser sign-in (${t.message ?: t::class.simpleName}).")
            return true
        }

        runCatching { System.err.println("[Login] opened browser sign-in using $browser on port $port") }
        Thread({
            try {
                pollBrowser(port, process, profileDir, onResult, onClosed, onError)
            } finally {
                active.set(false)
            }
        }, "yuma-browser-login").apply { isDaemon = true }.start()
        return true
    }

    private data class CdpTarget(
        val id: String,
        val type: String,
        val title: String,
        val url: String,
        val wsUrl: String,
    )

    private fun pollBrowser(
        port: Int,
        process: Process,
        profileDir: File,
        onResult: (cookie: String, visitorData: String?, dataSyncId: String?, poToken: String?) -> Unit,
        onClosed: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val http = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(900)).build()
        var connection: CdpConnection? = null
        var connectionTarget: String? = null
        var browserWsUrl: String? = null
        var cdpEverUp = false
        var lastCdpSeen = 0L
        val startedAt = System.currentTimeMillis()
        val deadline = startedAt + 15L * 60 * 1000
        var lastTicks = 0
        var finished = false
        var failure: String? = null
        var cancelled = false

        try {
            while (!Thread.currentThread().isInterrupted) {
                val now = System.currentTimeMillis()
                if (now > deadline) {
                    failure = "Sign-in timed out. Please try again."
                    break
                }
                val version = httpGetJson(http, "http://127.0.0.1:$port/json/version") as? JsonObject
                if (version == null) {
                    if (!cdpEverUp && now - startedAt > 30_000) {
                        failure = "The browser did not start its sign-in session."
                        break
                    }
                    if (cdpEverUp && now - lastCdpSeen > 4_000) {
                        cancelled = true
                        break
                    }
                    Thread.sleep(400)
                    continue
                }
                cdpEverUp = true
                lastCdpSeen = now
                browserWsUrl = version["webSocketDebuggerUrl"]?.jsonPrimitive?.contentOrNull ?: browserWsUrl

                val targets = (httpGetJson(http, "http://127.0.0.1:$port/json/list") as? JsonArray)
                    ?.mapNotNull { it.toTarget() }
                    .orEmpty()
                val pages = targets.filter { it.type == "page" && it.url.startsWith("http") }
                val page = pages.firstOrNull { isMusicYouTube(it.url) }
                    ?: pages.firstOrNull { hostOf(it.url) == "accounts.google.com" }
                    ?: pages.firstOrNull { hostOf(it.url).endsWith("google.com") }
                    ?: pages.firstOrNull { hostOf(it.url).endsWith("youtube.com") }
                    ?: pages.firstOrNull()

                if (page == null) {
                    Thread.sleep(500)
                    continue
                }
                if (connection == null || !connection.isAlive || connectionTarget != page.id) {
                    connection?.close()
                    connection = runCatching { CdpConnection(page.wsUrl) }.getOrNull()
                    connectionTarget = page.id
                }
                val cdp = connection
                if (cdp == null) {
                    Thread.sleep(500)
                    continue
                }

                val cookie = cookiesFrom(cdp.call("Network.getAllCookies"))
                if (cookie != null && hasYouTubeLoginCookie(cookie)) {
                    val onYouTube = hostOf(page.url).let { it == "youtube.com" || it.endsWith(".youtube.com") }
                    if (onYouTube) {
                        lastTicks++
                        val data = extractLoginData(cdp)
                        val dataSync = data["dataSync"]
                        if (lastTicks >= 2 || !dataSync.isNullOrBlank()) {
                            finished = true
                            onResult(cookie, data["visitor"], dataSync, data["poToken"])
                            break
                        }
                    }
                }
                Thread.sleep(750)
            }
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (t: Throwable) {
            failure = "Sign-in failed: ${t.message ?: t::class.simpleName}"
        } finally {
            connection?.close()
            if (browserWsUrl != null) {
                runCatching {
                    val browser = CdpConnection(browserWsUrl)
                    browser.call("Browser.close", timeoutMs = 700)
                    browser.close()
                }
            }
            runCatching {
                process.descendants().forEach { it.destroy() }
                process.destroy()
            }
            runCatching { process.waitFor(1500, TimeUnit.MILLISECONDS) }
            if (process.isAlive) {
                runCatching { process.descendants().forEach { it.destroyForcibly() } }
                runCatching { process.destroyForcibly() }
            }
            cleanupProfile(profileDir)
            if (!finished && failure != null) {
                runCatching { onError(failure) }
            } else if (!finished && cancelled) {
                runCatching { onClosed() }
            }
        }
    }

    private fun JsonElement.toTarget(): CdpTarget? {
        val obj = this as? JsonObject ?: return null
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val wsUrl = obj["webSocketDebuggerUrl"]?.jsonPrimitive?.contentOrNull ?: return null
        val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: ""
        val url = obj["url"]?.jsonPrimitive?.contentOrNull ?: ""
        val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: ""
        return CdpTarget(id, type, title, url, wsUrl)
    }

    private fun httpGetJson(http: HttpClient, url: String): JsonElement? = runCatching {
        val request = HttpRequest.newBuilder(URI(url))
            .timeout(Duration.ofSeconds(2))
            .GET()
            .build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() == 200) Json.parseToJsonElement(response.body()) else null
    }.getOrNull()

    private fun cookiesFrom(result: JsonObject?): String? {
        val array = result?.get("cookies")?.jsonArray ?: return null
        val nowSec = System.currentTimeMillis() / 1000.0
        data class C(val name: String, val value: String, val domain: String, val path: String)
        val cookies = array.mapNotNull { element ->
            val obj = element.jsonObject
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val value = obj["value"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val domain = obj["domain"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            if (domain != "youtube.com" && !domain.endsWith(".youtube.com")) return@mapNotNull null
            val expires = obj["expires"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: -1.0
            if (expires > 0 && expires < nowSec) return@mapNotNull null
            val path = obj["path"]?.jsonPrimitive?.contentOrNull ?: "/"
            C(name, value, domain, path)
        }.sortedWith(compareBy({ it.domain.length }, { it.path.length }))
        if (cookies.isEmpty()) return null
        val merged = linkedMapOf<String, String>()
        cookies.forEach { merged[it.name] = it.value }
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private val JS_LOGIN_DATA =
        """(function(){try{
          var out={visitor:"",dataSync:"",poToken:""};
          function s(v){return v===undefined||v===null?"":String(v);}
          var c=window.ytcfg;
          if(c){try{if(c.get){out.visitor=s(c.get('VISITOR_DATA'))||out.visitor;out.dataSync=s(c.get('DATASYNC_ID'))||out.dataSync;out.poToken=s(c.get('PO_TOKEN'))||out.poToken;}}catch(e){}try{var d=c.data_||{};out.visitor=s(d.VISITOR_DATA)||out.visitor;out.dataSync=s(d.DATASYNC_ID)||out.dataSync;out.poToken=s(d.PO_TOKEN)||out.poToken;}catch(e){}}
          try{var y=window.yt&&window.yt.config_||{};out.visitor=s(y.VISITOR_DATA)||out.visitor;out.dataSync=s(y.DATASYNC_ID)||out.dataSync;out.poToken=s(y.PO_TOKEN)||out.poToken;}catch(e){}
          try{var scripts=document.querySelectorAll('script');for(var i=0;i<scripts.length;i++){var t=scripts[i].textContent||"";if(!out.visitor){var m=t.match(/"VISITOR_DATA":"([^"]+)"/);if(m)out.visitor=m[1];}if(!out.dataSync){var q=t.match(/"DATASYNC_ID":"([^"]+)"/);if(q)out.dataSync=q[1];}if(!out.poToken){var p=t.match(/"PO_TOKEN":"([^"]+)"/);if(p)out.poToken=p[1];}}}catch(e){}
          return JSON.stringify(out);
        }catch(e){return "";}})()"""

    private fun extractLoginData(cdp: CdpConnection): Map<String, String?> {
        val params = buildJsonObject {
            put("expression", JS_LOGIN_DATA)
            put("returnByValue", true)
            put("awaitPromise", true)
        }
        val result = cdp.call("Runtime.evaluate", params) ?: return emptyMap()
        val raw = result["result"]?.jsonObject?.get("value")?.jsonPrimitive?.contentOrNull ?: return emptyMap()
        if (raw.isBlank()) return emptyMap()
        val parsed = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return emptyMap()
        fun value(key: String): String? = parsed[key]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "null" && it != "undefined" }
        return mapOf(
            "visitor" to value("visitor"),
            "dataSync" to value("dataSync"),
            "poToken" to value("poToken"),
        )
    }

    private fun isMusicYouTube(url: String): Boolean = hostOf(url) == "music.youtube.com"

    private fun hostOf(url: String): String =
        runCatching { URI(url).host?.lowercase().orEmpty() }.getOrDefault("")

    private fun freePort(): Int = ServerSocket(0, 0, InetAddress.getByName("127.0.0.1")).use { it.localPort }

    private fun cleanupProfile(dir: File) {
        repeat(8) {
            if (!dir.exists()) return
            val deleted = runCatching { dir.deleteRecursively() }.getOrDefault(false)
            if (deleted || !dir.exists()) return
            runCatching { Thread.sleep(300) }
        }
        runCatching { dir.deleteOnExit() }
    }

    private fun findOnPath(name: String): String? {
        if (name.contains('/') || name.contains(File.separatorChar)) {
            val file = File(name)
            return if (file.isFile && file.canExecute()) file.absolutePath else null
        }
        val pathEnv = System.getenv("PATH").orEmpty()
        val isWindows = System.getProperty("os.name").lowercase().contains("win")
        val extensions = if (isWindows) {
            (System.getenv("PATHEXT") ?: ".EXE;.CMD;.BAT").split(';').filter { it.isNotBlank() }
        } else {
            listOf("")
        }
        for (dir in pathEnv.split(File.pathSeparatorChar)) {
            if (dir.isBlank()) continue
            for (ext in extensions) {
                val file = File(dir, if (isWindows) name + ext.lowercase() else name + ext)
                if (file.isFile && (isWindows || file.canExecute())) return file.absolutePath
            }
        }
        return null
    }

    private fun findBrowser(): String? {
        val override = System.getenv("YUMA_LOGIN_BROWSER")?.trim().orEmpty()
        if (override.isNotEmpty()) findOnPath(override)?.let { return it }

        val os = System.getProperty("os.name").lowercase()
        if (os.contains("mac")) {
            val candidates = listOf(
                "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
                "/Applications/Chromium.app/Contents/MacOS/Chromium",
                "/Applications/Brave Browser.app/Contents/MacOS/Brave Browser",
                "/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge",
                "/Applications/Vivaldi.app/Contents/MacOS/Vivaldi",
                "/Applications/Opera.app/Contents/MacOS/Opera",
            )
            return candidates.firstOrNull { File(it).canExecute() }
        }
        if (os.contains("win")) {
            val roots = listOf(
                System.getenv("ProgramFiles"),
                System.getenv("ProgramFiles(x86)"),
                System.getenv("LOCALAPPDATA"),
            ).filterNotNull().filter { it.isNotBlank() }
            val rel = listOf(
                "Google\\Chrome\\Application\\chrome.exe",
                "Chromium\\Application\\chrome.exe",
                "BraveSoftware\\Brave-Browser\\Application\\brave.exe",
                "Microsoft\\Edge\\Application\\msedge.exe",
                "Vivaldi\\Application\\vivaldi.exe",
                "Programs\\Opera\\opera.exe",
                "Programs\\Opera GX\\opera.exe",
            )
            for (root in roots) {
                for (path in rel) {
                    val file = File(root, path)
                    if (file.isFile) return file.absolutePath
                }
            }
            listOf("chrome.exe", "msedge.exe", "brave.exe", "chromium.exe", "opera.exe", "vivaldi.exe")
                .forEach { findOnPath(it)?.let { found -> return found } }
            return null
        }

        val names = listOf(
            "google-chrome-stable", "google-chrome", "chromium", "chromium-browser",
            "brave-browser", "brave", "microsoft-edge-stable", "microsoft-edge",
            "vivaldi-stable", "vivaldi", "opera", "opera-gx", "opera-gx-stable",
        )
        names.forEach { findOnPath(it)?.let { found -> return found } }
        val fixed = listOf(
            "/opt/google/chrome/google-chrome",
            "/usr/lib/chromium/chromium",
            "/snap/bin/chromium",
            "/usr/lib/opera/opera",
            "/usr/lib/opera-gx/opera",
        )
        return fixed.firstOrNull { File(it).canExecute() }
    }

    private class CdpConnection(wsUrl: String) : AutoCloseable {
        private val buffer = StringBuilder()
        private val pending = ConcurrentHashMap<Int, CompletableFuture<JsonObject>>()
        private val nextId = AtomicInteger(1)
        private val failed = AtomicBoolean(false)
        private val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()
        private val socket: WebSocket

        init {
            val listener = object : WebSocket.Listener {
                override fun onOpen(webSocket: WebSocket) {
                    webSocket.request(1)
                }

                override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
                    synchronized(buffer) {
                        buffer.append(data)
                        if (last) {
                            val text = buffer.toString()
                            buffer.setLength(0)
                            handleMessage(text)
                        }
                    }
                    webSocket.request(1)
                    return null
                }

                override fun onError(webSocket: WebSocket, error: Throwable) {
                    failed.set(true)
                    failAll(error)
                }

                override fun onClose(webSocket: WebSocket, statusCode: Int, reason: String): CompletionStage<*>? {
                    failed.set(true)
                    failAll(IllegalStateException("CDP socket closed"))
                    return null
                }
            }
            socket = client.newWebSocketBuilder()
                .connectTimeout(Duration.ofSeconds(6))
                .buildAsync(URI(wsUrl), listener)
                .get(8, TimeUnit.SECONDS)
        }

        val isAlive: Boolean get() = !failed.get()

        private fun handleMessage(text: String) {
            val obj = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
            val id = obj["id"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: return
            pending.remove(id)?.complete(obj)
        }

        private fun failAll(error: Throwable) {
            pending.values.forEach { it.completeExceptionally(error) }
            pending.clear()
        }

        fun call(method: String, params: JsonObject? = null, timeoutMs: Long = 5000): JsonObject? {
            if (failed.get()) return null
            val id = nextId.getAndIncrement()
            val future = CompletableFuture<JsonObject>()
            pending[id] = future
            val message = buildJsonObject {
                put("id", id)
                put("method", method)
                if (params != null) put("params", params)
            }
            return try {
                socket.sendText(message.toString(), true).get(2, TimeUnit.SECONDS)
                val response = future.get(timeoutMs, TimeUnit.MILLISECONDS)
                if (response["error"] != null) null else response["result"]?.jsonObject
            } catch (t: Throwable) {
                pending.remove(id)
                null
            }
        }

        override fun close() {
            runCatching { socket.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(1, TimeUnit.SECONDS) }
            runCatching { socket.abort() }
        }
    }
}
