// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.flaccore.qbdlx

import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import re.muwmix.yuma.flaccore.FlacLogger

sealed interface QobuzLoginResult {
    data class Success(
        val token: String,
        val appId: String,
        val appSecret: String,
        val email: String? = null,
    ) : QobuzLoginResult

    data object InvalidCredentials : QobuzLoginResult
    data object FreeAccount : QobuzLoginResult
    data object Error : QobuzLoginResult
}

@Serializable
private data class QobuzLoginPayload(
    @SerialName("user_auth_token") val userAuthToken: String? = null,
    val user: QobuzUserPayload? = null,
)

@Serializable
private data class QobuzUserPayload(
    val email: String? = null,
    val credential: QobuzUserCredential? = null,
    val subscription: JsonElement? = null,
)

@Serializable
private data class QobuzUserCredential(
    val parameters: QobuzCredentialParameters? = null,
)

@Serializable
private data class QobuzCredentialParameters(
    @SerialName("lossless_streaming") val losslessStreaming: Boolean? = null,
    @SerialName("hires_streaming") val hiresStreaming: Boolean? = null,
)

class QobuzLoginClient(
    sharedClient: OkHttpClient,
    private val webCredentials: QobuzWebCredentials,
) {
    internal var httpClient: OkHttpClient = sharedClient
    internal var baseUrl: String = ORIGIN
    internal var json: Json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    private val logger = FlacLogger(TAG)

    suspend fun login(email: String, password: String): QobuzLoginResult = withContext(Dispatchers.IO) {
        val trimmedEmail = email.trim()
        if (trimmedEmail.isEmpty() || password.isEmpty()) {
            logger.w("user/login outcome=InvalidCredentials (empty input)")
            return@withContext QobuzLoginResult.InvalidCredentials
        }
        val creds = runCatching { webCredentials.fetch() }.getOrNull()
            ?: run {
                logger.w("user/login outcome=Error (webCredentials unavailable)")
                return@withContext QobuzLoginResult.Error
            }

        val url = "$baseUrl/api.json/0.2/user/login".toHttpUrl().newBuilder()
            .addQueryParameter("email", trimmedEmail)
            .addQueryParameter("password", md5(password))
            .addQueryParameter("app_id", creds.appId)
            .build()

        val req = Request.Builder()
            .url(url)
            .header("X-App-Id", creds.appId)
            .header("Accept", "application/json")
            .header("User-Agent", UA)
            .get()
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body.string()
                val result = classify(resp.code, body, creds)
                logOutcome("user/login", resp.code, result)
                result
            }
        }.getOrElse { e ->
            logger.w("user/login error: ${e::class.simpleName} outcome=Error")
            QobuzLoginResult.Error
        }
    }

    suspend fun loginWithToken(token: String): QobuzLoginResult = withContext(Dispatchers.IO) {
        val cleaned = cleanToken(token) ?: run {
            logger.w("user/get outcome=InvalidCredentials (invalid token format)")
            return@withContext QobuzLoginResult.InvalidCredentials
        }
        val creds = runCatching { webCredentials.fetch() }.getOrNull()
            ?: run {
                logger.w("user/get outcome=Error (webCredentials unavailable)")
                return@withContext QobuzLoginResult.Error
            }

        val url = "$baseUrl/api.json/0.2/user/get".toHttpUrl().newBuilder()
            .addQueryParameter("app_id", creds.appId)
            .build()

        val req = Request.Builder()
            .url(url)
            .header("X-App-Id", creds.appId)
            .header("X-User-Auth-Token", cleaned)
            .header("Accept", "application/json")
            .header("User-Agent", UA)
            .get()
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body.string()
                val result = classifyToken(resp.code, body, cleaned, creds)
                logOutcome("user/get", resp.code, result)
                result
            }
        }.getOrElse { e ->
            logger.w("user/get error: ${e::class.simpleName} outcome=Error")
            QobuzLoginResult.Error
        }
    }

    internal fun cleanToken(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_TOKEN_LENGTH) return null
        if (trimmed.any { it.isISOControl() || it.isWhitespace() }) return null
        return trimmed
    }

    internal fun classify(statusCode: Int, body: String, creds: QobuzWebCreds): QobuzLoginResult {
        if (statusCode == 400 || statusCode == 401) return QobuzLoginResult.InvalidCredentials
        if (statusCode !in 200..299) return QobuzLoginResult.Error

        val payload = runCatching { json.decodeFromString<QobuzLoginPayload>(body) }.getOrNull()
            ?: return QobuzLoginResult.Error
        val token = payload.userAuthToken?.trim()?.takeIf { it.isNotEmpty() }
            ?: return QobuzLoginResult.InvalidCredentials
        val user = payload.user
        if (user != null && isFreeAccount(user)) {
            return QobuzLoginResult.FreeAccount
        }
        return QobuzLoginResult.Success(
            token = token,
            appId = creds.appId,
            appSecret = creds.appSecret,
            email = user?.email?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    internal fun classifyToken(
        statusCode: Int,
        body: String,
        token: String,
        creds: QobuzWebCreds,
    ): QobuzLoginResult {
        if (statusCode == 400 || statusCode == 401) return QobuzLoginResult.InvalidCredentials
        if (statusCode !in 200..299) return QobuzLoginResult.Error

        val user = runCatching { json.decodeFromString<QobuzUserPayload>(body) }.getOrNull()
            ?: return QobuzLoginResult.Error
        if (isFreeAccount(user)) {
            return QobuzLoginResult.FreeAccount
        }
        return QobuzLoginResult.Success(
            token = token,
            appId = creds.appId,
            appSecret = creds.appSecret,
            email = user.email?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    private fun isFreeAccount(user: QobuzUserPayload): Boolean {
        val params = user.credential?.parameters
        if (params != null) {
            return params.losslessStreaming == false && params.hiresStreaming != true
        }
        val sub = user.subscription
        return sub == null || sub is JsonNull
    }

    private fun logOutcome(endpoint: String, statusCode: Int, result: QobuzLoginResult) {
        val outcome = when (result) {
            is QobuzLoginResult.Success -> "Success"
            QobuzLoginResult.InvalidCredentials -> "InvalidCredentials"
            QobuzLoginResult.FreeAccount -> "FreeAccount"
            QobuzLoginResult.Error -> "Error"
        }
        val msg = "$endpoint status=$statusCode outcome=$outcome"
        if (result is QobuzLoginResult.Success) logger.i(msg) else logger.w(msg)
    }

    private fun md5(input: String): String =
        MessageDigest.getInstance("MD5").digest(input.toByteArray())
            .joinToString("") { "%02x".format(it) }

    companion object {
        private const val TAG = "QobuzLogin"
        private const val ORIGIN = "https://www.qobuz.com"
        private const val UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"
        internal const val MAX_TOKEN_LENGTH = 512
    }
}
