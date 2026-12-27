/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.utils.resolver

import re.muwmix.yuma.innertube.PlaybackAuthState
import re.muwmix.yuma.innertube.models.YouTubeClient
import re.muwmix.yuma.innertube.models.response.PlayerResponse
import re.muwmix.yuma.innertube.pages.NewPipeUtils
import re.muwmix.yuma.utils.StreamClientUtils
import re.muwmix.yuma.utils.isJavaScriptPlayerExtractorFailure
import re.muwmix.yuma.utils.reportException
import timber.log.Timber

object PlaybackStreamUrlDecipher {
    private const val logTag = "PlaybackStreamUrlDecipher"

    /**
     * Wrapper around the [NewPipeUtils.getSignatureTimestamp] function which reports exceptions
     */
    internal suspend fun getSignatureTimestampOrNull(videoId: String): Int? {
        Timber.tag(logTag).i("Getting signature timestamp for videoId: $videoId")
        return NewPipeUtils
            .getSignatureTimestamp(videoId)
            .onSuccess { Timber.tag(logTag).i("Signature timestamp obtained: $it") }
            .onFailure {
                Timber.tag(logTag).e(it, "Failed to get signature timestamp")
                reportException(it)
            }.getOrNull()
    }

    /**
     * Wrapper around the [NewPipeUtils.getStreamUrl] function which reports exceptions.
     * Also patches cver to match the client version.
     */
    internal suspend fun findUrlOrNull(
        format: PlayerResponse.StreamingData.Format,
        videoId: String,
        client: YouTubeClient? = null,
        authState: PlaybackAuthState,
    ): String? {
        if (format.url.isNullOrBlank() && format.signatureCipher.isNullOrBlank() && format.cipher.isNullOrBlank()) {
            Timber.tag(logTag).d("Skipping format ${format.mimeType} for $videoId: no url or cipher")
            return null
        }
        Timber.tag(logTag).i("Finding stream URL for format: ${format.mimeType}, videoId: $videoId")
        var url =
            NewPipeUtils
                .getStreamUrl(format, videoId, client, authState)
                .onSuccess { Timber.tag(logTag).i("Stream URL obtained successfully") }
                .onFailure {
                    when {
                        it.isJavaScriptPlayerExtractorFailure() -> {
                            Timber.tag(logTag).w(it, "Skipping stream candidate because YouTube JavaScript decipher failed")
                        }
                        it.message == "Could not find format url" -> {
                            Timber.tag(logTag).d("Skipping unresolvable format candidate for $videoId: ${it.message}")
                        }
                        else -> {
                            Timber.tag(logTag).e(it, "Failed to get stream URL")
                            reportException(it)
                        }
                    }
                }.getOrNull() ?: return null

        // Patch cver in the URL to match the client we actually used
        if (client != null) {
            url = StreamClientUtils.patchClientVersion(url, client.clientVersion)
        }

        return url
    }
}
