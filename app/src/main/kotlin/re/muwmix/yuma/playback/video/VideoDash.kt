/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.video

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import re.muwmix.yuma.utils.PlaybackDataResolver
import java.util.Locale

internal object VideoDash {
    private val MANIFEST_URI: Uri = Uri.parse("https://www.youtube.com/yuma-video.mpd")

    fun manifest(family: List<VideoTrack>, durationMs: Long): String? {
        if (!family.chunked || durationMs <= 0L) return null
        val mimeType = family.first().mimeType
        val tracks = family.filter { it.mimeType == mimeType }
        val duration = seconds(durationMs)
        return buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
            append("<MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\" profiles=\"urn:mpeg:dash:profile:isoff-on-demand:2011\"")
            append(" type=\"static\" minBufferTime=\"PT1.500S\" mediaPresentationDuration=\"").append(duration).append("\">")
            append("<Period start=\"PT0S\" duration=\"").append(duration).append("\">")
            append("<AdaptationSet id=\"0\" contentType=\"video\" mimeType=\"").append(escape(mimeType))
            append("\" subsegmentAlignment=\"true\" subsegmentStartsWithSAP=\"1\">")
            for (track in tracks) {
                val init = track.initRange ?: continue
                val index = track.indexRange ?: continue
                append("<Representation id=\"").append(track.itag)
                append("\" codecs=\"").append(escape(track.codecs))
                append("\" bandwidth=\"").append(track.bitrate)
                append("\" width=\"").append(track.width)
                append("\" height=\"").append(track.height)
                append("\" frameRate=\"").append(track.fps).append("\">")
                append("<BaseURL>").append(escape(track.url)).append("</BaseURL>")
                append("<SegmentBase indexRange=\"").append(index.first).append('-').append(index.last).append("\">")
                append("<Initialization range=\"").append(init.first).append('-').append(init.last).append("\"/>")
                append("</SegmentBase></Representation>")
            }
            append("</AdaptationSet></Period></MPD>")
        }
    }

    fun buildMediaSource(
        streams: VideoStreams,
        capLines: Int,
    ): Pair<MediaSource, Int> {
        val dataSource = OkHttpDataSource.Factory(PlaybackDataResolver.currentStreamClient())
            .setDefaultRequestProperties(streams.headers)
        val family = streams.tracksFor(capLines)
        val parsedManifest = manifest(family, streams.durationMs)?.let { xml ->
            runCatching { DashManifestParser().parse(MANIFEST_URI, xml.byteInputStream()) }.getOrNull()
        }
        if (parsedManifest != null) {
            val item = MediaItem.Builder().setUri(MANIFEST_URI).setMimeType(MimeTypes.APPLICATION_MPD).build()
            return DashMediaSource.Factory(dataSource).createMediaSource(parsedManifest, item) to 0
        }
        val track = streams.trackFor(capLines) ?: streams.tracks.first()
        val progressive = ProgressiveMediaSource.Factory(dataSource).createMediaSource(MediaItem.fromUri(track.url))
        return progressive to track.lines
    }

    private fun seconds(ms: Long): String = String.format(Locale.ROOT, "PT%.3fS", ms / 1000.0)

    private fun escape(text: String): String =
        text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
