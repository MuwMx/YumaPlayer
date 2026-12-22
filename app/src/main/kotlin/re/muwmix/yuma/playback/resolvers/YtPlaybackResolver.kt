/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.playback.resolvers

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.AudioQuality
import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.utils.YTPlayerUtils
import re.muwmix.yuma.utils.retryWithoutPlaybackLoginContext
import timber.log.Timber

internal fun MusicService.resolveYtPlaybackResponse(
    mediaId: String,
    shouldBypassFlac: Boolean,
    isMeteredConnection: Boolean,
    qualityOverride: AudioQuality? = null,
    preferMp4: Boolean = false,
): YTPlayerUtils.PlaybackData {
    val playbackData =
        runBlocking(Dispatchers.IO) {
            retryWithoutPlaybackLoginContext {
                YTPlayerUtils.playerResponseForPlayback(
                    mediaId,
                    audioQuality = qualityOverride ?: if (shouldBypassFlac) AudioQuality.LOW else configCollector.audioQuality,
                    connectivityManager = connectivityManager,
                    preferredStreamClient = configCollector.preferredStreamClient,
                    networkMetered = isMeteredConnection,
                    pinnedFormat = if (preferMp4) null else pinnedStreamFormat(mediaId),
                    preferMp4 = preferMp4,
                )
            }.recoverCatching { youtubeFailure ->
                if (youtubeFailure !is YTPlayerUtils.BotDetectionPlaybackException) throw youtubeFailure

                Timber.tag("MusicService").w(
                    youtubeFailure,
                    "YouTube stream clients hit bot detection for %s; trying external audio fallback",
                    mediaId,
                )
                throw youtubeFailure
            }
        }.getOrElse { throwable ->
            if (throwable is kotlinx.coroutines.CancellationException) {
                throw throwable
            }
            when {
                throwable is YTPlayerUtils.InvalidPlaybackLoginContextException -> {
                    promptLoginRecovery(mediaId, throwable.targetUrl)
                    throw PlaybackException(
                        getString(R.string.playback_requires_youtube_music_login_refresh),
                        throwable,
                        PlaybackException.ERROR_CODE_REMOTE_ERROR,
                    )
                }

                throwable is YTPlayerUtils.LoginRequiredForPlaybackException -> {
                    throw PlaybackException(
                        getString(R.string.playback_requires_youtube_music_confirmation),
                        throwable,
                        PlaybackException.ERROR_CODE_REMOTE_ERROR,
                    )
                }

                throwable is YTPlayerUtils.BotDetectionPlaybackException -> {
                    throw PlaybackException(
                        getString(R.string.error_no_stream),
                        throwable,
                        PlaybackException.ERROR_CODE_REMOTE_ERROR,
                    )
                }

                throwable is YTPlayerUtils.BadStreamPlayerResponseException -> {
                    throw PlaybackException(
                        getString(R.string.error_no_stream),
                        throwable,
                        PlaybackException.ERROR_CODE_REMOTE_ERROR,
                    )
                }

                throwable is PlaybackException -> {
                    throw throwable
                }

                throwable.isNetworkConnectionFailure() -> {
                    throw PlaybackException(
                        getString(R.string.error_no_internet),
                        throwable,
                        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    )
                }

                throwable.isRequestTimeout() -> {
                    throw PlaybackException(
                        getString(R.string.error_timeout),
                        throwable,
                        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                    )
                }

                else -> {
                    throw PlaybackException(
                        getString(R.string.error_unknown),
                        throwable,
                        PlaybackException.ERROR_CODE_REMOTE_ERROR,
                    )
                }
            }
        }

    return requireNotNull(playbackData) {
        getString(R.string.error_unknown)
    }
}

internal fun MusicService.resolveYtPlaybackDataSpec(
    dataSpec: DataSpec,
    mediaId: String,
    networkCacheKey: String,
    shouldBypassFlac: Boolean,
    isMeteredConnection: Boolean,
    knownContentLength: Long?,
): DataSpec {
    val playbackData = resolveYtPlaybackResponse(
        mediaId = mediaId,
        shouldBypassFlac = shouldBypassFlac,
        isMeteredConnection = isMeteredConnection,
    )
    return persistPlaybackFormat(
        dataSpec = dataSpec,
        mediaId = mediaId,
        networkCacheKey = networkCacheKey,
        knownContentLength = knownContentLength,
        playbackData = playbackData,
    )
}
