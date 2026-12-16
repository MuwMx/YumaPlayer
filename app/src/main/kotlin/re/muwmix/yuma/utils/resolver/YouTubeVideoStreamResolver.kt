/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.utils.resolver

import android.net.ConnectivityManager
import kotlinx.coroutines.CancellationException
import re.muwmix.yuma.constants.PlayerStreamClient
import re.muwmix.yuma.constants.VideoQuality
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.YouTubeClient
import re.muwmix.yuma.innertube.models.response.PlayerResponse
import re.muwmix.yuma.innertube.network.PlaybackAuthState
import re.muwmix.yuma.utils.StreamUrlCache
import timber.log.Timber
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class ResolvedYouTubeVideo(
    val videoId: String,
    val streamUrl: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val fps: Int?,
    val qualityLabel: String,
    val clientUserAgent: String,
    val expiresAtMs: Long,
    val isProgressive: Boolean = false,
)

object YouTubeVideoStreamResolver {
    private const val TAG = "YouTubeVideoResolver"
    private const val EXPIRY_SAFETY_MS = 60_000L

    private val videoUrlCache = ConcurrentHashMap<String, ResolvedYouTubeVideo>()

    fun invalidate(videoId: String) {
        videoUrlCache.keys.removeIf { it.startsWith("$videoId:") }
    }

    internal fun effectiveTargetHeight(
        videoQuality: VideoQuality,
        isMetered: Boolean,
        isLowDataMode: Boolean,
    ): Int =
        when (videoQuality) {
            VideoQuality.AUTO -> when {
                isLowDataMode -> 360
                isMetered -> 480
                else -> 720
            }
            VideoQuality.Q_360P -> 360
            VideoQuality.Q_480P -> 480
            VideoQuality.Q_720P -> 720
            VideoQuality.Q_1080P -> 1080
        }

    internal fun videoCodecRank(mimeType: String): Int {
        val lower = mimeType.lowercase(Locale.US)
        return when {
            lower.contains("avc1") || lower.contains("video/mp4") && !lower.contains("av01") -> 3
            lower.contains("vp9") || lower.contains("vp09") || lower.contains("video/webm") -> 2
            lower.contains("av01") -> 1
            else -> 0
        }
    }

    /**
     * Selects ranked YouTube video stream candidates from a [PlayerResponse].
     * Prefers adaptive video-only streams matching [videoQuality] with hardware-friendly codecs
     * (H.264/AVC1 > VP9 > AV1), and appends progressive muxed formats as fallback.
     */
    fun selectVideoFormatCandidates(
        playerResponse: PlayerResponse,
        videoQuality: VideoQuality,
        isMetered: Boolean,
        isLowDataMode: Boolean,
    ): List<PlayerResponse.StreamingData.Format> {
        val targetHeight = effectiveTargetHeight(videoQuality, isMetered, isLowDataMode)
        val streamingData = playerResponse.streamingData ?: return emptyList()

        val adaptiveVideos =
            streamingData.adaptiveFormats
                .asSequence()
                .filter { !it.isAudio && (it.height ?: 0) > 0 && it.bitrate > 0 }
                .filter { it.url != null || it.signatureCipher != null || it.cipher != null }
                .toList()

        val progressiveVideos =
            streamingData.formats
                .orEmpty()
                .asSequence()
                .filter { !it.isAudio && (it.height ?: 0) > 0 }
                .filter { it.url != null || it.signatureCipher != null || it.cipher != null }
                .toList()

        val preferWithinTarget =
            compareByDescending<PlayerResponse.StreamingData.Format> { it.height ?: 0 }
                .thenByDescending { videoCodecRank(it.mimeType) }
                .thenByDescending { it.url != null }
                .thenBy { (it.fps ?: 30) > 60 }
                .thenByDescending { it.bitrate }

        val preferClosestAboveTarget =
            compareBy<PlayerResponse.StreamingData.Format> { it.height ?: Int.MAX_VALUE }
                .thenByDescending { videoCodecRank(it.mimeType) }
                .thenByDescending { it.url != null }
                .thenByDescending { it.bitrate }

        val withinTarget = adaptiveVideos.filter { (it.height ?: 0) <= targetHeight }.sortedWith(preferWithinTarget)
        val aboveTarget = adaptiveVideos.filter { (it.height ?: 0) > targetHeight }.sortedWith(preferClosestAboveTarget)
        val progressiveRanked = progressiveVideos.sortedWith(preferWithinTarget)

        return (withinTarget + aboveTarget + progressiveRanked).distinctBy { it.itag }
    }

    internal suspend fun ensureVideoAuthState(videoId: String): PlaybackAuthState {
        val authState = YouTube.currentPlaybackAuthState()
        return if (authState.hasPlaybackLoginContext) {
            authState
        } else {
            PlaybackAuthCoordinator.ensureVisitorDataReady(
                videoId = videoId,
                authState = authState,
                reason = "youtube-video-playback",
            )
        }
    }

