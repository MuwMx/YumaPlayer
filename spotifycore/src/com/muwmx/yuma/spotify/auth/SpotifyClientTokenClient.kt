// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.spotify.auth

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.isSuccess
import re.muwmix.yuma.spotify.Spotify
import re.muwmix.yuma.spotify.net.SpotifyHttpClients
import java.util.concurrent.TimeUnit

data class SpotifyClientTokenGrant(
    val token: String,
    val validUntilMs: Long,
    val domains: Set<String>,
) {
    fun isValid(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs < validUntilMs

    fun coversHost(host: String): Boolean =
        domains.isEmpty() || domains.any { host == it || host.endsWith(".$it") }
}

class SpotifyClientTokenClient(
    private val authLogger: (level: String, stage: String, message: String) -> Unit = { _, _, _ -> },
) {
    private val httpClient by lazy {
        HttpClient(OkHttp) {
            engine {
                preconfigured =
                    SpotifyHttpClients.newOkHttpClient {
                        followRedirects(false)
                        followSslRedirects(false)
                        connectTimeout(10, TimeUnit.SECONDS)
                        readTimeout(15, TimeUnit.SECONDS)
                        writeTimeout(10, TimeUnit.SECONDS)
                    }
            }
            expectSuccess = false
        }
    }

    suspend fun acquire(
        deviceId: String,
        platformInfo: SpotifyAndroidIdentity.DevicePlatformInfo,
    ): SpotifyClientTokenGrant {
        val platformBytes = platformInfo.toProtoBytes()
        var requestBody =
            proto {
                writeEnum(1, REQUEST_TYPE_CLIENT_DATA)
                writeBytes(
                    2,
                    proto {
                        writeString(1, SpotifyAndroidIdentity.CLIENT_VERSION)
                        writeString(2, SpotifyAndroidIdentity.CLIENT_ID)
                        writeBytes(
                            3,
                            proto {
                                writeBytes(1, proto { writeBytes(1, platformBytes) })
                                writeString(2, deviceId)
                            },
                        )
                    },
                )
            }

        authLogger("D", "client-token", "requesting client token")
        repeat(MAX_CHALLENGE_ROUNDS) { round ->
            val responseBytes = postProtobuf(requestBody, platformInfo.userAgent, round)
            val response = SpotifyProto(responseBytes)

            response.message(2)?.let { grant ->
                val token =
                    grant.text(1)
                        ?.takeIf { it.isNotBlank() && it.all { ch -> ch in '!'..'~' } }
                        ?: throw Spotify.SpotifyException(502, "ClientToken response contained an invalid token")
                val expiresSec = grant.number(2) ?: 0
                val refreshSec = grant.number(3)?.takeIf { it > 0 } ?: expiresSec
                val effectiveSec = minOf(expiresSec, refreshSec)
                if (effectiveSec <= 0) {
                    throw Spotify.SpotifyException(502, "ClientToken response contained an invalid lifetime")
                }
                val domains =
                    grant.messages(4)
                        .mapNotNull { it.text(1)?.trimStart('.')?.lowercase() }
                        .filter(String::isNotBlank)
                        .toSet()
                val validUntilMs = System.currentTimeMillis() + effectiveSec * 1000L - minOf(30_000L, effectiveSec * 100L)
                authLogger("I", "client-token", "acquired ttl=${effectiveSec}s domains=${domains.size}")
                return SpotifyClientTokenGrant(token = token, validUntilMs = validUntilMs, domains = domains)
            }

            val challenges =
                response.message(3)
                    ?: throw Spotify.SpotifyException(502, "ClientToken response missing grant and challenges")
            val state =
                challenges.text(1)?.takeIf(String::isNotBlank)
                    ?: throw Spotify.SpotifyException(502, "ClientToken challenge missing state")

            val answers =
                challenges.messages(2).map { challenge ->
                    val type = challenge.number(1)
                    val hashcash =
                        challenge.message(4)?.takeIf { type == CHALLENGE_TYPE_HASHCASH }
                            ?: throw Spotify.SpotifyException(400, "Unsupported ClientToken challenge type=${type ?: -1}")
                    val bits = hashcash.number(1) ?: 0
                    val prefixHex =
                        hashcash.text(2)
                            ?: throw Spotify.SpotifyException(502, "ClientToken Hashcash challenge missing prefix")
                    val prefix =
                        decodeHex(prefixHex)
                            ?: throw Spotify.SpotifyException(502, "ClientToken Hashcash challenge has invalid hex prefix")
                    authLogger("D", "challenge", "client-token hashcash bits=$bits round=$round")
                    val answer = solveHashcash(byteArrayOf(), prefix, bits)
                    val suffixHex = answer.joinToString("") { "%02X".format(it) }
                    proto {
                        writeEnum(1, CHALLENGE_TYPE_HASHCASH)
                        writeBytes(4, proto { writeString(1, suffixHex) })
                    }
                }

            if (answers.isEmpty()) {
                throw Spotify.SpotifyException(502, "ClientToken returned empty challenge list")
            }

            requestBody =
                proto {
                    writeEnum(1, REQUEST_TYPE_CHALLENGE_ANSWERS)
                    writeBytes(
                        3,
                        proto {
                            writeString(1, state)
                            answers.forEach { writeBytes(2, it) }
                        },
                    )
                }
        }
        throw Spotify.SpotifyException(429, "ClientToken challenge limit exceeded")
    }

    private suspend fun postProtobuf(
        body: ByteArray,
        userAgent: String,
        round: Int,
    ): ByteArray {
        val response =
            httpClient.post(CLIENT_TOKEN_URL) {
                header(HttpHeaders.UserAgent, userAgent)
                header(HttpHeaders.Accept, PROTOBUF_MIME)
                setBody(ByteArrayContent(body, PROTOBUF_CONTENT_TYPE))
            }
        val status = response.status.value
        authLogger("D", "client-token", "http=$status round=$round")
        if (status == 429) {
            val retryAfter = response.headers[HttpHeaders.RetryAfter]?.trim()?.toLongOrNull() ?: 5L
            throw Spotify.SpotifyException(429, "ClientToken rate limited", retryAfterSec = retryAfter)
        }
        if (!response.status.isSuccess()) {
            authLogger("W", "client-token", "failed http=$status")
            throw Spotify.SpotifyException(status, "ClientToken request failed with HTTP $status")
        }
        return response.body()
    }

    private fun decodeHex(text: String): ByteArray? {
        if (text.length % 2 != 0 || text.any { it.digitToIntOrNull(16) == null }) return null
        return ByteArray(text.length / 2) { index ->
            (text[index * 2].digitToInt(16) * 16 + text[index * 2 + 1].digitToInt(16)).toByte()
        }
    }

    private companion object {
        const val CLIENT_TOKEN_URL = "https://clienttoken.spotify.com/v1/clienttoken"
        const val PROTOBUF_MIME = "application/x-protobuf"
        val PROTOBUF_CONTENT_TYPE = ContentType.parse(PROTOBUF_MIME)
        const val REQUEST_TYPE_CLIENT_DATA = 1
        const val REQUEST_TYPE_CHALLENGE_ANSWERS = 2
        const val CHALLENGE_TYPE_HASHCASH = 3
        const val MAX_CHALLENGE_ROUNDS = 3
    }
}
