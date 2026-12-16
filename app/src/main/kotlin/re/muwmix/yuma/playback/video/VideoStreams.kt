/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.video

import kotlinx.coroutines.CancellationException
import re.muwmix.yuma.constants.PlayerStreamClient
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.YouTubeClient
import re.muwmix.yuma.innertube.models.response.PlayerResponse
import re.muwmix.yuma.utils.StreamUrlCache
import re.muwmix.yuma.utils.resolver.PlaybackStreamUrlDecipher
import re.muwmix.yuma.utils.resolver.YouTubeVideoStreamResolver
import timber.log.Timber
import kotlin.math.abs

private const val TAG = "VideoStreams"
private const val EXPIRY_SAFETY_MS = 60_000L
private val CODECS_PATTERN = Regex("codecs=\"([^\"]+)\"")
private val LINE_STEPS = intArrayOf(144, 240, 360, 480, 720, 1080, 1440, 2160, 4320)
private val CODEC_FAMILIES = listOf("avc1", "vp9", "vp09", "av01")

data class VideoTrack(
    val itag: Int,
    val url: String,
    val mimeType: String,
    val codecs: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val bitrate: Int,
    val initRange: LongRange?,
    val indexRange: LongRange?,
    val contentLength: Long?,
    val lines: Int = videoLines(width, height),
) {
    val chunked: Boolean get() = initRange != null && indexRange != null
}

data class VideoStreams(
    val videoId: String,
    val tracks: List<VideoTrack>,
    val headers: Map<String, String>,
    val expiresAtMs: Long,
    val durationMs: Long,
    val sharpTracks: List<VideoTrack> = emptyList(),
) {
    val isExpired: Boolean get() = System.currentTimeMillis() > expiresAtMs - EXPIRY_SAFETY_MS

    val sizes: List<Int> get() = (tracks + sharpTracks).map { it.lines }.distinct().sortedDescending()

    fun tracksFor(lines: Int): List<VideoTrack> =
        if (sharpTracks.isNotEmpty() && lines > (tracks.lastOrNull()?.lines ?: 0)) sharpTracks else tracks

    fun trackFor(lines: Int): VideoTrack? {
        val family = tracksFor(lines)
        return family.lastOrNull { it.lines <= lines } ?: family.firstOrNull()
    }
}

val List<VideoTrack>.chunked: Boolean get() = isNotEmpty() && all { it.chunked }

internal fun videoLines(width: Int, height: Int): Int {
    val shortSide = minOf(width, height)
    if (shortSide <= 0) return 0
    val fromLongSide = maxOf(width, height) * 9 / 16
    val raw = maxOf(shortSide, fromLongSide)
    return LINE_STEPS.minBy { abs(it - raw) }
}

private fun PlayerResponse.StreamingData.Format.extractCodecs(): String =
    CODECS_PATTERN.find(mimeType)?.groupValues?.get(1).orEmpty()

private fun List<PlayerResponse.StreamingData.Format>.onePerSize(): List<PlayerResponse.StreamingData.Format> =
    groupBy { videoLines(it.width ?: 0, it.height ?: 0) }
        .values
        .map { group ->
            group.sortedWith(
                compareBy<PlayerResponse.StreamingData.Format> { (it.fps ?: 30) > 60 }
                    .thenByDescending { it.url != null }
                    .thenByDescending { it.bitrate },
            ).first()
        }
        .sortedBy { videoLines(it.width ?: 0, it.height ?: 0) }

private fun pickPrimaryFamily(formats: List<PlayerResponse.StreamingData.Format>): List<PlayerResponse.StreamingData.Format> {
    for (family in CODEC_FAMILIES) {
        val matches = formats.filter { it.extractCodecs().startsWith(family) }
        if (matches.isNotEmpty()) return matches.onePerSize()
    }
    return formats.onePerSize()
}

private fun pickSharpFamily(
    formats: List<PlayerResponse.StreamingData.Format>,
    aboveLines: Int,
): List<PlayerResponse.StreamingData.Format> {
    for (prefixes in listOf(listOf("vp9", "vp09"), listOf("av01"))) {
        val matches = formats.filter { fmt -> prefixes.any { fmt.extractCodecs().startsWith(it) } }.onePerSize()
        if (matches.any { videoLines(it.width ?: 0, it.height ?: 0) > aboveLines }) return matches
    }
    return emptyList()
}