    internal fun orderedVideoClients(
        preferredStreamClient: PlayerStreamClient,
        authState: PlaybackAuthState,
    ): List<YouTubeClient> =
        PlaybackClientSelector.buildStreamClientOrder(
            preferredStreamClient = preferredStreamClient,
            authState = authState,
            includeVisionOs = true,
        ).filter { client ->
            // Prefer clients that reliably return adaptive video streams
            client != YouTubeClient.ANDROID_MUSIC || authState.hasPlaybackLoginContext
        }.ifEmpty {
            listOf(YouTubeClient.ANDROID_VR_NO_AUTH, YouTubeClient.IOS, YouTubeClient.WEB_REMIX)
        }

    internal suspend fun decipherVideoCandidateUrl(
        format: PlayerResponse.StreamingData.Format,
        videoId: String,
        client: YouTubeClient,
        authState: PlaybackAuthState,
    ): String? {
        if (PlaybackFormatSelector.shouldSkipCipheredWebCandidate(client, format, authState)) return null
        return PlaybackStreamUrlDecipher.findUrlOrNull(
            format = format,
            videoId = videoId,
            client = client,
            authState = authState,
        )
    }

    suspend fun resolveVideoStream(
        videoId: String,
        videoQuality: VideoQuality,
        connectivityManager: ConnectivityManager,
        preferredStreamClient: PlayerStreamClient = PlayerStreamClient.ANDROID_VR,
        isLowDataMode: Boolean = false,
    ): Result<ResolvedYouTubeVideo> {
        if (videoId.isBlank() || videoId.startsWith("spotify:")) {
            return Result.failure(IllegalArgumentException("Unsupported videoId for YouTube video playback: $videoId"))
        }

        val isMetered = runCatching { connectivityManager.isActiveNetworkMetered }.getOrDefault(false)
        val cacheKey = "$videoId:$videoQuality:$isMetered:$isLowDataMode"
        val now = System.currentTimeMillis()
        videoUrlCache[cacheKey]?.let { cached ->
            if (cached.expiresAtMs - EXPIRY_SAFETY_MS > now) {
                return Result.success(cached)
            } else {
                videoUrlCache.remove(cacheKey, cached)
            }
        }

        return runCatching {
            val authState = ensureVideoAuthState(videoId)
            val signatureTimestamp = PlaybackStreamUrlDecipher.getSignatureTimestampOrNull(videoId)
            val orderedClients = orderedVideoClients(preferredStreamClient, authState)

            var lastError: Throwable? = null
            for (client in orderedClients.take(6)) {
                try {
                    val poToken = authState.resolvePlayerPoToken(client)
                    val responseResult = YouTube.player(
                        videoId = videoId,
                        playlistId = null,
                        client = client,
                        signatureTimestamp = signatureTimestamp,
                        poToken = poToken,
                        setLogin = authState.hasPlaybackLoginContext && client.loginSupported,
                        authState = authState,
                    )
                    val response = responseResult.getOrNull() ?: continue
                    if (response.playabilityStatus.status != "OK") {
                        Timber.tag(TAG).d(
                            "Client %s playability=%s for %s",
                            client.clientName,
                            response.playabilityStatus.status,
                            videoId,
                        )
                        continue
                    }

                    val candidates = selectVideoFormatCandidates(
                        playerResponse = response,
                        videoQuality = videoQuality,
                        isMetered = isMetered,
                        isLowDataMode = isLowDataMode,
                    )
                    if (candidates.isEmpty()) continue
                    val progressiveItags = response.streamingData?.formats.orEmpty().map { it.itag }.toSet()

                    for (candidate in candidates) {
                        val url = decipherVideoCandidateUrl(candidate, videoId, client, authState) ?: continue

                        val expireSecs = StreamUrlCache.resolveExpireSeconds(
                            apiExpire = response.streamingData?.expiresInSeconds,
                            streamUrl = url,
                        )
                        val height = candidate.height ?: 0
                        val width = candidate.width ?: ((height * 16) / 9)
                        val label = candidate.qualityLabel?.takeIf { it.isNotBlank() } ?: "${height}p"
                        val resolved = ResolvedYouTubeVideo(
                            videoId = videoId,
                            streamUrl = url,
                            mimeType = candidate.mimeType,
                            width = width,
                            height = height,
                            fps = candidate.fps,
                            qualityLabel = label,
                            clientUserAgent = client.userAgent,
                            expiresAtMs = System.currentTimeMillis() + expireSecs * 1000L,
                            isProgressive = candidate.itag in progressiveItags,
                        )
                        videoUrlCache[cacheKey] = resolved
                        Timber.tag(TAG).i(
                            "Resolved YouTube video for %s via %s: %s (%dx%d %s)",
                            videoId,
                            client.clientName,
                            label,
                            width,
                            height,
                            candidate.mimeType,
                        )
                        return@runCatching resolved
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    lastError = t
                    Timber.tag(TAG).w(t, "Video resolve attempt failed on %s for %s", client.clientName, videoId)
                }
            }
            throw IllegalStateException("No playable YouTube video stream found for $videoId", lastError)
        }
    }
}
