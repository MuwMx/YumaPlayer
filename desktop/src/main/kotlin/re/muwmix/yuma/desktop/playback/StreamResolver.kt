/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.playback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import re.muwmix.yuma.desktop.data.DesktopSettings
import re.muwmix.yuma.desktop.platform.DesktopPlatform
import re.muwmix.yuma.flaccore.model.TrackQuery
import re.muwmix.yuma.innertube.SearchFilter
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.YouTubeClient
import re.muwmix.yuma.innertube.models.response.PlayerResponse
import re.muwmix.yuma.innertube.network.AuthSessionStore
import re.muwmix.yuma.innertube.pages.NewPipeUtils
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ResolvedStream(
    val url: String,
    val headers: Map<String, String>,
    val origin: String,
    val expiresAtMs: Long,
    val qualityLabel: String? = null,
)

class StreamResolutionException(message: String) : Exception(message)

object StreamResolver {
    private data class CacheEntry(val stream: ResolvedStream, val key: String)

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    var diagnostic: ((String) -> Unit)? = null

    fun clearCache() = cache.clear()

    private fun log(message: String) {
        runCatching { diagnostic?.invoke(message) }
    }

    private fun isLocal(song: SongItem): Boolean {
        val id = song.id
        return id.startsWith("local:") ||
            id.startsWith("file:") ||
            id.startsWith("/") ||
            runCatching { File(id).exists() }.getOrDefault(false)
    }

    private fun localUrl(song: SongItem): String? {
        val id = song.id
        val path = when {
            id.startsWith("local:") -> id.removePrefix("local:")
            id.startsWith("file:") -> runCatching { java.net.URI(id).path }.getOrNull() ?: id.removePrefix("file:")
            else -> id
        }
        val file = File(path)
        if (file.exists()) return file.absolutePath
        return null
    }

    suspend fun resolve(song: SongItem, settings: DesktopSettings): Result<ResolvedStream> =
        runCatching {
            if (isLocal(song)) {
                val url = localUrl(song) ?: throw StreamResolutionException("Local file not found: ${song.id}")
                return@runCatching ResolvedStream(
                    url = url,
                    headers = emptyMap(),
                    origin = "local",
                    expiresAtMs = Long.MAX_VALUE,
                    qualityLabel = "Local file",
                )
            }
            val cacheableKey = "${song.id}|${settings.flacQuality}|${settings.useLossless}|${settings.qobuzEnabled}|${settings.monochromeEnabled}|${settings.streamClient}"
            cache[song.id]?.takeIf { it.key == cacheableKey && it.stream.expiresAtMs > System.currentTimeMillis() + 15_000 }?.let {
                return@runCatching it.stream
            }

            val stream = if (settings.losslessFirst) {
                tryLossless(song, settings) ?: tryYouTube(song, settings)
            } else {
                tryYouTube(song, settings) ?: tryLossless(song, settings)
            } ?: throw StreamResolutionException("No playable stream found for '${song.title}'")

            if (stream.expiresAtMs > System.currentTimeMillis() + 30_000) {
                cache[song.id] = CacheEntry(stream, cacheableKey)
            }
            stream
        }

