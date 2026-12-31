/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.player

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * mpv JSON IPC control for playback (`--no-video --idle=yes --input-ipc-server=...`).
 * Works on Linux/macOS (unix socket) and Windows (named pipe).
 */
class MpvPlayer(
    private val binary: String = System.getenv("YUMA_MPV_BIN")?.takeIf { it.isNotBlank() } ?: "mpv",
) {
    var onTimePos: ((Double) -> Unit)? = null
    var onDuration: ((Double) -> Unit)? = null
    var onPauseChanged: ((Boolean) -> Unit)? = null
    var onEnded: (() -> Unit)? = null
    var onError: ((String) -> Unit)? = null
    var onPlayingChanged: ((Boolean) -> Unit)? = null

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val startMutex = Mutex()
    private val writeMutex = Mutex()
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<JsonElement?>>()
    private val requestId = AtomicInteger(1)

    @Volatile private var process: Process? = null
    @Volatile private var writer: BufferedWriter? = null
    @Volatile private var readerThread: Thread? = null
    @Volatile private var started = false
    @Volatile private var loadedOnce = false
    @Volatile private var endedDispatched = false
    @Volatile var isPaused: Boolean = true
        private set
    @Volatile var durationSec: Double = 0.0
        private set
    @Volatile var timePosSec: Double = 0.0
        private set
    @Volatile var volume: Int = 100
        private set

    private val isWindows = System.getProperty("os.name").lowercase().contains("win")

    init {
        runCatching {
            Runtime.getRuntime().addShutdownHook(Thread({ runCatching { close() } }, "yuma-mpv-shutdown"))
        }
    }

    private fun ipcPath(): String =
        if (isWindows) {
            "\\\\.\\pipe\\yuma-mpv-${ProcessHandle.current().pid()}-${System.nanoTime()}"
        } else {
            File(System.getProperty("java.io.tmpdir"), "yuma-mpv-${ProcessHandle.current().pid()}.sock").absolutePath
        }

    private fun mpvCommandAndArgs(path: String, initialVolume: Int): List<String> = buildList {
        add(binary)
        add("--no-video")
        add("--idle=yes")
        add("--no-terminal")
        add("--input-ipc-server=$path")
        add("--volume=$initialVolume")
        add("--gapless-audio=yes")
        add("--audio-display=no")
        add("--force-window=no")
        add("--keep-open=no")
        add("--msg-level=all=error")
        add("--cache=yes")
        add("--demuxer-max-bytes=64MiB")
        add("--user-agent=Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36")
    }

    suspend fun ensureStarted(): Result<Unit> = withContext(Dispatchers.IO) {
        if (started && process?.isAlive == true) return@withContext Result.success(Unit)
        startMutex.withLock<Result<Unit>> {
            if (started && process?.isAlive == true) return@withLock Result.success(Unit)
            runCatching {
                val path = ipcPath()
                if (!isWindows) runCatching { File(path).delete() }
                val cmd = mpvCommandAndArgs(path, volume)
                val builder = ProcessBuilder(cmd)
                builder.redirectErrorStream(true)
                val proc = builder.start()
                process = proc
                // Drain mpv stdout/stderr to avoid blocking the process on a full pipe.
                Thread({
                    runCatching {
                        proc.inputStream.bufferedReader().useLines { lines ->
                            lines.forEach { line ->
                                if (line.contains("error", ignoreCase = true) || line.contains("failed", ignoreCase = true)) {
                                    runCatching { onError?.invoke(line) }
                                }
                            }
                        }
                    }
                }, "yuma-mpv-output").apply { isDaemon = true }.start()

                val streams = connectWithRetry(proc, path, 6000)
                readerThread = Thread({ readLoop(streams.first) }, "yuma-mpv-ipc").apply {
                    isDaemon = true
                    start()
                }
                writer = BufferedWriter(OutputStreamWriter(streams.second, Charsets.UTF_8))
                started = true
                loadedOnce = false
                command("observe_property", 1, "time-pos")
                command("observe_property", 2, "duration")
                command("observe_property", 3, "pause")
                command("observe_property", 4, "eof-reached")
                command("observe_property", 5, "core-idle")
                Unit
            }
        }
    }

    private fun connectWithRetry(proc: Process, path: String, timeoutMs: Long): Pair<java.io.InputStream, java.io.OutputStream> {
        val deadline = System.currentTimeMillis() + timeoutMs
        var lastError: Throwable? = null
        while (System.currentTimeMillis() < deadline) {
            if (!proc.isAlive) {
                throw IllegalStateException("mpv exited early (code ${proc.exitValue()}). Is mpv installed?")
            }
            try {
                if (isWindows) {
                    val raf = java.io.RandomAccessFile(path, "rw")
                    val input = object : java.io.InputStream() {
                        override fun read(): Int = raf.read()
                        override fun read(b: ByteArray, off: Int, len: Int): Int = raf.read(b, off, len)
                    }
                    val output = object : java.io.OutputStream() {
                        override fun write(b: Int) = raf.write(b)
                        override fun write(b: ByteArray, off: Int, len: Int) = raf.write(b, off, len)
                    }
                    return input to output
                }
                val channel = java.nio.channels.SocketChannel.open(
                    java.net.UnixDomainSocketAddress.of(path),
                )
                socketChannel = channel
                return java.nio.channels.Channels.newInputStream(channel) to java.nio.channels.Channels.newOutputStream(channel)
            } catch (e: Throwable) {
                lastError = e
                Thread.sleep(100)
            }
        }
        throw IllegalStateException("Could not connect to mpv IPC: ${lastError?.message}", lastError)
    }

    @Volatile
    private var socketChannel: java.nio.channels.SocketChannel? = null

    private fun readLoop(stream: java.io.InputStream) {
        try {
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).useLines { lines ->
                lines.forEach { line -> handleLine(line) }
            }
        } catch (_: Throwable) {
        } finally {
            pending.values.forEach { it.complete(null) }
            pending.clear()
        }
    }

    private fun handleLine(line: String) {
        if (line.isBlank()) return
        val obj = runCatching { json.parseToJsonElement(line) as? JsonObject }.getOrNull() ?: return
        val requestIdValue = obj["request_id"]?.jsonPrimitive?.intOrNull
        if (requestIdValue != null) {
            pending.remove(requestIdValue)?.complete(obj["data"] ?: obj["error"])
            return
        }
        val event = obj["event"]?.jsonPrimitive?.contentOrNull ?: return
        when (event) {
            "property-change" -> {
                val name = obj["name"]?.jsonPrimitive?.contentOrNull
                val data = obj["data"]
                when (name) {
                    "time-pos" -> {
                        val value = (data as? JsonPrimitive)?.doubleOrNull ?: 0.0
                        timePosSec = value
                        onTimePos?.invoke(value)
                    }
                    "duration" -> {
                        val value = (data as? JsonPrimitive)?.doubleOrNull ?: 0.0
                        durationSec = value
                        onDuration?.invoke(value)
                    }
                    "pause" -> {
                        val value = (data as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: false
                        isPaused = value
                        onPauseChanged?.invoke(value)
                    }
                    "eof-reached" -> {
                        val value = (data as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: false
                        if (value && loadedOnce) dispatchEnded()
                    }
                }
            }
            "end-file" -> {
                val reason = obj["reason"]?.jsonPrimitive?.contentOrNull
                if (reason == "error") {
                    onError?.invoke("Playback error: ${obj["error"]?.jsonPrimitive?.contentOrNull ?: "unknown"}")
                    dispatchEnded()
                }
                // "stop"/"redirect"/"quit" happen on intentional loadfile/stop/quit; never auto-advance for those.
            }
            "start-file" -> {
                endedDispatched = false
                onPlayingChanged?.invoke(true)
            }
            "playback-restart" -> onPlayingChanged?.invoke(true)
        }
    }

    private fun dispatchEnded() {
        if (endedDispatched) return
        endedDispatched = true
        onEnded?.invoke()
    }

    private suspend fun commandBlocking(vararg args: Any): JsonElement? {
        ensureStarted().getOrElse { throw it }
        return withContext(Dispatchers.IO) {
            val id = requestId.getAndIncrement()
            val deferred = CompletableDeferred<JsonElement?>()
            pending[id] = deferred
            val commandArray = buildJsonArray {
                args.forEach { arg ->
                    when (arg) {
                        is JsonElement -> add(arg)
                        is Number -> add(JsonPrimitive(arg))
                        is Boolean -> add(JsonPrimitive(arg))
                        else -> add(JsonPrimitive(arg.toString()))
                    }
                }
            }
            val payload = buildJsonObject {
                put("command", commandArray)
                put("request_id", id)
            }
            try {
                writeMutex.withLock {
                    val w = writer ?: throw IllegalStateException("mpv is not connected")
                    w.write(payload.toString())
                    w.newLine()
                    w.flush()
                }
            } catch (e: Throwable) {
                pending.remove(id)
                throw e
            }
            runCatching {
                withTimeout(5_000) { deferred.await() }
            }.getOrNull()
        }
    }

    private suspend fun command(vararg args: Any): JsonElement? = runCatching { commandBlocking(*args) }.getOrNull()

    suspend fun load(
        url: String,
        headers: Map<String, String> = emptyMap(),
        startPaused: Boolean = false,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            ensureStarted().getOrThrow()
            endedDispatched = false
            loadedOnce = true
            timePosSec = 0.0
            durationSec = 0.0
            val headerArray = buildJsonArray {
                headers.forEach { (k, v) -> add(JsonPrimitive("$k: $v")) }
            }
            commandBlocking("set_property", "http-header-fields", headerArray)
            commandBlocking("set_property", "pause", startPaused)
            val result = commandBlocking("loadfile", url, "replace")
            val resultObj = result as? JsonObject
            if (resultObj?.get("error")?.jsonPrimitive?.contentOrNull?.let { it != "success" } == true) {
                throw IllegalStateException("mpv loadfile failed: ${resultObj["error"]}")
            }
            isPaused = startPaused
            onPauseChanged?.invoke(startPaused)
            Unit
        }
    }

    suspend fun play() {
        command("set_property", "pause", false)
    }

    suspend fun pause() {
        command("set_property", "pause", true)
    }

    suspend fun stop() {
        runCatching { commandBlocking("stop") }
        runCatching { commandBlocking("set_property", "pause", true) }
        isPaused = true
        onPauseChanged?.invoke(true)
    }

    suspend fun seekTo(seconds: Double) {
        val target = seconds.coerceAtLeast(0.0)
        runCatching { commandBlocking("seek", target, "absolute+exact") }
        timePosSec = target
        onTimePos?.invoke(target)
    }

    suspend fun setVolume(percent: Int) {
        val v = percent.coerceIn(0, 130)
        volume = v
        // mpv volume property is 0..100 (above 100 allowed with --volume-max)
        runCatching { commandBlocking("set_property", "volume", v) }
    }

    suspend fun setAudioFilter(filter: String) {
        val value = filter.trim()
        runCatching {
            if (value.isEmpty()) {
                commandBlocking("set_property", "af", "")
            } else {
                commandBlocking("set_property", "af", value)
            }
        }
    }

    suspend fun setSpeed(speed: Double) {
        runCatching { commandBlocking("set_property", "speed", speed.coerceIn(0.25, 4.0)) }
    }

    fun close() {
        runCatching {
            val proc = process
            val w = writer
            if (w != null && proc != null && proc.isAlive) {
                runCatching {
                    w.write(buildJsonObject { put("command", buildJsonArray { add(JsonPrimitive("quit")) }) }.toString())
                    w.newLine()
                    w.flush()
                }
            }
            runCatching { writer?.close() }
            runCatching { socketChannel?.close() }
            runCatching { proc?.waitFor(300, java.util.concurrent.TimeUnit.MILLISECONDS) }
            runCatching { proc?.destroy() }
            if (proc != null && proc.isAlive) runCatching { proc.destroyForcibly() }
        }
        runCatching { if (!isWindows) File(ipcPath()).delete() }
        started = false
        writer = null
        process = null
    }
}
