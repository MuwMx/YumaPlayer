/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.video

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import re.muwmix.yuma.constants.VideoQuality
import re.muwmix.yuma.constants.VideoQualityKey
import re.muwmix.yuma.innertube.musicvideo.CounterpartPositionMap
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.utils.rememberEnumPreference

private const val SYNC_INTERVAL_MS = 250L
private const val MAX_REFRESHES = 3
private const val VIDEO_SESSION_SETTLE_DELAY_MS = 300L

@Composable
fun DriveYouTubeVideo(
    session: YouTubeVideoSession,
    initialStreams: VideoStreams,
    positionMap: CounterpartPositionMap?,
    lyricsOffsetMs: Long = 0L,
    isPlaying: Boolean,
    autoCap: Int,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val (quality) = rememberEnumPreference(VideoQualityKey, VideoQuality.AUTO)
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val running by rememberUpdatedState(isPlaying && lifecycle.isAtLeast(Lifecycle.State.STARTED))
    val currentPositionMap by rememberUpdatedState(positionMap)
    val currentLyricsOffsetMs by rememberUpdatedState(lyricsOffsetMs)
    var streams by remember(initialStreams.videoId) { mutableStateOf(initialStreams) }

    LaunchedEffect(initialStreams) {
        if (!initialStreams.isExpired) streams = initialStreams
    }

    fun targetPositionMs(songMs: Long): Long? {
        val shifted = (songMs + currentLyricsOffsetMs).coerceAtLeast(0L)
        currentPositionMap?.let { return it.mapPosition(shifted) }
        val duration = streams.durationMs
        return if (duration > 0L) shifted % duration else null
    }

    LaunchedEffect(session, streams) {
        if (session.loaded == streams) return@LaunchedEffect
        if (!session.hasFrame) {
            delay(VIDEO_SESSION_SETTLE_DELAY_MS)
        }
        session.load(streams, quality, autoCap, targetPositionMs(playerConnection.player.currentPosition) ?: 0L)
    }
    LaunchedEffect(session, quality, autoCap) {
        session.setQuality(quality, autoCap)
    }

    LaunchedEffect(session) {
        snapshotFlow { session.failures }
            .filter { it in 1..MAX_REFRESHES }
            .collectLatest { count ->
                delay(1_000L * count * count)
                resolveYouTubeVideoStreams(session.videoId).getOrNull()?.let { streams = it }
            }
    }

    LaunchedEffect(session, running) {
        if (!running) session.sync(null, 1f, false)
    }

    val syncLifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(session, syncLifecycle) {
        syncLifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                val player = playerConnection.player
                val active = running
                session.sync(targetPositionMs(player.currentPosition), player.playbackParameters.speed, active)
                if (!active) {
                    snapshotFlow { running }.first { it }
                    continue
                }
                delay(SYNC_INTERVAL_MS)
            }
        }
    }
}
