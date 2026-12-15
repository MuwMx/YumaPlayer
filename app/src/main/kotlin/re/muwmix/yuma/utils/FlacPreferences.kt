/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.utils

import android.content.Context
import androidx.compose.runtime.Composable
import re.muwmix.yuma.constants.EnableLosslessKey
import re.muwmix.yuma.constants.EnableMonochromeKey
import re.muwmix.yuma.constants.EnableQobuzKey
import re.muwmix.yuma.constants.PlaybackSource
import re.muwmix.yuma.constants.PlaybackSourceKey
import re.muwmix.yuma.constants.QobuzAppIdKey
import re.muwmix.yuma.constants.QobuzAppSecretKey
import re.muwmix.yuma.constants.QobuzConnectedEmailKey
import re.muwmix.yuma.constants.QobuzUserAuthTokenKey
import re.muwmix.yuma.extensions.toEnum

@Composable
fun rememberCanDownloadFlac(): Boolean {
    val (enableLossless) = rememberPreference(EnableLosslessKey, false)
    val (playbackSource) = rememberEnumPreference(PlaybackSourceKey, PlaybackSource.YT_MUSIC)
    val (enableMonochrome) = rememberPreference(EnableMonochromeKey, true)
    val (enableQobuz) = rememberPreference(EnableQobuzKey, true)
    val (qobuzAppId) = rememberPreference(QobuzAppIdKey, "")
    val (qobuzAppSecret) = rememberPreference(QobuzAppSecretKey, "")
    val (qobuzUserAuthToken) = rememberPreference(QobuzUserAuthTokenKey, "")
    val (qobuzConnectedEmail) = rememberPreference(QobuzConnectedEmailKey, "")

    val hasManualTriple = qobuzAppId.isNotBlank() &&
        qobuzAppSecret.isNotBlank() &&
        qobuzUserAuthToken.isNotBlank()

    val hasQobuz = enableQobuz && (hasManualTriple || qobuzConnectedEmail.isNotBlank())
    return isLosslessEnabled(enableLossless, playbackSource) && (enableMonochrome || hasQobuz)
}

fun isLosslessEnabled(
    enableLossless: Boolean,
    playbackSource: PlaybackSource,
): Boolean = enableLossless || playbackSource == PlaybackSource.FLAC

suspend fun Context.isLosslessEnabled(): Boolean {
    val enableLossless = dataStore.getAsync(EnableLosslessKey, false)
    val playbackSource =
        dataStore
            .getAsync(PlaybackSourceKey, PlaybackSource.YT_MUSIC.name)
            .toEnum(PlaybackSource.YT_MUSIC)
    return isLosslessEnabled(enableLossless, playbackSource)
}
