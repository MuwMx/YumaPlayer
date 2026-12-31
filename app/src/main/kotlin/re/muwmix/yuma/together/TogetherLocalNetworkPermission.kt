/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.together

import java.net.URI

const val ANDROID_17_SDK_INT = 37
const val PERMISSION_ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

enum class LocalNetworkPermissionAction {
    PROCEED,
    REQUEST_PERMISSION,
    SHOW_DENIED_ERROR,
}

fun resolveLocalNetworkPermissionAction(
    sdkInt: Int,
    isLanMode: Boolean,
    isGranted: Boolean,
    hasRequestedOnce: Boolean,
): LocalNetworkPermissionAction {
    if (!isLanMode || sdkInt < ANDROID_17_SDK_INT || isGranted) return LocalNetworkPermissionAction.PROCEED
    return if (hasRequestedOnce) {
        LocalNetworkPermissionAction.SHOW_DENIED_ERROR
    } else {
        LocalNetworkPermissionAction.REQUEST_PERMISSION
    }
}

private val IPV4_PATTERN = Regex("^\\d{1,3}(?:\\.\\d{1,3}){3}$")
private val HOST_PORT_PATTERN = Regex("^([A-Za-z0-9][A-Za-z0-9.-]*|\\d{1,3}(?:\\.\\d{1,3}){3}):\\d{1,5}$")

fun isLanJoinInput(input: String): Boolean {
    val trimmed = input.trim()
    if (trimmed.isBlank()) return false

    if (trimmed.contains("|")) {
        val parts = trimmed.split("|")
        return parts.size == 4 &&
            parts[0].isNotBlank() &&
            parts[1].toIntOrNull()?.let { it in 1..65535 } == true &&
            parts[2].isNotBlank() &&
            parts[3].isNotBlank()
    }

    val uri = runCatching { URI(trimmed) }.getOrNull()
    if (uri?.scheme != null) {
        return when (uri.scheme.lowercase()) {
            "archivetune", "yumaplayer" -> !(uri.host ?: uri.authority).isNullOrBlank()
            "ws", "wss", "http", "https" -> !uri.host.isNullOrBlank()
            else -> false
        }
    }

    return IPV4_PATTERN.matches(trimmed) || HOST_PORT_PATTERN.matches(trimmed)
}
