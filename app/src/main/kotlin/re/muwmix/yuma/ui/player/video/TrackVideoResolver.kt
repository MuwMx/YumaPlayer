/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import re.muwmix.yuma.constants.AutoPlayVideoModeKey
import re.muwmix.yuma.constants.YouTubeVideoEnabledKey
import re.muwmix.yuma.playback.video.MusicVideoResolver
import re.muwmix.yuma.playback.video.ResolvedMusicVideoCounterpart
import re.muwmix.yuma.playback.video.VideoStreams
import re.muwmix.yuma.playback.video.YouTubeVideoModeState
import re.muwmix.yuma.playback.video.resolveYouTubeVideoStreams
import re.muwmix.yuma.spotify.SpotifyPlaceholders
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.utils.rememberPreference
import timber.log.Timber

private const val TRACK_SWITCH_DEBOUNCE_MS = 500L
private val videoLookupMutex = Mutex()

@Immutable
data class TrackVideoKey(
    val trackUrl: String = "",
    val title: String = "",
    val artist: String = "",
    val durationMs: Long = 0L,
)

@Immutable
internal data class ResolvedTrackVideo(
    val omv: ResolvedMusicVideoCounterpart? = null,
    val streams: VideoStreams? = null,
    val isEnabled: Boolean = false,
) {
    val hasCandidate: Boolean get() = isEnabled && omv != null && streams != null
}

internal val LocalResolvedTrackVideo = staticCompositionLocalOf<ResolvedTrackVideo?> { null }

@Composable
internal fun rememberResolvedTrackVideo(
    state: PlayerUiState,
    forceTrackEnabled: Boolean = false,
): ResolvedTrackVideo = rememberResolvedTrackVideo(
    key = TrackVideoKey(
        trackUrl = state.trackUrl,
        title = state.title,
        artist = state.artist,
        durationMs = state.durationMs,
    ),
    forceTrackEnabled = forceTrackEnabled,
)

@Composable
internal fun rememberResolvedTrackVideo(
    key: TrackVideoKey,
    forceTrackEnabled: Boolean = false,
): ResolvedTrackVideo {
    val (youtubeVideoEnabled) = rememberPreference(YouTubeVideoEnabledKey, defaultValue = true)
    val (autoPlayVideoMode) = rememberPreference(AutoPlayVideoModeKey, defaultValue = true)

    val isTrackVideoEnabled = forceTrackEnabled || YouTubeVideoModeState.isVideoEnabledForTrack(key.trackUrl, autoPlayVideoMode)

    var resolvedOmv by remember(key.trackUrl) { mutableStateOf<ResolvedMusicVideoCounterpart?>(null) }
    var resolvedStreams by remember(key.trackUrl) { mutableStateOf<VideoStreams?>(null) }

    LaunchedEffect(key.trackUrl, youtubeVideoEnabled) {
        resolvedOmv = null
        resolvedStreams = null
        if (!youtubeVideoEnabled || key.trackUrl.isBlank()) {
            return@LaunchedEffect
        }
        delay(TRACK_SWITCH_DEBOUNCE_MS)
        val videoLookupId = SpotifyPlaceholders.youtubeIdFor(key.trackUrl)
        if (videoLookupId.isBlank() || videoLookupId.startsWith("spotify:")) {
            return@LaunchedEffect
        }
        val durationSec = (key.durationMs / 1000L).toInt().takeIf { it > 0 }
        val artists = key.artist.split(',', '&').map { it.trim() }.filter { it.isNotBlank() }
        Timber.tag("YumaVideo").d("resolveOmv start track=${key.trackUrl} lookup=$videoLookupId")
        val counterpart = videoLookupMutex.withLock {
            MusicVideoResolver.resolveMusicVideo(
                songId = videoLookupId,
                title = key.title,
                artists = artists,
                durationSec = durationSec,
            )
        }
        Timber.tag("YumaVideo").d("resolveOmv done track=${key.trackUrl} target=${counterpart?.targetVideoId}")
        YouTubeVideoModeState.setOmvAvailable(key.trackUrl, counterpart != null)
        resolvedOmv = counterpart
    }

    LaunchedEffect(resolvedOmv, youtubeVideoEnabled, isTrackVideoEnabled) {
        val targetId = resolvedOmv?.targetVideoId
        if (!youtubeVideoEnabled || !isTrackVideoEnabled || targetId == null) {
            resolvedStreams = null
            return@LaunchedEffect
        }
        val cached = resolvedStreams
        if (cached != null && cached.videoId == targetId && !cached.isExpired) {
            Timber.tag("YumaVideo").d("resolveStreams cacheHit id=$targetId")
            return@LaunchedEffect
        }
        Timber.tag("YumaVideo").d("resolveStreams start id=$targetId")
        val result = videoLookupMutex.withLock { resolveYouTubeVideoStreams(targetId) }
        result.onSuccess {
            Timber.tag("YumaVideo").d("resolveStreams ok id=$targetId tracks=${it.tracks.size}")
        }.onFailure { err ->
            Timber.tag("YumaVideo").w(err, "resolveStreams failed id=$targetId")
        }
        resolvedStreams = result.getOrNull()
    }

    return ResolvedTrackVideo(
        omv = resolvedOmv,
        streams = resolvedStreams,
        isEnabled = youtubeVideoEnabled && isTrackVideoEnabled,
    )
}
