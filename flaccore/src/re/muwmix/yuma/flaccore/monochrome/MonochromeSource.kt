/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.flaccore.monochrome

import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import re.muwmix.yuma.flaccore.FlacLogger
import re.muwmix.yuma.flaccore.match.CatalogTrack
import re.muwmix.yuma.flaccore.match.TrackMatcher
import re.muwmix.yuma.flaccore.model.TrackQuery
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

sealed interface MonochromeResolveResult {
    data class Found(
        val url: String,
        val flacInfo: FlacInfo,
        val matched: CatalogTrack,
    ) : MonochromeResolveResult

    data class NotFound(val reason: String) : MonochromeResolveResult
    data class Unavailable(val reason: String) : MonochromeResolveResult
}

class MonochromeSource(
    private val servers: MonochromeServers,
    private val httpClient: MonoHttpClient,
    private val session: MonochromeSessionManager? = null,
) {
    private val logger = FlacLogger(TAG)
    private val json = Json { ignoreUnknownKeys = true }
    private val matches = ConcurrentHashMap<String, CatalogTrack>()
    private val misses = ConcurrentHashMap<String, Long>()

    suspend fun resolve(query: TrackQuery): MonochromeResolveResult {
        val usableServers = servers.usable()
        var lastResult: MonochromeResolveResult = MonochromeResolveResult.NotFound("Not on Monochrome")
        for (server in usableServers) {
            val res = resolveOn(server, query)
            if (res is MonochromeResolveResult.Found) return res
            lastResult = res
        }
        return lastResult
    }

    private suspend fun resolveOn(server: MonochromeServers.Server, query: TrackQuery): MonochromeResolveResult {
        val key = "${server.url}|${query.title}|${query.artist}"
        val missedAt = misses[key]
        if (missedAt != null && System.currentTimeMillis() - missedAt < MissMemoryMs) {
            logger.d("cached miss on ${server.name} for '${query.title}'")
            return MonochromeResolveResult.NotFound("Not on ${server.name}")
        }

        val found = matches[key] ?: run {
            val primaryArtist = query.artist.substringBefore(",").trim()
            val searchQuery = "$primaryArtist ${TrackMatcher.core(query.title)}".trim()
            val searchReq = searchRequest(server, searchQuery, SearchLimit)
            val response = runCatching { httpClient.get(searchReq.first, searchReq.second) }.getOrElse {
                val reason = "${server.name} didn't answer: ${it.message}"
                logger.w("network failure searching ${server.name} for '${query.title}': ${it.message}")
                servers.markDown(server.url, reason)
                return MonochromeResolveResult.Unavailable(reason)
            }
            if (response.code == 429) {
                val retrySec = response.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 10L) ?: 2L
                delay(retrySec * 1000L)
                return MonochromeResolveResult.Unavailable("${server.name} rate limited (429)")
            }
            if (!response.ok) {
                val reason = "${server.name} answered ${response.code}"
                logger.w("HTTP ${response.code} searching ${server.name} for '${query.title}'")
                servers.markDown(server.url, reason)
                return MonochromeResolveResult.Unavailable(reason)
            }
            servers.clearDown(server.url)

            val candidates = tracksIn(server.kind, response.body)
            val best = TrackMatcher.ranked(query, candidates).firstOrNull()
            if (best == null) {
                misses[key] = System.currentTimeMillis()
                logger.w(
                    "no matching recording on ${server.name} for '${query.title}' " +
                        "by '${query.artist}' candidates=${candidates.size}"
                )
                return MonochromeResolveResult.NotFound("No matching recording on Monochrome")
            }
            logger.i(
                "best match on ${server.name} for '${query.title}': score=${best.score} " +
                    "track='${best.track.title}' by '${best.track.artist}'"
            )
            matches[key] = best.track
            best.track
        }

        val opened = open(server, found.id) ?: run {
            logger.w("no stream opened on ${server.name} for '${query.title}' id=${found.id}")
            return MonochromeResolveResult.Unavailable("${server.name} gave no stream")
        }
        val info = FlacStreamInfo.parse(opened.head) ?: run {
            logger.w("stream from ${server.name} for '${query.title}' isn't FLAC id=${found.id}")
            return MonochromeResolveResult.Unavailable("Monochrome's stream isn't FLAC")
        }

        logger.i("stream opened on ${server.name} for '${query.title}' id=${found.id}")
        return MonochromeResolveResult.Found(
            url = opened.url,
            flacInfo = info,
            matched = found,
        )
    }

    private suspend fun open(server: MonochromeServers.Server, id: String): OpenedStream? = when (server.kind) {
        MonochromeServers.Kind.Streamer -> openStreamer(server, id)
        MonochromeServers.Kind.Relay -> {
            val resp = httpClient.get("${server.url}/s/${enc(id)}?q=flac", relayHeaders + HeadRange)
            val link = resp.header("X-Relay-Stream")?.takeIf { it.startsWith("${originOf(server.url)}/") }
            if (resp.ok && link != null && resp.bytes != null) OpenedStream(link, resp.bytes) else null
        }
    }

    // a session that the server turns down is dropped and fetched once more before giving up
    private suspend fun openStreamer(server: MonochromeServers.Server, id: String): OpenedStream? {
        val base = "${server.url}/track/$id"
        val manager = session
        if (manager == null || !manager.needsSession(server.url)) {
            val resp = httpClient.get(base, streamHeaders + HeadRange)
            if (resp.code == 429) {
                delay((resp.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 12L) ?: 3L) * 1000L)
                return null
            }
            return if (resp.ok && resp.bytes != null) OpenedStream(base, resp.bytes) else null
        }
        var held = manager.sessionFor() ?: return null
        repeat(2) { attempt ->
            val url = manager.withSession(base, held)
            val resp = httpClient.get(url, streamHeaders + HeadRange)
            if (resp.ok && resp.bytes != null) return OpenedStream(url, resp.bytes)
            if (resp.code == 429) {
                delay((resp.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 12L) ?: 3L) * 1000L)
                return null
            }
            if (resp.code != 401 || attempt == 1) return null
            manager.forget()
            held = manager.sessionFor() ?: return null
        }
        return null
    }

    private fun searchRequest(
        server: MonochromeServers.Server,
        query: String,
        limit: Int,
    ): Pair<String, Map<String, String>> = when (server.kind) {
        MonochromeServers.Kind.Streamer ->
            "${server.url}/search/tracks?q=${enc(query)}&limit=$limit" to headers
        MonochromeServers.Kind.Relay ->
            "${server.url}/search?q=${enc(query)}&n=$limit" to relayHeaders
    }

    private fun tracksIn(kind: MonochromeServers.Kind, text: String): List<CatalogTrack> = when (kind) {
        MonochromeServers.Kind.Streamer -> streamerTracksIn(text)
        MonochromeServers.Kind.Relay -> relayTracksIn(text)
    }

    fun streamerTracksIn(text: String): List<CatalogTrack> {
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return emptyList()
        val tracks = root["tracks"] as? JsonArray ?: return emptyList()
        return tracks.mapNotNull { element ->
            val t = element as? JsonObject ?: return@mapNotNull null
            if ((t["playable"] as? JsonPrimitive)?.booleanOrNull == false) return@mapNotNull null
            val id = t.string("trackId") ?: t.string("id") ?: return@mapNotNull null
            val artists = (t["artistNames"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
            val duration = (t["duration"] as? JsonPrimitive)?.longOrNull?.let { if (it > 10_000) it else it * 1000 }
            CatalogTrack(
                id = id,
                title = t.string("title") ?: return@mapNotNull null,
                artist = artists.joinToString(", "),
                album = t.string("albumTitle") ?: t.string("releaseTitle"),
                durationMs = duration,
                isrc = t.string("isrc"),
            )
        }
    }

    fun relayTracksIn(text: String): List<CatalogTrack> {
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return emptyList()
        val rows = root["data"] as? JsonArray ?: return emptyList()
        return rows.mapNotNull { element ->
            val t = element as? JsonObject ?: return@mapNotNull null
            CatalogTrack(
                id = t.string("id") ?: return@mapNotNull null,
                title = t.string("title") ?: return@mapNotNull null,
                artist = t.string("artist").orEmpty().split(RelayArtistJoin).joinToString(", ") { it.trim() },
                album = t.string("album")?.takeIf { it.isNotBlank() },
                durationMs = (t["duration"] as? JsonPrimitive)?.longOrNull?.let { if (it > 10_000) it else it * 1000 },
                isrc = t.string("isrc"),
            )
        }
    }

    private class OpenedStream(val url: String, val head: ByteArray)

    private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

    private fun enc(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    private fun originOf(url: String): String = URI(url).let { "${it.scheme}://${it.rawAuthority}" }

    companion object {
        private const val TAG = "MonochromeSource"
        const val MissMemoryMs = 30L * 60 * 1000
        private const val SearchLimit = 8
        private const val UserAgent =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
        private val headers = mapOf("Accept" to "application/json", "User-Agent" to UserAgent)
        private val streamHeaders = mapOf("User-Agent" to UserAgent)
        private val relayHeaders = headers + ("X-Relay-Client" to "relay/2")
        private val HeadRange = "Range" to "bytes=0-41"
        private val RelayArtistJoin = Regex("""(?<! )&(?! )""")
    }
}
