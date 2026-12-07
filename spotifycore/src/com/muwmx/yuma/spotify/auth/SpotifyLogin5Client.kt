// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.spotify.auth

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
import kotlinx.coroutines.CancellationException
import moe.rukamori.archivetune.spotify.Spotify
import java.util.UUID
import java.util.concurrent.TimeUnit

class SpotifyStoredCredential(
    val username: String,
    val bytes: ByteArray,
)

class SpotifyLoginGrant(
    val accessToken: String,
    val expiresAtMs: Long,
    val credential: SpotifyStoredCredential?,
) {
    fun isValid(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs < expiresAtMs
}

open class Login5Exception(
    val statusCode: Int,
    override val message: String,
    val errorCode: Int? = null,
    val retryAfterSec: Long = 0L,
) : Exception(message)

class Login5ProtocolRefusedException(
    message: String,
) : Login5Exception(400, message, errorCode = 3)

class Login5UnsupportedChallengeException(
    message: String,
) : Login5Exception(400, message)

class SpotifyLogin5Client(
    private val authLogger: (level: String, stage: String, message: String) -> Unit = { _, _, _ -> },
) {
    private val httpClient by lazy {
        HttpClient(OkHttp) {
            engine {
                config {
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

    suspend fun loginWithEmailCode(
        clientToken: String,
        deviceId: String,
        userAgent: String,
        email: String,
        flowId: String = UUID.randomUUID().toString(),
        onCodeChallenge: suspend (codeLength: Int) -> String,
    ): SpotifyLoginGrant {
        val credential = proto { writeString(1, email.trim()) }
        return try {
            exchange(
                clientToken = clientToken,
                deviceId = deviceId,
                userAgent = userAgent,
                method = METHOD_EMAIL,
                credentials = credential,
                version = 4,
                flowId = flowId,
                onCodeChallenge = onCodeChallenge,
            )
        } finally {
            credential.fill(0)
        }
    }

    suspend fun loginWithPassword(
        clientToken: String,
        deviceId: String,
        userAgent: String,
        usernameOrEmail: String,
        password: String,
        onCodeChallenge: suspend (codeLength: Int) -> String,
    ): SpotifyLoginGrant {
        val credential =
            proto {
                writeString(1, usernameOrEmail.trim())
                writeString(2, password)
            }
        return try {
            exchangeWithV3Fallback(
                clientToken = clientToken,
                deviceId = deviceId,
                userAgent = userAgent,
                method = METHOD_PASSWORD,
                credentials = credential,
                onCodeChallenge = onCodeChallenge,
            )
        } finally {
            credential.fill(0)
        }
    }

    suspend fun loginWithGoogle(
        clientToken: String,
        authCode: String?,
        idToken: String?,
        redirectUri: String,
        onCodeRequired: suspend (Int) -> String,
    ): SpotifyLoginGrant =
        loginWithGoogle(
            clientToken = clientToken,
            deviceId = "",
            userAgent = SpotifyAndroidIdentity.defaultUserAgent(),
            authCode = authCode,
            idToken = idToken,
            redirectUri = redirectUri,
            onCodeChallenge = onCodeRequired,
        )

    suspend fun loginWithGoogle(
        clientToken: String,
        deviceId: String,
        userAgent: String,
        authCode: String?,
        idToken: String?,
        redirectUri: String,
        onCodeChallenge: suspend (codeLength: Int) -> String,
    ): SpotifyLoginGrant {
        val cleanIdToken = idToken?.trim()?.takeIf { it.isNotEmpty() }
        val cleanAuthCode = authCode?.trim()?.takeIf { it.isNotEmpty() }
        val cleanRedirectUri = redirectUri.trim().takeIf { it.isNotEmpty() }

        if (cleanIdToken == null && cleanAuthCode == null) {
            throw Login5Exception(400, "Missing Google Sign-In credentials.")
        }

        if (cleanIdToken != null) {
            val idCredential =
                buildGoogleSignInCredentialBytes(
                    authCode = null,
                    idToken = cleanIdToken,
                    redirectUri = null,
                )
            try {
                return exchangeWithV3Fallback(
                    clientToken = clientToken,
                    deviceId = deviceId,
                    userAgent = userAgent,
                    method = METHOD_GOOGLE,
                    credentials = idCredential,
                    onCodeChallenge = onCodeChallenge,
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (cleanAuthCode == null) throw e
                authLogger("W", "login5", "google id_token failed, falling back to auth_code")
            } finally {
                idCredential.fill(0)
            }
        }

        val authCredential =
            buildGoogleSignInCredentialBytes(
                authCode = cleanAuthCode,
                idToken = null,
                redirectUri = cleanRedirectUri,
            )
        return try {
            exchangeWithV3Fallback(
                clientToken = clientToken,
                deviceId = deviceId,
                userAgent = userAgent,
                method = METHOD_GOOGLE,
                credentials = authCredential,
                onCodeChallenge = onCodeChallenge,
            )
        } finally {
            authCredential.fill(0)
        }
    }

    internal fun buildGoogleSignInCredentialBytes(
        authCode: String?,
        idToken: String?,
        redirectUri: String?,
    ): ByteArray =
        proto {
            authCode?.trim()?.takeIf { it.isNotEmpty() }?.let { writeString(1, it) }
            redirectUri?.trim()?.takeIf { it.isNotEmpty() }?.let { writeString(2, it) }
            idToken?.trim()?.takeIf { it.isNotEmpty() }?.let { writeString(3, it) }
        }

    private suspend fun exchangeWithV3Fallback(
        clientToken: String,
        deviceId: String,
        userAgent: String,
        method: Int,
        credentials: ByteArray,
        onCodeChallenge: suspend (codeLength: Int) -> String,
    ): SpotifyLoginGrant =
        try {
            exchange(
                clientToken = clientToken,
                deviceId = deviceId,
                userAgent = userAgent,
                method = method,
                credentials = credentials,
                version = 4,
                flowId = UUID.randomUUID().toString(),
                onCodeChallenge = onCodeChallenge,
            )
        } catch (_: Login5ProtocolRefusedException) {
            authLogger("W", "login5", "v4 refused for ${methodLabel(method)} flow, falling back to v3")
            exchange(
                clientToken = clientToken,
                deviceId = deviceId,
                userAgent = userAgent,
                method = method,
                credentials = credentials,
                version = 3,
                flowId = null,
                onCodeChallenge = onCodeChallenge,
            )
        }

    suspend fun restoreWithCredential(
        clientToken: String,
        deviceId: String,
        userAgent: String,
        saved: SpotifyStoredCredential,
    ): SpotifyLoginGrant {
        val credential =
            proto {
                writeString(1, saved.username)
                writeBytes(2, saved.bytes)
            }
        return try {
            exchange(
                clientToken = clientToken,
                deviceId = deviceId,
                userAgent = userAgent,
                method = METHOD_STORED_CREDENTIAL,
                credentials = credential,
                version = 3,
                flowId = null,
                onCodeChallenge = {
                    throw Login5Exception(401, "Stored credential requires interactive re-authentication")
                },
            )
        } finally {
            credential.fill(0)
        }
    }

    private suspend fun exchange(
        clientToken: String,
        deviceId: String,
        userAgent: String,
        method: Int,
        credentials: ByteArray,
        version: Int,
        flowId: String?,
        onCodeChallenge: suspend (codeLength: Int) -> String,
    ): SpotifyLoginGrant {
        var context: ByteArray? = null
        var solutions = emptyList<ByteArray>()
        var codeSubmitted = false
        val methodLabel = methodLabel(method)

        authLogger("D", "login5", "start method=$methodLabel version=v$version")
        repeat(MAX_ROUNDS) { round ->
            val requestBody =
                proto {
                    writeBytes(
                        1,
                        proto {
                            writeString(1, SpotifyAndroidIdentity.CLIENT_ID)
                            writeString(2, deviceId)
                        },
                    )
                    context?.let { writeBytes(2, it) }
                    if (solutions.isNotEmpty()) {
                        writeBytes(3, proto { solutions.forEach { writeBytes(1, it) } })
                    }
                    if (version == 4 && flowId != null) {
                        writeString(6, flowId)
                    }
                    writeBytes(method, credentials)
                }

            val responseBytes =
                try {
                    postLogin(
                        version = version,
                        clientToken = clientToken,
                        userAgent = userAgent,
                        body = requestBody,
                        methodLabel = methodLabel,
                        round = round,
                    )
                } finally {
                    requestBody.fill(0)
                }

            val response = SpotifyProto(responseBytes)
            response.message(1)?.let(::readGrant)?.let { grant ->
                authLogger(
                    "I",
                    "login5",
                    "success method=$methodLabel version=v$version hasCredential=${grant.credential != null}",
                )
                return grant
            }

            response.number(2)?.let { errorCode ->
                authLogger("W", "login5", "error method=$methodLabel version=v$version errorCode=$errorCode")
                throw mapLoginError(errorCode = errorCode, method = method, version = version, codeSubmitted = codeSubmitted)
            }

            val challengeContext =
                response.bytes(5)
                    ?: throw Login5Exception(502, "Login5 response missing challenge context")
            val challenges = response.message(3)?.messages(1).orEmpty()
            if (challenges.isEmpty() || challenges.size > 4) {
                throw Login5Exception(502, "Unexpected Login5 challenge count=${challenges.size}")
            }

            context = challengeContext
            solutions =
                challenges.map { challenge ->
                    val hashcash = challenge.message(1)
                    if (hashcash != null) {
                        val bits = hashcash.number(2) ?: 0
                        val prefix =
                            hashcash.bytes(1)
                                ?: throw Login5Exception(502, "Invalid Login5 Hashcash challenge")
                        authLogger("D", "challenge", "login5 hashcash bits=$bits round=$round")
                        val startedNs = System.nanoTime()
                        val suffix = solveHashcash(challengeContext, prefix, bits)
                        val elapsedNs = System.nanoTime() - startedNs
                        proto {
                            writeBytes(
                                1,
                                proto {
                                    writeBytes(1, suffix)
                                    writeBytes(
                                        2,
                                        proto {
                                            writeInt64(1, elapsedNs / 1_000_000_000L)
                                            writeInt32(2, (elapsedNs % 1_000_000_000L).toInt())
                                        },
                                    )
                                },
                            )
                        }
                    } else {
                        val codeChallenge =
                            challenge.message(2) ?: run {
                                val unsupportedField = (3..10).firstOrNull { challenge.bytes(it) != null }
                                authLogger(
                                    "W",
                                    "challenge",
                                    "unsupported challenge field=${unsupportedField ?: -1} version=v$version",
                                )
                                throw Login5UnsupportedChallengeException(
                                    if (method == METHOD_PASSWORD) {
                                        "Spotify requested an unsupported verification challenge. Try email code sign-in instead."
                                    } else {
                                        "Spotify requested an unsupported verification challenge."
                                    },
                                )
                            }
                        val length = codeChallenge.number(2)?.takeIf { it in 1..12 } ?: 6
                        authLogger("D", "challenge", "login5 codeChallenge length=$length round=$round")
                        val code = onCodeChallenge(length)
                        codeSubmitted = true
                        proto {
                            writeBytes(2, proto { writeString(1, code) })
                        }
                    }
                }
        }
        throw Login5Exception(429, "Login5 challenge limit exceeded")
    }

    private suspend fun postLogin(
        version: Int,
        clientToken: String,
        userAgent: String,
        body: ByteArray,
        methodLabel: String,
        round: Int,
    ): ByteArray {
        val response =
            httpClient.post("https://login5.spotify.com/v$version/login") {
                header(HttpHeaders.UserAgent, userAgent)
                header(HttpHeaders.Accept, PROTOBUF_MIME)
                header("client-token", clientToken)
                setBody(ByteArrayContent(body, PROTOBUF_CONTENT_TYPE))
            }
        val status = response.status.value
        authLogger("D", "login5", "http=$status method=$methodLabel version=v$version round=$round")
        if (status == 400) {
            throw Login5ProtocolRefusedException("Login5 rejected protocol v$version with HTTP 400")
        }
        if (status == 429) {
            val retryAfter = response.headers[HttpHeaders.RetryAfter]?.trim()?.toLongOrNull() ?: 5L
            throw Login5Exception(429, "Too many login attempts. Try again later.", retryAfterSec = retryAfter)
        }
        if (!response.status.isSuccess()) {
            throw Login5Exception(status, "Login5 request failed with HTTP $status")
        }
        return response.body()
    }

    private fun readGrant(ok: SpotifyProto): SpotifyLoginGrant {
        val access =
            ok.text(2)?.takeIf { it.isNotBlank() && it.all { ch -> ch in '!'..'~' } }
                ?: throw Login5Exception(502, "Invalid Login5 access token")
        val expiresSec =
            ok.number(4)?.takeIf { it > 0 }
                ?: throw Login5Exception(502, "Invalid Login5 token lifetime")
        val username = ok.text(1)?.takeIf(String::isNotBlank)
        val credential =
            ok.bytes(3)?.takeIf(ByteArray::isNotEmpty)?.let { bytes ->
                username?.let { SpotifyStoredCredential(it, bytes) }
            }
        val expiresAtMs = System.currentTimeMillis() + expiresSec * 1000L - minOf(30_000L, expiresSec * 100L)
        return SpotifyLoginGrant(accessToken = access, expiresAtMs = expiresAtMs, credential = credential)
    }

    private fun mapLoginError(
        errorCode: Int,
        method: Int,
        version: Int,
        codeSubmitted: Boolean,
    ): Login5Exception =
        when (errorCode) {
            1 ->
                Login5Exception(
                    statusCode = 401,
                    message =
                        when {
                            method == METHOD_EMAIL && codeSubmitted -> "Invalid or expired verification code."
                            method == METHOD_EMAIL -> "Email sign-in was rejected."
                            else -> "Invalid Spotify credentials."
                        },
                    errorCode = 1,
                )
            3 -> Login5ProtocolRefusedException("Login5 rejected protocol v$version (error=3)")
            5 -> Login5Exception(401, "No Spotify account found for this identifier.", errorCode = 5)
            6, 8 -> Login5Exception(429, "Too many attempts. Please try again later.", errorCode = errorCode)
            else -> Login5Exception(400, "Spotify sign-in failed (error $errorCode).", errorCode = errorCode)
        }

    private fun methodLabel(method: Int): String =
        when (method) {
            METHOD_STORED_CREDENTIAL -> "restore"
            METHOD_PASSWORD -> "password"
            METHOD_GOOGLE -> "google"
            METHOD_EMAIL -> "email"
            else -> "unknown"
        }

    private companion object {
        const val PROTOBUF_MIME = "application/x-protobuf"
        val PROTOBUF_CONTENT_TYPE = ContentType.parse(PROTOBUF_MIME)
        const val METHOD_STORED_CREDENTIAL = 100
        const val METHOD_PASSWORD = 101
        const val METHOD_GOOGLE = 108
        const val METHOD_EMAIL = 111
        const val MAX_ROUNDS = 4
    }
}
