/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.auth

import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import re.muwmix.yuma.innertube.network.extractInnerTubeErrorReason
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

data class ClassifiedAuthError(
    val isConfirmedAuthFailure: Boolean,
    val httpStatus: Int?,
    val reason: String?,
    val isNetworkFailure: Boolean,
)

private const val MAX_CAUSE_DEPTH = 16
private const val MAX_REASON_LENGTH = 48

private val ENUM_BLOCK_INDICATORS =
    listOf(
        "USER_AGENT_BLOCKED",
        "BOT_GUARD",
        "CAPTCHA",
        "FORBIDDEN_BY_PROXY",
        "PROXY_AUTH",
        "PERMISSION_DENIED",
        "GEO_BLOCKED",
        "RATE_LIMIT",
        "QUOTA_EXCEEDED",
        "FAILED_PRECONDITION",
        "COUNTRY_RESTRICTION",
        "IP_BLOCKED",
    )

private val TEXT_BLOCK_INDICATORS =
    listOf(
        "<html",
        "<!DOCTYPE",
        "sorry/index",
        "unusual traffic",
    )

private val AUTH_REASON_TOKENS = listOf("UNAUTHENTICATED", "LOGIN_REQUIRED")

fun classifyAuthError(
    error: Throwable?,
    hasLoginCookie: Boolean,
): ClassifiedAuthError {
    val chain = error?.let(::collectCauseChain).orEmpty()
    val statuses = chain.mapNotNull { (it as? ClientRequestException)?.response?.status?.value }
    val authStatus = statuses.firstOrNull { it == 401 || it == 403 }
    val httpStatus = authStatus ?: statuses.firstOrNull()
    val messages = chain.mapNotNull { it.message }
    val combinedMessages = messages.joinToString("\n")
    val reason = extractSanitizedReason(messages, combinedMessages)
    val hasBlockIndicator =
        ENUM_BLOCK_INDICATORS.any { combinedMessages.contains(it, ignoreCase = true) } ||
            TEXT_BLOCK_INDICATORS.any { combinedMessages.contains(it, ignoreCase = true) }
    val hasAuthReason = AUTH_REASON_TOKENS.any { combinedMessages.contains(it, ignoreCase = true) }
    val hasStructuredAuthReason = messages.any { extractInnerTubeErrorReason(it) != null }
    val hasPlainTextResponse =
        chain.filterIsInstance<ClientRequestException>().any { error ->
            runCatching { error.response.headers["Content-Type"] }
                .getOrNull()
                ?.let(::isPlainTextOrHtmlContentType) == true
        }
    val has401 = statuses.contains(401)
    val has403 = statuses.contains(403)
    val hasNetworkCause =
        chain.any {
            it is UnknownHostException ||
                it is ConnectException ||
                it is NoRouteToHostException ||
                it is SocketTimeoutException ||
                it is HttpRequestTimeoutException ||
                it is IOException
        }
    val isNetworkFailure = hasNetworkCause && authStatus == null

    val isConfirmedAuthFailure =
        when {
            isNetworkFailure -> false
            has401 -> true
            hasAuthReason -> true
            hasBlockIndicator -> false
            has403 -> hasLoginCookie && !(hasPlainTextResponse && !hasStructuredAuthReason)
            else -> false
        }

    return ClassifiedAuthError(
        isConfirmedAuthFailure = isConfirmedAuthFailure,
        httpStatus = httpStatus,
        reason = reason,
        isNetworkFailure = isNetworkFailure,
    )
}

private fun collectCauseChain(error: Throwable): List<Throwable> {
    val chain = ArrayList<Throwable>()
    var current: Throwable? = error
    var depth = 0
    while (current != null && depth < MAX_CAUSE_DEPTH && chain.none { it === current }) {
        chain.add(current)
        current = current.cause
        depth++
    }
    return chain
}

private fun extractSanitizedReason(
    messages: List<String>,
    combinedMessages: String,
): String? {
    messages.forEach { message ->
        extractInnerTubeErrorReason(message)?.let { return sanitizeReason(it) }
    }
    val token =
        AUTH_REASON_TOKENS.firstOrNull { combinedMessages.contains(it, ignoreCase = true) }
            ?: ENUM_BLOCK_INDICATORS.firstOrNull { combinedMessages.contains(it, ignoreCase = true) }
    return token?.let(::sanitizeReason)
}

private fun isPlainTextOrHtmlContentType(contentType: String): Boolean {
    val normalized = contentType.trim().lowercase()
    return normalized.startsWith("text/plain") || normalized.startsWith("text/html")
}

private fun sanitizeReason(raw: String): String? =
    raw
        .filter { it.isLetterOrDigit() || it == '_' }
        .take(MAX_REASON_LENGTH)
        .takeIf { it.isNotEmpty() }