private fun PlayerResponse.StreamingData.Format.toVideoTrack(url: String): VideoTrack =
    VideoTrack(
        itag = itag,
        url = url,
        mimeType = mimeType.substringBefore(';').trim(),
        codecs = extractCodecs(),
        width = width ?: 0,
        height = height ?: 0,
        fps = fps ?: 30,
        bitrate = bitrate,
        initRange = initRange?.toLongRange(),
        indexRange = indexRange?.toLongRange(),
        contentLength = contentLength,
    )

internal suspend fun resolveYouTubeVideoStreams(
    videoId: String,
    preferredStreamClient: PlayerStreamClient = PlayerStreamClient.ANDROID_VR,
): Result<VideoStreams> {
    if (videoId.isBlank() || videoId.startsWith("spotify:")) {
        return Result.failure(IllegalArgumentException("Unsupported videoId for YouTube video playback: $videoId"))
    }
    return runCatching {
        val authState = YouTubeVideoStreamResolver.ensureVideoAuthState(videoId)
        val signatureTimestamp = PlaybackStreamUrlDecipher.getSignatureTimestampOrNull(videoId)
        val orderedClients = YouTubeVideoStreamResolver.orderedVideoClients(preferredStreamClient, authState)

        var lastError: Throwable? = null
        for (client in orderedClients.take(6)) {
            try {
                val poToken = authState.resolvePlayerPoToken(client)
                val response = YouTube.player(
                    videoId = videoId,
                    playlistId = null,
                    client = client,
                    signatureTimestamp = signatureTimestamp,
                    poToken = poToken,
                    setLogin = authState.hasPlaybackLoginContext && client.loginSupported,
                    authState = authState,
                ).getOrNull() ?: continue
                if (response.playabilityStatus.status != "OK") continue

                val streamingData = response.streamingData ?: continue
                val adaptive = streamingData.adaptiveFormats.filter {
                    !it.isAudio && (it.width ?: 0) > 0 && (it.height ?: 0) > 0 && it.bitrate > 0
                }
                val progressive = streamingData.formats.orEmpty().filter {
                    !it.isAudio && (it.width ?: 0) > 0 && (it.height ?: 0) > 0
                }
                val sourcePool = adaptive.ifEmpty { progressive }
                if (sourcePool.isEmpty()) continue

                val primaryRaw = pickPrimaryFamily(sourcePool)
                val maxPrimaryLines = primaryRaw.maxOfOrNull { videoLines(it.width ?: 0, it.height ?: 0) } ?: 0
                val sharpRaw = if (adaptive.isNotEmpty()) pickSharpFamily(adaptive, maxPrimaryLines) else emptyList()

                suspend fun decipherAll(list: List<PlayerResponse.StreamingData.Format>): List<VideoTrack> =
                    list.mapNotNull { fmt ->
                        val url = YouTubeVideoStreamResolver.decipherVideoCandidateUrl(fmt, videoId, client, authState)
                            ?: return@mapNotNull null
                        fmt.toVideoTrack(url)
                    }

                val tracks = decipherAll(primaryRaw)
                if (tracks.isEmpty()) continue
                val sharpTracks = decipherAll(sharpRaw)
                val firstUrl = tracks.first().url
                val expireSecs = StreamUrlCache.resolveExpireSeconds(streamingData.expiresInSeconds, firstUrl)
                val durationMs = sourcePool.firstNotNullOfOrNull { it.approxDurationMs?.toLongOrNull()?.takeIf { d -> d > 0L } }
                    ?: response.videoDetails?.lengthSeconds?.toLongOrNull()?.let { it * 1000L }
                    ?: 0L

                return@runCatching VideoStreams(
                    videoId = videoId,
                    tracks = tracks,
                    headers = mapOf("User-Agent" to client.userAgent),
                    expiresAtMs = System.currentTimeMillis() + expireSecs * 1000L,
                    durationMs = durationMs,
                    sharpTracks = sharpTracks,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                lastError = t
                Timber.tag(TAG).w(t, "Video streams resolve attempt failed on %s for %s", client.clientName, videoId)
            }
        }
        throw IllegalStateException("No playable YouTube video streams found for $videoId", lastError)
    }
}
