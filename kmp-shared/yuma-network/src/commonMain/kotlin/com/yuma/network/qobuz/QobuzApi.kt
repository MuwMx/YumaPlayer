package com.yuma.network.qobuz

import com.yuma.domain.model.*
import com.yuma.network.ApiClients
import io.ktor.client.call.get
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest

/**
 * Qobuz API Client - For FLAC streaming via Qobuz/QBDLX
 * Ported from Yuma's flaccore QbdlxApiClient
 */
class QobuzApi(
    private val dispatcher: CoroutineDispatcher,
    private val appId: String,
    private val appSecret: String,
    private val userAuthToken: String? = null,
) {

    private val client = ApiClients.qobuzClient(dispatcher)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // Qobuz API endpoints
    private const val BASE_URL = "https://www.qobuz.com/api.json/0.2"
    private const val USER_AGENT = "Qobuz Android App"

    suspend fun searchTracks(query: String, limit: Int = 20): Result<List<QobuzTrack>> = withContext(dispatcher) {
        try {
            val response = client.get("$BASE_URL/track/search") {
                parameter("query", query)
                parameter("limit", limit)
                parameter("app_id", appId)
                header("User-Agent", USER_AGENT)
            }
            handleResponse(response) { json.decodeFromString<QobuzSearchResponse>(it).tracks.items }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getTrack(trackId: Int): Result<QobuzTrack> = withContext(dispatcher) {
        try {
            val response = client.get("$BASE_URL/track/get") {
                parameter("track_id", trackId)
                parameter("app_id", appId)
                header("User-Agent", USER_AGENT)
            }
            handleResponse(response) { json.decodeFromString<QobuzTrackResponse>(it).track }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getFileUrl(
        trackId: Int,
        formatId: Int = 27, // 27 = FLAC 24-bit/96kHz+
        userAuthToken: String? = this.userAuthToken
    ): Result<QobuzFileUrl> = withContext(dispatcher) {
        val token = userAuthToken ?: return Result.failure(Exception("No user auth token available"))

        try {
            val sig = generateSignature(trackId, formatId, token)
            val response = client.get("$BASE_URL/track/getFileUrl") {
                parameter("track_id", trackId)
                parameter("format_id", formatId)
                parameter("app_id", appId)
                parameter("user_auth_token", token)
                parameter("sig", sig)
                header("User-Agent", USER_AGENT)
            }
            handleResponse(response) { json.decodeFromString<QobuzFileUrlResponse>(it).fileUrl }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getAlbum(albumId: Int): Result<QobuzAlbum> = withContext(dispatcher) {
        try {
            val response = client.get("$BASE_URL/album/get") {
                parameter("album_id", albumId)
                parameter("app_id", appId)
                header("User-Agent", USER_AGENT)
            }
            handleResponse(response) { json.decodeFromString<QobuzAlbumResponse>(it).album }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getArtist(artistId: Int): Result<QobuzArtist> = withContext(dispatcher) {
        try {
            val response = client.get("$BASE_URL/artist/get") {
                parameter("artist_id", artistId)
                parameter("app_id", appId)
                header("User-Agent", USER_AGENT)
            }
            handleResponse(response) { json.decodeFromString<QobuzArtistResponse>(it).artist }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Signature generation (MD5)
    private fun generateSignature(trackId: Int, formatId: Int, userAuthToken: String): String {
        val timestamp = (System.currentTimeMillis() / 1000).toString()
        val raw = "trackgetFileUrl${trackId}format_id${formatId}intentstreamuser_auth_token${userAuthToken}${timestamp}${appSecret}"
        return md5(raw)
    }

    private fun md5(input: String): String {
        val digest = MessageDigest.getInstance("MD5")
        val bytes = digest.digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private suspend fun <T> handleResponse(response: HttpResponse, parse: (String) -> T): Result<T> {
        if (response.status == HttpStatusCode.OK) {
            val body = response.bodyAsText()
            return Result.success(parse(body))
        }
        val body = response.bodyAsText()
        when (response.status) {
            HttpStatusCode.Unauthorized -> Result.failure(ApiException(401, "Unauthorized - token expired", true))
            HttpStatusCode.Forbidden -> Result.failure(ApiException(403, "Forbidden - subscription required", false))
            HttpStatusCode.NotFound -> Result.failure(ApiException(404, "Not found", false))
            HttpStatusCode.TooManyRequests -> Result.failure(ApiException(429, "Rate limited", true))
            else -> Result.failure(ApiException(response.status.value, "HTTP ${response.status}: $body", false))
        }
    }

    // Data Classes
    @Serializable
    data class QobuzSearchResponse(val tracks: QobuzTrackList = QobuzTrackList())
    @Serializable
    data class QobuzTrackList(val items: List<QobuzTrack> = emptyList(), val total: Int = 0)

    @Serializable
    data class QobuzTrack(
        val id: Int,
        val title: String,
        val version: String? = null,
        val duration: Int = 0,
        val trackNumber: Int = 0,
        val discNumber: Int = 0,
        val explicit: Boolean = false,
        val isrc: String? = null,
        val performer: QobuzPerformer? = null,
        val composer: QobuzPerformer? = null,
        val album: QobuzAlbumRef? = null,
        val image: QobuzImage? = null,
        val maximumSamplingRate: Int = 44100,
        val maximumBitDepth: Int = 16,
        val streamable: Boolean = true,
    ) {
        val displayTitle: String
            get() = if (version != null && !title.lowercase().contains(version!!.lowercase())) "$title ($version)" else title

        val artistName: String = performer?.name ?: "Unknown Artist"
        val albumTitle: String = album?.title ?: "Unknown Album"
    }

    @Serializable
    data class QobuzPerformer(val id: Int, val name: String, val image: QobuzImage? = null)

    @Serializable
    data class QobuzAlbumRef(val id: Int, val title: String, val image: QobuzImage? = null)

    @Serializable
    data class QobuzImage(val small: String? = null, val thumbnail: String? = null, val large: String? = null)

    @Serializable
    data class QobuzTrackResponse(val track: QobuzTrack)

    @Serializable
    data class QobuzFileUrl(
        val url: String,
        val formatId: Int,
        val codec: String,
        val bitDepth: Int,
        val sampleRate: Int,
        val expiresAt: Long = 0,
    )

    @Serializable
    data class QobuzFileUrlResponse(val fileUrl: QobuzFileUrl)

    @Serializable
    data class QobuzAlbum(
        val id: Int,
        val title: String,
        val image: QobuzImage? = null,
        val tracks: QobuzTrackList = QobuzTrackList(),
        val releaseDate: String? = null,
        val label: QobuzLabel? = null,
        val genre: QobuzGenre? = null,
    )

    @Serializable
    data class QobuzAlbumResponse(val album: QobuzAlbum)

    @Serializable
    data class QobuzArtist(
        val id: Int,
        val name: String,
        val image: QobuzImage? = null,
        val biography: String? = null,
    )

    @Serializable
    data class QobuzArtistResponse(val artist: QobuzArtist)

    @Serializable
    data class QobuzLabel(val id: Int, val name: String)

    @Serializable
    data class QobuzGenre(val id: Int, val name: String)

    data class ApiException(
        val statusCode: Int,
        val message: String,
        val isRetryable: Boolean
    ) : Exception(message)
}