    private suspend fun tryLossless(song: SongItem, settings: DesktopSettings): ResolvedStream? {
        if (!settings.useLossless) return null
        if (!settings.qobuzEnabled && !settings.monochromeEnabled) return null
        val artist = song.artists.joinToString(", ") { it.name }
        if (artist.isBlank() || song.title.isBlank()) return null
        val quality = when (settings.flacQuality.uppercase()) {
            "CD" -> 6
            "HI_RES" -> 7
            else -> 27
        }
        val query = TrackQuery(
            artist = artist,
            title = song.title,
            album = song.album?.name,
            durationMs = song.duration?.let { it * 1000L },
            explicit = song.explicit,
        )
        return try {
            log("lossless: resolving '${song.title}' by '$artist' (quality=$quality)")
            val result = withContext(Dispatchers.IO) {
                runCatching { DesktopPlatform.flacRegistry.resolve(query, quality) }.getOrNull()
            }
            if (result == null) {
                log("lossless: no match for '${song.title}'")
                return null
            }
            log("lossless: ${result.origin} matched '${song.title}' codec=${result.codec} bits=${result.bitsPerSample} sr=${result.sampleRateHz}")
            val label = buildString {
                append(result.codec ?: "FLAC")
                result.bitsPerSample?.let { append(" ${it}bit") }
                result.sampleRateHz?.let { append(" / ${it / 1000.0} kHz") }
            }
            ResolvedStream(
                url = result.url,
                headers = mapOf("User-Agent" to "YumaPlayer-Desktop/1.3"),
                origin = result.origin,
                expiresAtMs = result.expiresAtMs,
                qualityLabel = label,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            log("lossless: error ${e.message}")
            null
        }
    }

    private fun selectedClients(settings: DesktopSettings): List<YouTubeClient> {
        val auth = YouTube.currentPlaybackAuthState()
        val preferred = when (settings.streamClient.uppercase()) {
            "IOS" -> YouTubeClient.IOS
            "TVHTML5" -> YouTubeClient.TVHTML5
            "ANDROID_VR" -> if (auth.hasPlaybackLoginContext) YouTubeClient.ANDROID_MUSIC else YouTubeClient.ANDROID_VR_NO_AUTH
            "ANDROID_MUSIC" -> YouTubeClient.ANDROID_MUSIC
            else -> YouTubeClient.WEB_REMIX
        }
        val fallbacks = listOfNotNull(
            YouTubeClient.WEB_REMIX,
            YouTubeClient.IOS,
            YouTubeClient.ANDROID_MUSIC,
            YouTubeClient.ANDROID_VR_NO_AUTH,
            YouTubeClient.TVHTML5,
            YouTubeClient.WEB,
            YouTubeClient.MOBILE,
            YouTubeClient.IPADOS,
        )
        return (listOf(preferred) + fallbacks).distinct()
    }

    private fun audioCandidates(response: PlayerResponse): List<PlayerResponse.StreamingData.Format> {
        val adaptive = response.streamingData?.adaptiveFormats.orEmpty()
        val formats = adaptive.filter { format ->
            format.mimeType.startsWith("audio/") && (format.url != null || format.signatureCipher != null || format.cipher != null)
        }
        if (formats.isEmpty()) return emptyList()
        // Prefer AAC/MP4 for broadest compatibility, then highest bitrate; fall back to Opus/WebM.
        val mp4 = formats.filter { it.mimeType.contains("mp4", ignoreCase = true) }
        val webm = formats.filterNot { it.mimeType.contains("mp4", ignoreCase = true) }
        val orderedMp4 = mp4.sortedWith(compareByDescending<PlayerResponse.StreamingData.Format> { it.bitrate }.thenByDescending { it.audioQuality ?: "" })
        val orderedWebm = webm.sortedByDescending { it.bitrate }
        return (orderedMp4 + orderedWebm).take(4)
    }

    private val videoIdRegex = Regex("^[A-Za-z0-9_-]{11}$")

    private fun normalizeText(value: String): String =
        value.lowercase()
            .replace(Regex("\\([^)]*\\)|\\[[^\\]]*\\]"), " ")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()

    private fun matchScore(song: SongItem, candidate: SongItem): Int {
        val title = normalizeText(song.title)
        val candidateTitle = normalizeText(candidate.title)
        var score = 0
        if (title.isNotEmpty() && candidateTitle.isNotEmpty()) {
            score += when {
                title == candidateTitle -> 120
                candidateTitle.contains(title) || title.contains(candidateTitle) -> 70
                else -> {
                    val tokens = title.split(' ').filter { it.length > 2 }
                    if (tokens.isEmpty()) 0 else tokens.count { it in candidateTitle } * 40 / tokens.size
                }
            }
        }
        val artists = song.artists.map { normalizeText(it.name) }.filter { it.isNotBlank() }
        val candidateArtists = normalizeText(candidate.artists.joinToString(" ") { it.name })
        val artistMatched = artists.any { artist ->
            candidateArtists.contains(artist) || artist.split(' ').any { it.length > 2 && it in candidateArtists }
        }
        if (artistMatched) score += 40
        val d1 = song.duration
        val d2 = candidate.duration
        if (d1 != null && d2 != null) {
            val diff = kotlin.math.abs(d1 - d2)
            score += when {
                diff <= 4 -> 20
                diff <= 15 -> 8
                else -> 0
            }
        }
        return score
    }

    private suspend fun searchVideoId(song: SongItem): String? {
        val artists = song.artists.joinToString(" ") { it.name }.trim()
        val query = buildString {
            append(song.title.trim())
            if (artists.isNotBlank()) append(' ').append(artists)
        }.trim()
        if (query.isBlank()) return null
        val results = withContext(Dispatchers.IO) {
            runCatching { YouTube.search(query, filter = SearchFilter.FILTER_SONG).getOrNull() }.getOrNull()
        }
        val candidates = results?.items?.filterIsInstance<SongItem>()?.filter { it.id.isNotBlank() }.orEmpty()
        if (candidates.isEmpty()) {
            log("search: no result for '$query'")
            return null
        }
        val best = candidates.maxByOrNull { matchScore(song, it) } ?: return null
        log("search: '$query' -> ${best.id} '${best.title}'")
        return best.id
    }

    private suspend fun tryYouTube(song: SongItem, settings: DesktopSettings): ResolvedStream? {
        // Real video IDs can be played directly. Spotify imports and other synthetic IDs
        // are matched to YouTube Music through search first.
        if (!song.id.startsWith("spotify:") && videoIdRegex.matches(song.id)) {
            resolveYouTubeId(song.id, settings)?.let { return it }
        }
        val searchedId = searchVideoId(song) ?: return null
        if (searchedId == song.id) return null
        return resolveYouTubeId(searchedId, settings)
    }

    private suspend fun resolveYouTubeId(videoId: String, settings: DesktopSettings): ResolvedStream? {
        val auth = YouTube.currentPlaybackAuthState()
        for (client in selectedClients(settings)) {
            val playerResponse = withContext(Dispatchers.IO) {
                runCatching {
                    YouTube.player(videoId = videoId, client = client, authState = auth).getOrNull()
                }.onFailure { error ->
                    log("youtube(${client.clientName}): player failed for $videoId (${error.message ?: error::class.simpleName})")
                }.getOrNull()
            } ?: continue
            val formats = audioCandidates(playerResponse)
            if (formats.isEmpty()) {
                log("youtube(${client.clientName}): no audio formats for $videoId")
                continue
            }
            for (format in formats) {
                val url = withContext(Dispatchers.IO) {
                    runCatching {
                        NewPipeUtils.getStreamUrl(format, videoId, client, auth).getOrNull()
                    }.getOrNull()
                }
                if (url.isNullOrBlank()) continue
                val headers = buildHeaders(client)
                val expiresMs = System.currentTimeMillis() +
                    ((playerResponse.streamingData?.expiresInSeconds ?: 21_600) * 1000L) - 60_000L
                log("youtube(${client.clientName}): resolved $videoId mime=${format.mimeType} bitrate=${format.bitrate}")
                return ResolvedStream(
                    url = url,
                    headers = headers,
                    origin = "youtube:${client.clientName}",
                    expiresAtMs = expiresMs,
                    qualityLabel = format.audioQuality ?: "${format.bitrate / 1000} kbps",
                )
            }
        }
        // Last resort: yt-dlp if installed.
        return tryYtDlp(videoId)
    }

    private fun buildHeaders(client: YouTubeClient): Map<String, String> = mapOf(
        "User-Agent" to client.userAgent,
        "Origin" to "https://music.youtube.com",
        "Referer" to "https://music.youtube.com/",
        "Accept-Language" to "en-US,en;q=0.9",
    )

    /**
     * Locate the yt-dlp executable without relying on the launching environment's PATH.
     * Desktop launchers and systemd user sessions frequently omit ~/.local/bin, which is where
     * pip --user / uv / the install script place yt-dlp. Returns the executable path or null.
     */
    internal fun findYtDlp(env: Map<String, String> = System.getenv()): String? {
        val isWindows = System.getProperty("os.name").lowercase().contains("win")
        val exeNames = if (isWindows) listOf("yt-dlp.exe", "yt-dlp") else listOf("yt-dlp")

        fun executable(candidate: String?): String? {
            if (candidate.isNullOrBlank()) return null
            val direct = File(candidate)
            if (direct.isFile && direct.canExecute()) return direct.absolutePath
            return null
        }

        // Explicit overrides first.
        for (key in listOf("YUMA_YTDLP", "YT_DLP_PATH", "YTDLP_PATH")) {
            val value = env[key]?.trim()
            if (value.isNullOrEmpty()) continue
            executable(value)?.let { return it }
            if (!value.contains('/') && !value.contains('\\')) {
                findOnPath(value, env)?.let { return it }
            }
        }

        for (name in exeNames) {
            findOnPath(name, env)?.let { return it }
        }

        val home = env["HOME"] ?: System.getProperty("user.home").orEmpty()
        val appDir = System.getProperty("compose.application.resources.dir")
            ?: System.getProperty("user.dir")
        val isMac = System.getProperty("os.name").lowercase().contains("mac")
        val candidates = buildList {
            if (home.isNotBlank()) {
                add(File(home, ".local/bin/yt-dlp"))
                add(File(home, ".local/bin/yt-dlp.exe"))
                add(File(home, "bin/yt-dlp"))
                add(File(home, "bin/yt-dlp.exe"))
                add(File(home, ".cargo/bin/yt-dlp"))
                add(File(home, "scoop/shims/yt-dlp.exe"))
                add(File(home, "AppData/Local/Microsoft/WinGet/Links/yt-dlp.exe"))
            }
            env["LOCALAPPDATA"]?.takeIf { it.isNotBlank() }?.let { dir ->
                add(File(dir, "Microsoft/WinGet/Links/yt-dlp.exe"))
                add(File(dir, "Programs/yt-dlp/yt-dlp.exe"))
                add(File(dir, "YumaPlayer/yt-dlp.exe"))
                add(File(dir, "YumaPlayer/bin/yt-dlp.exe"))
            }
            env["APPDATA"]?.takeIf { it.isNotBlank() }?.let { dir ->
                add(File(dir, "Python/Scripts/yt-dlp.exe"))
            }
            env["ProgramFiles"]?.takeIf { it.isNotBlank() }?.let { dir ->
                add(File(dir, "yt-dlp/yt-dlp.exe"))
            }
            if (appDir.isNotBlank()) {
                add(File(appDir, "yt-dlp"))
                add(File(appDir, "yt-dlp.exe"))
                add(File(appDir, "bin/yt-dlp"))
                add(File(appDir, "bin/yt-dlp.exe"))
            }
            if (isWindows) {
                add(File("C:/Program Files/yt-dlp/yt-dlp.exe"))
                add(File("C:/yt-dlp/yt-dlp.exe"))
            } else if (isMac) {
                add(File("/opt/homebrew/bin/yt-dlp"))
                add(File("/usr/local/bin/yt-dlp"))
                add(File("/usr/bin/yt-dlp"))
            } else {
                add(File("/home/linuxbrew/.linuxbrew/bin/yt-dlp"))
                add(File("/usr/local/bin/yt-dlp"))
                add(File("/usr/bin/yt-dlp"))
                add(File("/snap/bin/yt-dlp"))
                add(File("/opt/yt-dlp/yt-dlp"))
            }
        }
        return candidates.firstNotNullOfOrNull { executable(it.path) }
    }

    private fun findOnPath(name: String, env: Map<String, String> = System.getenv()): String? {
        val pathVar = env["PATH"] ?: System.getenv("PATH") ?: return null
        val sep = File.pathSeparatorChar
        for (dir in pathVar.split(sep)) {
            if (dir.isBlank()) continue
            val candidate = File(dir, name)
            if (candidate.isFile && candidate.canExecute()) return candidate.absolutePath
        }
        return null
    }

    /** PATH for child processes, enriched with the yt-dlp directory and standard user bins. */
    private fun childEnvironment(ytDlp: String): Map<String, String> {
        val env = ProcessBuilder().environment()
        val current = env["PATH"].orEmpty()
        val sep = File.pathSeparator
        val extra = buildList {
            File(ytDlp).parent?.let { add(it) }
            System.getenv("HOME")?.let { home ->
                add(File(home, ".local/bin").path)
                add(File(home, "bin").path)
            }
            add("/usr/local/bin")
            add("/usr/bin")
            add("/bin")
        }
        val additions = extra.filter { it.isNotBlank() && !current.split(File.pathSeparatorChar).contains(it) }
        if (additions.isNotEmpty()) {
            env["PATH"] = (additions + current).filter { it.isNotBlank() }.joinToString(sep)
        }
        return env
    }

    private suspend fun tryYtDlp(videoId: String): ResolvedStream? = withContext(Dispatchers.IO) {
        runCatching {
            val binary = findYtDlp()
            if (binary == null) {
                log("yt-dlp: executable not found (install yt-dlp or set YUMA_YTDLP)")
                return@runCatching null
            }
            log("youtube: player clients failed, trying yt-dlp ($binary)")
            val builder = ProcessBuilder(
                binary,
                // Prefer HLS audio: direct HTTPS audio URLs from the default client
                // currently return 403 when fetched outside yt-dlp, while the HLS
                // manifest plays cleanly in mpv.
                "-f", "bestaudio[protocol^=m3u8]/bestaudio/best",
                "-g",
                "--no-playlist",
                "--no-warnings",
                "--no-progress",
                "https://music.youtube.com/watch?v=$videoId",
            ).redirectErrorStream(true)
            runCatching { builder.environment().putAll(childEnvironment(binary)) }
            val process = builder.start()
            val output = StringBuilder()
            val reader = Thread {
                runCatching {
                    process.inputStream.bufferedReader().use { br ->
                        val buffer = CharArray(4096)
                        while (true) {
                            val read = br.read(buffer)
                            if (read < 0) break
                            output.append(buffer, 0, read)
                        }
                    }
                }
            }
            reader.isDaemon = true
            reader.start()
            val finished = process.waitFor(25, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                log("yt-dlp: timed out resolving $videoId")
                return@runCatching null
            }
            reader.join(1000)
            val text = output.toString()
            val url = text.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("http") }
            if (url.isNullOrBlank()) {
                log("yt-dlp: no url (${text.take(160)})")
                null
            } else {
                log("yt-dlp: resolved $videoId")
                ResolvedStream(
                    url = url,
                    headers = mapOf(
                        "User-Agent" to "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36",
                        "Origin" to "https://music.youtube.com",
                        "Referer" to "https://music.youtube.com/",
                    ),
                    origin = "yt-dlp",
                    expiresAtMs = System.currentTimeMillis() + 6 * 60 * 60 * 1000L,
                    qualityLabel = "yt-dlp best audio",
                )
            }
        }.getOrNull()
    }
}
