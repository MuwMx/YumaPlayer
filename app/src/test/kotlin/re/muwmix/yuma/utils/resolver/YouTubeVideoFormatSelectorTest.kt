package re.muwmix.yuma.utils.resolver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import re.muwmix.yuma.constants.VideoQuality
import re.muwmix.yuma.innertube.models.ResponseContext
import re.muwmix.yuma.innertube.models.response.PlayerResponse

class YouTubeVideoFormatSelectorTest {

    private fun fmt(
        itag: Int,
        mimeType: String,
        bitrate: Int,
        width: Int? = 1280,
        height: Int? = 720,
        fps: Int? = 30,
        qualityLabel: String? = height?.let { "${it}p" },
    ) = PlayerResponse.StreamingData.Format(
        itag = itag,
        url = "https://example.invalid/video_$itag",
        mimeType = mimeType,
        bitrate = bitrate,
        width = width,
        height = height,
        contentLength = 10_000_000L,
        quality = qualityLabel ?: "medium",
        fps = fps,
        qualityLabel = qualityLabel,
        averageBitrate = bitrate,
        audioQuality = if (width == null) "AUDIO_QUALITY_MEDIUM" else null,
        approxDurationMs = "200000",
        audioSampleRate = if (width == null) 48000 else null,
        audioChannels = if (width == null) 2 else null,
        loudnessDb = null,
        lastModified = null,
        signatureCipher = null,
        cipher = null,
    )

    private fun response(
        adaptive: List<PlayerResponse.StreamingData.Format>,
        progressive: List<PlayerResponse.StreamingData.Format>? = null,
    ) = PlayerResponse(
        responseContext = ResponseContext(visitorData = "v", serviceTrackingParams = emptyList()),
        playabilityStatus = PlayerResponse.PlayabilityStatus(status = "OK", reason = null),
        playerConfig = null,
        streamingData = PlayerResponse.StreamingData(
            formats = progressive,
            adaptiveFormats = adaptive,
            expiresInSeconds = 21600,
        ),
        videoDetails = null,
        playbackTracking = null,
    )

    @Test
    fun `auto selects 720p on wifi, 480p on metered, and 360p in low data mode`() {
        val resp = response(
            adaptive = listOf(
                fmt(251, "audio/webm; codecs=\"opus\"", 160_000, width = null, height = null),
                fmt(134, "video/mp4; codecs=\"avc1.4d401e\"", 400_000, 640, 360),
                fmt(135, "video/mp4; codecs=\"avc1.4d401f\"", 800_000, 854, 480),
                fmt(136, "video/mp4; codecs=\"avc1.4d401f\"", 1_500_000, 1280, 720),
                fmt(137, "video/mp4; codecs=\"avc1.640028\"", 3_200_000, 1920, 1080),
            ),
        )

        val wifi = YouTubeVideoStreamResolver.selectVideoFormatCandidates(resp, VideoQuality.AUTO, isMetered = false, isLowDataMode = false)
        assertEquals(136, wifi.first().itag)

        val metered = YouTubeVideoStreamResolver.selectVideoFormatCandidates(resp, VideoQuality.AUTO, isMetered = true, isLowDataMode = false)
        assertEquals(135, metered.first().itag)

        val lowData = YouTubeVideoStreamResolver.selectVideoFormatCandidates(resp, VideoQuality.AUTO, isMetered = false, isLowDataMode = true)
        assertEquals(134, lowData.first().itag)
    }

    @Test
    fun `prefers hardware-friendly H264 over VP9 and AV1 at the same resolution and excludes audio`() {
        val resp = response(
            adaptive = listOf(
                fmt(251, "audio/webm; codecs=\"opus\"", 160_000, width = null, height = null),
                fmt(399, "video/mp4; codecs=\"av01.0.08M.08\"", 2_200_000, 1920, 1080),
                fmt(248, "video/webm; codecs=\"vp9\"", 2_500_000, 1920, 1080),
                fmt(137, "video/mp4; codecs=\"avc1.640028\"", 3_000_000, 1920, 1080),
            ),
        )

        val candidates = YouTubeVideoStreamResolver.selectVideoFormatCandidates(resp, VideoQuality.Q_1080P, isMetered = false, isLowDataMode = false)
        assertTrue(candidates.none { it.isAudio })
        assertEquals(listOf(137, 248, 399), candidates.map { it.itag })
    }

    @Test
    fun `falls back to progressive formats when adaptive video is absent`() {
        val resp = response(
            adaptive = listOf(
                fmt(251, "audio/webm; codecs=\"opus\"", 160_000, width = null, height = null),
            ),
            progressive = listOf(
                fmt(18, "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"", 500_000, 640, 360),
            ),
        )

        val candidates = YouTubeVideoStreamResolver.selectVideoFormatCandidates(resp, VideoQuality.Q_720P, isMetered = false, isLowDataMode = false)
        assertEquals(listOf(18), candidates.map { it.itag })
    }
}
