package com.yuma.network.tidal

import com.yuma.domain.model.*
import com.yuma.network.ApiClients
import io.ktor.client.call.get
import io.ktor.client.call.post
import io.ktor.client.plugins.auth.providers.bearer.BearerTokenCredentials
import io.ktor.client.plugins.auth.providers.bearer.bearerAuth
import io.ktor.client.request.forms.formUrlEncode
import io.ktor.client.statement/HttpResponse
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

/**
 * TIDAL API Client - Ported from Zero Music mediaEngine.cjs
 * Implements OAuth2 Device Flow, search, playback manifest, and track resolution
 */
class TidalApi(
    private val dispatcher: CoroutineDispatcher,
    private val tokenProvider: () -> TidalAuthTokens?,
    private val hiresTokenProvider: () -> TidalAuthTokens? = { null }
) {

    private val client = ApiClients.tidalClient(tokenProvider, dispatcher)

    // TIDAL OAuth2 Device Flow credentials (from Zero Music)
    private object TidalOAuthProfiles {
        const val LOSSLESS_PRIMARY_ID = "4N3n6Q1x95LL5K7p"
        const val LOSSLESS_PRIMARY_SECRET = "oKOXfJW371cX6xaZ0PyhgGNBdNLlBZd4AKKYougMjik="
        const val HIRES_COMPANION_ID = "fX2JxdmntZWK0ixT"
        const val HIRES_COMPANION_SECRET = "1Nn9AfDAjxrgJFJbKNWLeAyKGVGmINuXPPLHVXAvxAg="
        const val SCOPE = "r_usr+w_usr+w_sub"
    }

    // Device Authorization
    suspend fun startDeviceAuth(profile: TidalProfile = TidalProfile.LOSSLESS_PRIMARY): Result<DeviceAuthResponse> = withContext(dispatcher) {
        try {
            val (clientId, clientSecret) = when (profile) {
                TidalProfile.LOSSLESS_PRIMARY -> TidalOAuthProfiles.LOSSLESS_PRIMARY_ID to TidalOAuthProfiles.LOSSLESS_PRIMARY_SECRET
                TidalProfile.HIRES_COMPANION -> TidalOAuthProfiles.HIRES_COMPANION_ID to TidalOAuthProfiles.HIRES_COMPANION_SECRET
            }

            val response = client.post("https://auth.tidal.com/v1/oauth2/device_authorization") {
                contentType(io.ktor.http.ContentType.Application.FormUrlEncoded)
                setBody(formUrlEncode {
                    append("client_id", clientId)
                    append("scope", TidalOAuthProfiles.SCOPE)
                })
                header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            }

            if (response.status == HttpStatusCode.OK) {
                val body = response.bodyAsText()
                val data = Json { ignoreUnknownKeys = true }.decodeFromString<DeviceAuthResponse>(body)
                Result.success(data.copy(clientProfile = profile))
            } else {
                Result.failure(Exception("Device auth failed: ${response.status} - ${response.bodyAsText()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pollDeviceAuth(deviceCode: String, profile: TidalProfile = TidalProfile.LOSSLESS_PRIMARY): Result<DevicePollResponse> = withContext(dispatcher) {
        try {
            val (clientId, clientSecret) = when (profile) {
                TidalProfile.LOSSLESS_PRIMARY -> TidalOAuthProfiles.LOSSLESS_PRIMARY_ID to TidalOAuthProfiles.LOSSLESS_PRIMARY_SECRET
                TidalProfile.HIRES_COMPANION -> TidalOAuthProfiles.HIRES_COMPANION_ID to TidalOAuthProfiles.HIRES_COMPANION_SECRET
            }

            val basicAuth = "Basic ${android.util.Base64.encodeToString("$clientId:$clientSecret".toByteArray(), android.util.Base64.NO_WRAP)}"

            val response = client.post("https://auth.tidal.com/v1/oauth2/token") {
                contentType(io.ktor.http.ContentType.Application.FormUrlEncoded)
                header("Authorization", basicAuth)
                header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                setBody(formUrlEncode {
                    append("client_id", clientId)
                    append("device_code", deviceCode)
                    append("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                    append("scope", TidalOAuthProfiles.SCOPE)
                })
            }

            if (response.status == HttpStatusCode.OK) {
                val body = response.bodyAsText()
                val data = Json { ignoreUnknownKeys = true }.decodeFromString<DevicePollResponse>(body)
                Result.success(data.copy(
                    clientProfile = profile,
                    tierRole = when (profile) {
                        TidalProfile.LOSSLESS_PRIMARY -> "lossless_primary"
                        TidalProfile.HIRES_COMPANION -> "hires_24bit"
                    }
                ))
            } else {
                val body = response.bodyAsText()
                val error = Json { ignoreUnknownKeys = true }.decodeFromString<TokenError>(body)
                when (error.error) {
                    "authorization_pending", "slow_down" -> Result.success(DevicePollResponse(status = "pending"))
                    "expired_token", "access_denied" -> Result.success(DevicePollResponse(status = "expired", error = error.error_description))
                    else -> Result.failure(Exception("Token error: ${error.error} - ${error.error_description}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun refreshAccessToken(refreshToken: String, profile: TidalProfile = TidalProfile.LOSSLESS_PRIMARY): Result<RefreshTokenResponse> = withContext(dispatcher) {
        try {
            val (clientId, clientSecret) = when (profile) {
                TidalProfile.LOSSLESS_PRIMARY -> TidalOAuthProfiles.LOSSLESS_PRIMARY_ID to TidalOAuthProfiles.LOSSLESS_PRIMARY_SECRET
                TidalProfile.HIRES_COMPANION -> TidalOAuthProfiles.HIRES_COMPANION_ID to TidalOAuthProfiles.HIRES_COMPANION_SECRET
            }

            val basicAuth = "Basic ${android.util.Base64.encodeToString("$clientId:$clientSecret".toByteArray(), android.util.Base64.NO_WRAP)}"

            val response = client.post("https://auth.tidal.com/v1/oauth2/token") {
                contentType(io.ktor.http.ContentType.Application.FormUrlEncoded)
                header("Authorization", basicAuth)
                setBody(formUrlEncode {
                    append("client_id", clientId)
                    append("refresh_token", refreshToken)
                    append("grant_type", "refresh_token")
                    append("scope", TidalOAuthProfiles.SCOPE)
                })
            }

            if (response.status == HttpStatusCode.OK) {
                val body = response.bodyAsText()
                val data = Json { ignoreUnknownKeys = true }.decodeFromString<RefreshTokenResponse>(body)
                Result.success(data)
            } else {
                Result.failure(Exception("Refresh failed: ${response.status} - ${response.bodyAsText()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Search & Browse
    suspend fun searchTracks(query: String, limit: Int = 20, countryCode: String = "BR"): Result<List<TidalTrack>> = withContext(dispatcher) {
        try {
            val response = client.get("https://api.tidal.com/v1/search/tracks") {
                parameter("query", query)
                parameter("limit", limit)
                parameter("countryCode", countryCode.uppercase(Locale.ROOT))
            }
            handleResponse(response) { Json { ignoreUnknownKeys = true }.decodeFromString<TidalSearchResponse>(it).items }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getPlaylist(playlistId: String, countryCode: String = "BR"): Result<TidalPlaylist> = withContext(dispatcher) {
        try {
            val response = client.get("https://api.tidal.com/v1/playlists/$playlistId") {
                parameter("countryCode", countryCode.uppercase(Locale.ROOT))
            }
            handleResponse(response) { Json { ignoreUnknownKeys = true }.decodeFromString<TidalPlaylist>(it) }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getPlaylistItems(playlistId: String, offset: Int = 0, limit: Int = 100, countryCode: String = "BR"): Result<TidalPlaylistItems> = withContext(dispatcher) {
        try {
            val response = client.get("https://api.tidal.com/v1/playlists/$playlistId/items") {
                parameter("offset", offset)
                parameter("limit", limit)
                parameter("countryCode", countryCode.uppercase(Locale.ROOT))
            }
            handleResponse(response) { Json { ignoreUnknownKeys = true }.decodeFromString<TidalPlaylistItems>(it) }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getAlbum(albumId: String, countryCode: String = "BR"): Result<TidalAlbum> = withContext(dispatcher) {
        try {
            val response = client.get("https://api.tidal.com/v1/albums/$albumId") {
                parameter("countryCode", countryCode.uppercase(Locale.ROOT))
            }
            handleResponse(response) { Json { ignoreUnknownKeys = true }.decodeFromString<TidalAlbum>(it) }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getAlbumTracks(albumId: String, limit: Int = 100, countryCode: String = "BR"): Result<TidalAlbumTracks> = withContext(dispatcher) {
        try {
            val response = client.get("https://api.tidal.com/v1/albums/$albumId/tracks") {
                parameter("limit", limit)
                parameter("countryCode", countryCode.uppercase(Locale.ROOT))
            }
            handleResponse(response) { Json { ignoreUnknownKeys = true }.decodeFromString<TidalAlbumTracks>(it) }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getTrack(trackId: String, countryCode: String = "BR"): Result<TidalTrack> = withContext(dispatcher) {
        try {
            val response = client.get("https://api.tidal.com/v1/tracks/$trackId") {
                parameter("countryCode", countryCode.uppercase(Locale.ROOT))
            }
            handleResponse(response) { Json { ignoreUnknownKeys = true }.decodeFromString<TidalTrack>(it) }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Playback Manifest & Stream Resolution
    suspend fun getPlaybackManifest(
        trackId: String,
        quality: AudioQuality,
        countryCode: String = "BR"
    ): Result<PlaybackManifest> = withContext(dispatcher) {
        try {
            val tokens = tokenProvider() ?: return Result.failure(Exception("No TIDAL token available"))
            val hiresTokens = hiresTokenProvider()

            val tier = when (quality) {
                AudioQuality.HI_RES_LOSSLESS -> "HI_RES_LOSSLESS"
                AudioQuality.LOSSLESS -> "LOSSLESS"
                else -> "HIGH"
            }

            // Try primary token first, then hires token for HI_RES
            val attempts = mutableListOf(
                tokens.accessToken to "primary"
            )
            if (quality == AudioQuality.HI_RES_LOSSLESS && hiresTokens?.hiresAccessToken != null) {
                attempts.add(0, hiresTokens.hiresAccessToken!! to "hires")
            }

            var lastError: Exception? = null
            for ((token, source) in attempts) {
                val response = client.get("https://api.tidal.com/v1/tracks/$trackId/playbackinfopostpaywall") {
                    parameter("audioquality", tier)
                    parameter("playbackmode", "STREAM")
                    parameter("assetpresentation", "FULL")
                    parameter("countryCode", countryCode.uppercase(Locale.ROOT))
                    header("Authorization", "Bearer $token")
                }

                if (response.status == HttpStatusCode.OK) {
                    val body = response.bodyAsText()
                    val manifest = Json { ignoreUnknownKeys = true }.decodeFromString<PlaybackManifest>(body)
                    if (manifest.manifest != null) {
                        return Result.success(manifest)
                    }
                } else if (response.status == HttpStatusCode.Unauthorized) {
                    lastError = Exception("Token expired (401)")
                } else if (response.status == HttpStatusCode.NotFound) {
                    return Result.failure(Exception("Track not available (404)"))
                } else if (response.status == HttpStatusCode.TooManyRequests) {
                    lastError = Exception("Rate limited (429)")
                } else {
                    lastError = Exception("HTTP ${response.status}: ${response.bodyAsText()}")
                }
            }
            Result.failure(lastError ?: Exception("All token attempts failed"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Radio & Recommendations
    suspend fun getTrackRadio(trackId: String, limit: Int = 20, countryCode: String = "BR"): Result<TidalRadioResponse> = withContext(dispatcher) {
        try {
            val response = client.get("https://api.tidal.com/v1/tracks/$trackId/radio") {
                parameter("limit", limit)
                parameter("countryCode", countryCode.uppercase(Locale.ROOT))
            }
            handleResponse(response) { Json { ignoreUnknownKeys = true }.decodeFromString<TidalRadioResponse>(it) }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getSimilarArtists(artistId: String, limit: Int = 10, countryCode: String = "BR"): Result<TidalSimilarArtists> = withContext(dispatcher) {
        try {
            val response = client.get("https://api.tidal.com/v1/artists/$artistId/similar") {
                parameter("limit", limit)
                parameter("countryCode", countryCode.uppercase(Locale.ROOT))
            }
            handleResponse(response) { Json { ignoreUnknownKeys = true }.decodeFromString<TidalSimilarArtists>(it) }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getArtistTopTracks(artistId: String, limit: Int = 20, countryCode: String = "BR"): Result<TidalArtistTopTracks> = withContext(dispatcher) {
        try {
            val response = client.get("https://api.tidal.com/v1/artists/$artistId/toptracks") {
                parameter("limit", limit)
                parameter("countryCode", countryCode.uppercase(Locale.ROOT))
            }
            handleResponse(response) { Json { ignoreUnknownKeys = true }.decodeFromString<TidalArtistTopTracks>(it) }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Helper
    private suspend fun <T> handleResponse(response: HttpResponse, parse: (String) -> T): Result<T> {
        if (response.status == HttpStatusCode.OK) {
            val body = response.bodyAsText()
            return Result.success(parse(body))
        }
        val body = response.bodyAsText()
        when (response.status) {
            HttpStatusCode.Unauthorized -> Result.failure(ApiException(401, "Unauthorized - token expired", true))
            HttpStatusCode.Forbidden -> Result.failure(ApiException(403, "Forbidden - tier/region restricted", false))
            HttpStatusCode.NotFound -> Result.failure(ApiException(404, "Not found", false))
            HttpStatusCode.TooManyRequests -> Result.failure(ApiException(429, "Rate limited", true))
            else -> Result.failure(ApiException(response.status.value, "HTTP ${response.status}: $body", false))
        }
    }
}

// Data Classes for TIDAL API Responses
@Serializable
data class DeviceAuthResponse(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val verificationUriComplete: String,
    val expiresIn: Int = 300,
    val interval: Int = 2,
    val clientProfile: TidalProfile = TidalProfile.LOSSLESS_PRIMARY,
    val profileLabel: String = "TIDAL Lossless"
) {
    val verificationUrl: String
        get() = if (verificationUriComplete.startsWith("http")) verificationUriComplete else "https://$verificationUriComplete"
}

@Serializable
data class DevicePollResponse(
    val status: String = "pending", // "pending", "authorized", "expired", "error"
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val expiresIn: Int = 86400,
    val userId: String? = null,
    val countryCode: String = "BR",
    val username: String? = null,
    val clientProfile: TidalProfile = TidalProfile.LOSSLESS_PRIMARY,
    val tierRole: String = "lossless_primary",
    val error: String? = null,
) {
    val expiresAt: Long
        get() = if (expiresIn > 0) System.currentTimeMillis() + expiresIn * 1000L else 0
}

@Serializable
data class RefreshTokenResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresIn: Int = 86400,
    val userId: String? = null,
    val countryCode: String = "BR",
) {
    val expiresAt: Long
        get() = System.currentTimeMillis() + expiresIn.toLong() * 1000L
}

@Serializable
data class TokenError(
    val error: String,
    val error_description: String? = null,
)

@Serializable
data class TidalSearchResponse(val items: List<TidalTrack> = emptyList())

@Serializable
data class TidalTrack(
    val id: Int,
    val title: String,
    val version: String? = null,
    val duration: Int = 0,
    val audioQuality: String? = null,
    val audioModes: List<String> = emptyList(),
    val mediaMetadata: TidalMediaMetadata? = null,
    val artist: TidalArtist? = null,
    val artists: List<TidalArtist> = emptyList(),
    val album: TidalAlbum? = null,
    val isrc: String? = null,
    val bpm: Int? = null,
    val replayGain: Double? = null,
    val streamStartDate: String? = null,
    val copyright: String? = null,
    val videoCover: String? = null,
    val videoCoverId: String? = null,
) {
    val displayTitle: String
        get() = if (version != null && !title.lowercase().contains(version!!.lowercase())) "$title ($version)" else title

    val displayArtist: String
        get() = artists.joinToString(", ") { it.name }.ifEmpty { artist?.name ?: "Unknown Artist" }

    val displayAlbum: String
        get() = album?.title ?: "Single"

    val coverUrl: String?
        get() = album?.cover?.let { tidalCoverUrl(it, "640x640") }

    val quality: AudioQuality
        get() = when {
            audioQuality == "HI_RES_LOSSLESS" || mediaMetadata?.tags?.contains("HIRES_LOSSLESS") == true -> AudioQuality.HI_RES_LOSSLESS
            audioQuality == "LOSSLESS" || mediaMetadata?.tags?.contains("LOSSLESS") == true -> AudioQuality.LOSSLESS
            else -> AudioQuality.HIGH
        }

    val tidalId: String = id.toString()
}

@Serializable
data class TidalMediaMetadata(
    val tags: List<String> = emptyList(),
)

@Serializable
data class TidalArtist(
    val id: Int,
    val name: String,
    val picture: String? = null,
    val type: String? = null,
)

@Serializable
data class TidalAlbum(
    val id: Int,
    val title: String,
    val cover: String? = null,
    val numberOfTracks: Int = 0,
    val duration: Int = 0,
    val releaseDate: String? = null,
    val artist: TidalArtist? = null,
    val artists: List<TidalArtist> = emptyList(),
    val copyright: String? = null,
    val videoCover: String? = null,
    val videoCoverId: String? = null,
) {
    val tidalId: String = id.toString()
    val coverUrl: String?
        get() = cover?.let { tidalCoverUrl(it, "640x640") }
}

@Serializable
data class TidalPlaylist(
    val uuid: String,
    val title: String,
    val description: String? = null,
    val numberOfTracks: Int = 0,
    val duration: Int = 0,
    val squareImage: String? = null,
    val creator: TidalPlaylistCreator? = null,
    val created: String? = null,
    val lastUpdated: String? = null,
) {
    val tidalId: String = uuid
    val coverUrl: String?
        get() = squareImage?.let { tidalCoverUrl(it, "640x640") }
}

@Serializable
data class TidalPlaylistCreator(
    val id: Int,
    val name: String,
)

@Serializable
data class TidalPlaylistItems(
    val items: List<TidalPlaylistItem> = emptyList(),
    val totalNumberOfItems: Int = 0,
)

@Serializable
data class TidalPlaylistItem(
    val item: TidalTrack? = null,
)

@Serializable
data class TidalAlbumTracks(
    val items: List<TidalTrack> = emptyList(),
)

@Serializable
data class PlaybackManifest(
    val manifest: String? = null, // base64 encoded
    val manifestMimeType: String? = null,
    val audioQuality: String? = null,
    val bitDepth: Int? = null,
    val sampleRate: Int? = null,
    val codec: String? = null,
)

@Serializable
data class TidalRadioResponse(val items: List<TidalTrack> = emptyList())

@Serializable
data class TidalSimilarArtists(val items: List<TidalArtist> = emptyList())

@Serializable
data class TidalArtistTopTracks(val items: List<TidalTrack> = emptyList())

enum class TidalProfile {
    LOSSLESS_PRIMARY, HIRES_COMPANION
}

data class ApiException(
    val statusCode: Int,
    val message: String,
    val isRetryable: Boolean
) : Exception(message)

// Helper functions
fun tidalCoverUrl(coverUuid: String, size: String = "640x640"): String {
    return "https://resources.tidal.com/images/${coverUuid.replace('-', '/')}/$size.jpg"
}