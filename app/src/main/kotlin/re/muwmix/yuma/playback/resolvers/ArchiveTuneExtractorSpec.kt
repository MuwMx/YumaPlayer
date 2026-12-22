/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.resolvers

import androidx.core.net.toUri
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.PlaybackSource
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.moriextractor.ArchiveTuneExtractorException
import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.utils.AuthScopedCacheValue

internal const val ArchiveTuneExtractorCacheFingerprintPrefix = "archivetune_extractor:"
internal const val ArchiveTuneExtractorCacheTtlMs = 5 * 60 * 1000L

internal fun MusicService.resolveArchiveTuneExtractorDataSpec(
    dataSpec: DataSpec,
    mediaId: String,
): DataSpec {
    val authState = YouTube.currentPlaybackAuthState()
    val authFingerprint = ArchiveTuneExtractorCacheFingerprintPrefix + authState.fingerprint
    val userPoToken = authState.resolveExtractorPoToken()
    val userGvsToken = authState.resolveExtractorGvsToken()
    val userCookies = authState.resolveExtractorCookies()

    playerEngineHolder.extractorPlaybackUrlCache[mediaId]
        ?.takeIf {
            it.isValidFor(
                authFingerprint = authFingerprint,
                minimumRemainingMs = 0L,
            )
        }?.let { cached ->
            scope.launch(Dispatchers.IO) { recoverSong(mediaId) }
            val targetDataKey = resolveTargetDataKey(mediaId, PlaybackSource.YT_MUSIC)
            val specWithKey = if (dataSpec.key != targetDataKey) dataSpec.buildUpon().setKey(targetDataKey).build() else dataSpec
            return specWithKey.withUri(cached.url.toUri())
        }

    val streamUrl =
        extractAudioUrl(
            mediaId = mediaId,
            userPoToken = userPoToken,
            cookies = userCookies,
            userGvsToken = userGvsToken,
        )

    val extractorCacheValue =
        AuthScopedCacheValue(
            url = streamUrl,
            expiresAtMs = System.currentTimeMillis() + ArchiveTuneExtractorCacheTtlMs,
            authFingerprint = authFingerprint,
        )
    playerEngineHolder.extractorPlaybackUrlCache[mediaId] = extractorCacheValue
    scope.launch(Dispatchers.IO) { recoverSong(mediaId) }
    val targetDataKey = resolveTargetDataKey(mediaId, PlaybackSource.YT_MUSIC)
    val specWithKey = if (dataSpec.key != targetDataKey) dataSpec.buildUpon().setKey(targetDataKey).build() else dataSpec
    return specWithKey.withUri(streamUrl.toUri())
}

private fun MusicService.extractAudioUrl(
    mediaId: String,
    userPoToken: String?,
    cookies: String?,
    userGvsToken: String?,
): String =
    runCatching {
        runBlocking(Dispatchers.IO) {
            playerEngineHolder.streamingExtractionManager.extractAudioUrl(
                videoUrl = mediaId.toYouTubeWatchUrl(),
                userPoToken = userPoToken,
                cookies = cookies,
                userGvsToken = userGvsToken,
            )
        }
    }.getOrElse { throwable ->
        throw mapExtractorThrowable(throwable)
    }

private fun MusicService.mapExtractorThrowable(throwable: Throwable): PlaybackException =
    when {
        throwable.isNetworkConnectionFailure() -> {
            PlaybackException(
                getString(R.string.error_no_internet),
                throwable,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            )
        }

        throwable.isRequestTimeout() -> {
            PlaybackException(
                getString(R.string.error_timeout),
                throwable,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            )
        }

        throwable is ArchiveTuneExtractorException -> {
            PlaybackException(
                getString(R.string.error_no_stream),
                throwable,
                PlaybackException.ERROR_CODE_REMOTE_ERROR,
            )
        }

        throwable is PlaybackException -> {
            throwable
        }

        else -> {
            PlaybackException(
                getString(R.string.error_unknown),
                throwable,
                PlaybackException.ERROR_CODE_REMOTE_ERROR,
            )
        }
    }
