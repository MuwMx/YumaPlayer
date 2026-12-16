/*
 * YumaPlayer (2026) | Adapted from Metrolist (GPL-3.0)
 * https://github.com/MetrolistGroup/Metrolist
 */

package re.muwmix.yuma.playback.video

import android.net.ConnectivityManager
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.constants.VideoQuality
import re.muwmix.yuma.innertube.musicvideo.CounterpartPositionMap
import re.muwmix.yuma.utils.resolver.YouTubeVideoStreamResolver
import timber.log.Timber

@Immutable
sealed interface VideoModeState {
    data object Idle : VideoModeState

    data class Resolving(
        val sourceSongId: String,
    ) : VideoModeState

    data class Active(
        val sourceSongId: String,
        val targetVideoId: String,
        val streamUrl: String,
        val qualityLabel: String,
        val isProgressive: Boolean,
        val width: Int,
        val height: Int,
        val isCounterpartVideo: Boolean,
        val clientUserAgent: String = "",
    ) : VideoModeState

    data class Error(
        val sourceSongId: String,
        val message: String,
    ) : VideoModeState
}

internal class YumaVideoModeController(
    private val scope: CoroutineScope,
    private val currentQualityProvider: () -> VideoQuality,
    private val connectivityManagerProvider: () -> ConnectivityManager,
    private val isLowDataProvider: () -> Boolean,
    private val currentPositionMsProvider: () -> Long,
    private val onReloadAudioForVideo: (sourceSongId: String, targetVideoId: String?, mappedPositionMs: Long, enableVideoAudio: Boolean) -> Unit,
    private val onOfficialVideoUnavailable: (sourceSongId: String) -> Unit = {},
) {
    private val _state = MutableStateFlow<VideoModeState>(VideoModeState.Idle)
    val state: StateFlow<VideoModeState> = _state.asStateFlow()

    private val _isVideoModeEnabled = MutableStateFlow(false)
    val isVideoModeEnabled: StateFlow<Boolean> = _isVideoModeEnabled.asStateFlow()

    private val _isResolving = MutableStateFlow(false)
    val isResolving: StateFlow<Boolean> = _isResolving.asStateFlow()

    private var activeJob: Job? = null
    private var generation = 0L

    @Volatile
    private var activeSourceSongId: String? = null

    @Volatile
    private var activeTargetVideoId: String? = null

    @Volatile
    private var activePositionMap: CounterpartPositionMap? = null

    fun activeVideoStreamFor(sourceMediaId: String): VideoModeState.Active? {
        if (!_isVideoModeEnabled.value) return null
        val active = _state.value as? VideoModeState.Active ?: return null
        return active.takeIf { it.sourceSongId == sourceMediaId }
    }

    fun activeAudioOverrideVideoId(sourceMediaId: String): String? {
        if (!_isVideoModeEnabled.value) return null
        val src = activeSourceSongId ?: return null
        if (src != sourceMediaId) return null
        return activeTargetVideoId
    }

    fun onTrackChanged(newSongId: String?) {
        if (newSongId == activeSourceSongId) return
        clearState(reloadAudio = false)
    }

    fun setVideoMode(
        enabled: Boolean,
        sourceSongId: String?,
        title: String,
        artists: List<String>,
        durationSec: Int?,
    ) {
        if (!enabled) {
            val prevSrc = activeSourceSongId
            val prevMap = activePositionMap
            val wasActive = _isVideoModeEnabled.value || activeTargetVideoId != null
            clearState(reloadAudio = false)
            if (wasActive && !prevSrc.isNullOrBlank()) {
                val curPos = currentPositionMsProvider().coerceAtLeast(0L)
                val mappedBack = prevMap?.reversed()?.mapPosition(curPos) ?: curPos
                Timber.tag(TAG).i("Switching Video -> Song for %s (pos %d -> %d)", prevSrc, curPos, mappedBack)
                onReloadAudioForVideo(prevSrc, null, mappedBack, false)
            }
            return
        }

        if (sourceSongId.isNullOrBlank() || sourceSongId.startsWith("local:")) {
            clearState(reloadAudio = false)
            return
        }

        val currentState = _state.value
        if (currentState is VideoModeState.Active && currentState.sourceSongId == sourceSongId) {
            _isVideoModeEnabled.value = true
            return
        }

        val gen = ++generation
        activeJob?.cancel()
        activeSourceSongId = sourceSongId
        _isVideoModeEnabled.value = true
        _isResolving.value = true
        _state.value = VideoModeState.Resolving(sourceSongId)

        activeJob =
            scope.launch(Dispatchers.IO) {
                try {
                    val counterpart =
                        MusicVideoResolver.resolveMusicVideo(
                            songId = sourceSongId,
                            title = title,
                            artists = artists,
                            durationSec = durationSec,
                        )
                    if (gen != generation) return@launch

                    if (counterpart == null) {
                        Timber.tag(TAG).i("No official music video for %s; staying in audio-only Song mode", sourceSongId)
                        withContext(Dispatchers.Main.immediate) {
                            if (gen != generation) return@withContext
                            activeSourceSongId = null
                            activeTargetVideoId = null
                            activePositionMap = null
                            _isVideoModeEnabled.value = false
                            _isResolving.value = false
                            _state.value = VideoModeState.Idle
                            onOfficialVideoUnavailable(sourceSongId)
                        }
                        return@launch
                    }

                    val targetId = counterpart.targetVideoId
                    val quality = currentQualityProvider()
                    val streamResult =
                        YouTubeVideoStreamResolver.resolveVideoStream(
                            videoId = targetId,
                            videoQuality = quality,
                            connectivityManager = connectivityManagerProvider(),
                            isLowDataMode = isLowDataProvider(),
                        )
                    if (gen != generation) return@launch

                    val stream = streamResult.getOrThrow()
                    if (gen != generation) return@launch

                    val effectiveTargetId = stream.videoId
                    val effectiveMap = if (effectiveTargetId == targetId) counterpart.positionMap else null

                    activeSourceSongId = sourceSongId
                    activeTargetVideoId = effectiveTargetId
                    activePositionMap = effectiveMap

                    withContext(Dispatchers.Main.immediate) {
                        if (gen != generation) return@withContext
                        val curPos = currentPositionMsProvider().coerceAtLeast(0L)
                        val mappedPos = effectiveMap?.mapPosition(curPos) ?: curPos
                        Timber.tag(TAG).i(
                            "Switching Song -> Video: %s -> %s (%s, pos %d -> %d)",
                            sourceSongId,
                            effectiveTargetId,
                            stream.qualityLabel,
                            curPos,
                            mappedPos,
                        )
                        _isResolving.value = false
                        _state.value =
                            VideoModeState.Active(
                                sourceSongId = sourceSongId,
                                targetVideoId = effectiveTargetId,
                                streamUrl = stream.streamUrl,
                                qualityLabel = stream.qualityLabel,
                                isProgressive = stream.isProgressive,
                                width = stream.width,
                                height = stream.height,
                                isCounterpartVideo = effectiveTargetId != sourceSongId,
                                clientUserAgent = stream.clientUserAgent,
                            )
                        onReloadAudioForVideo(sourceSongId, effectiveTargetId, mappedPos, true)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.tag(TAG).w(e, "Failed to resolve video mode for %s", sourceSongId)
                    withContext(Dispatchers.Main.immediate) {
                        if (gen != generation) return@withContext
                        _isResolving.value = false
                        _state.value =
                            VideoModeState.Error(
                                sourceSongId = sourceSongId,
                                message = e.message ?: "Video unavailable",
                            )
                    }
                }
            }
    }

    fun clearState(reloadAudio: Boolean = false) {
        generation++
        activeJob?.cancel()
        activeJob = null
        val prevSrc = activeSourceSongId
        activeSourceSongId = null
        activeTargetVideoId = null
        activePositionMap = null
        _isVideoModeEnabled.value = false
        _isResolving.value = false
        _state.value = VideoModeState.Idle
        if (reloadAudio && !prevSrc.isNullOrBlank()) {
            val pos = currentPositionMsProvider().coerceAtLeast(0L)
            onReloadAudioForVideo(prevSrc, null, pos, false)
        }
    }

    companion object {
        private const val TAG = "YumaVideoMode"
    }
}
