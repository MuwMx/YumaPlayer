/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui

import androidx.media3.common.C
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import re.muwmix.yuma.db.entities.codecLabel
import re.muwmix.yuma.db.entities.formattedBitrate
import re.muwmix.yuma.db.entities.formattedQuality
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.playback.smart.TrackAnalyzer
import re.muwmix.yuma.ui.player.findCause
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.utils.LikeSourceResolver
import re.muwmix.yuma.utils.YTPlayerUtils

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackStateHolder(
    private val coroutineScope: CoroutineScope,
    private val connectionFlow: StateFlow<PlayerConnection?>,
    private val playerConnectionProvider: () -> PlayerConnection?,
    private val audioPlayerProvider: () -> Player?,
    private val uiStateProvider: () -> PlayerUiState,
    private val updateUiState: ((PlayerUiState) -> PlayerUiState) -> Unit,
    private val onResetLyrics: () -> Unit,
    private val onManageTicker: (Boolean) -> Unit,
) {
    private val sleepTimer get() = playerConnectionProvider()?.service?.sleepTimer

    init {
        coroutineScope.launch {
            connectionFlow
                .filterNotNull()
                .flatMapLatest { it.error }
                .collect { error ->
                    if (re.muwmix.yuma.BuildConfig.DEBUG && error != null) {
                        val hasLogin = error.findCause<YTPlayerUtils.LoginRequiredForPlaybackException>() != null ||
                            error.findCause<YTPlayerUtils.InvalidPlaybackLoginContextException>() != null
                        if (hasLogin) {
                            re.muwmix.yuma.playback.PlaybackTiming.log(
                                "LOGIN_REQUIRED_UI_DELIVERED",
                                mediaId = uiStateProvider().trackUrl,
                                extra = "code=${error.errorCode}",
                            )
                        }
                    }
                    updateUiState { it.copy(playbackError = error) }
                }
        }

        coroutineScope.launch {
            connectionFlow
                .filterNotNull()
                .flatMapLatest { it.service.sleepTimer.remainingSeconds }
                .collect { seconds ->
                    updateUiState {
                        it.copy(sleepTimerRemainingSeconds = if (seconds > 0L) seconds.toInt() else null)
                    }
                }
        }

        coroutineScope.launch {
            connectionFlow
                .filterNotNull()
                .flatMapLatest { it.service.transitionMarker }
                .collect { marker ->
                    updateUiState { it.copy(transitionMarker = marker) }
                }
        }

        coroutineScope.launch {
            connectionFlow
                .filterNotNull()
                .flatMapLatest { it.isMixing }
                .collect { mixing ->
                    updateUiState { it.copy(isMixing = mixing) }
                }
        }

        coroutineScope.launch {
            connectionFlow
                .filterNotNull()
                .flatMapLatest { connection -> connection.mediaMetadata.map { connection to it } }
                .collect { (connection, metadata) ->
                    if (metadata == null) {
                        val oldId = uiStateProvider().trackUrl
                        if (oldId.isNotEmpty()) {
                            onResetLyrics()
                        }
                        updateUiState {
                            it.copy(
                                trackUrl = "",
                                title = "",
                                artist = "",
                                album = null,
                                coverUrl = "",
                                isPlaying = connection.isPlaying.value,
                                trackAnalysis = null,
                            )
                        }
                        return@collect
                    }
                    val title = metadata.title
                    val artist = metadata.artists.joinToString { it.name }
                    val album = metadata.album?.title

                    val resolvedDuration = if (metadata.duration > 0) {
                        metadata.duration * 1000L
                    } else {
                        audioPlayerProvider()?.duration?.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
                    }

                    val incomingCoverUrl = metadata.thumbnailUrl?.trim()?.takeIf(String::isNotBlank)

                    val oldId = uiStateProvider().trackUrl
                    val newId = metadata.id
                    if (oldId != newId) {
                        onResetLyrics()
                    }

                    updateUiState { currentUi ->
                        val resolvedCoverUrl = incomingCoverUrl
                            ?: currentUi.coverUrl.takeIf { oldId == newId && it.isNotBlank() }
                            ?: ""
                        currentUi.copy(
                            title = title,
                            artist = artist,
                            album = album,
                            trackUrl = metadata.id,
                            durationMs = resolvedDuration,
                            coverUrl = resolvedCoverUrl,
                            isPlaying = connection.isPlaying.value,
                            trackAnalysis = TrackAnalyzer.getCached(metadata.id),
                        )
                    }
                }
        }

        coroutineScope.launch {
            TrackAnalyzer.analysisEvents.collect { (mediaId, analysis) ->
                updateUiState { current ->
                    if (current.trackUrl == mediaId) {
                        current.copy(trackAnalysis = analysis)
                    } else {
                        current
                    }
                }
            }
        }

        coroutineScope.launch {
            connectionFlow
                .filterNotNull()
                .flatMapLatest { it.playbackState }
                .collect { playbackState ->
                    val realDuration = audioPlayerProvider()?.duration?.takeIf { it > 0L && it != C.TIME_UNSET }
                    updateUiState { current ->
                        current.copy(
                            isLoading = playbackState == Player.STATE_BUFFERING,
                            isReady = playbackState == Player.STATE_READY,
                            durationMs = if (realDuration != null && current.durationMs <= 0L) realDuration else current.durationMs,
                        )
                    }
                }
        }

        coroutineScope.launch {
            connectionFlow
                .filterNotNull()
                .flatMapLatest { connection ->
                    combine(connection.mediaMetadata, connection.currentSong) { metadata, song ->
                        if (metadata == null) return@combine false
                        if (song != null) return@combine song.song.liked
                        val cleanSpotifyId = LikeSourceResolver.extractCleanSpotifyId(metadata.spotifyTrackId ?: metadata.id)
                        connection.service.database.getSongByMetadata(
                            songId = metadata.id,
                            spotifyId = cleanSpotifyId,
                            isrc = metadata.isrc?.takeIf { it.isNotBlank() },
                        )?.song?.liked == true
                    }
                }
                .collect { isLiked ->
                    updateUiState { currentUi ->
                        currentUi.copy(isLiked = isLiked)
                    }
                }
        }

        coroutineScope.launch {
            connectionFlow
                .filterNotNull()
                .flatMapLatest { connection -> connection.isPlaying }
                .collect { playing ->
                    updateUiState { it.copy(isPlaying = playing) }
                    onManageTicker(playing)
                }
        }

        coroutineScope.launch {
            connectionFlow
                .filterNotNull()
                .flatMapLatest { connection ->
                    combine(
                        connection.currentFormat,
                        connection.audioFormat,
                    ) { dbFormat, liveFormat ->
                        val liveValid = !liveFormat.isNullOrBlank() && liveFormat != "UNKNOWN"
                        val liveIsLossless =
                            liveValid &&
                                (liveFormat.startsWith("FLAC", ignoreCase = true) ||
                                    liveFormat.startsWith("ALAC", ignoreCase = true))
                        if (dbFormat != null) {
                            val dbIsLossless = dbFormat.codecLabel() == "FLAC" || dbFormat.codecLabel() == "ALAC"
                            val quality = if (dbIsLossless) {
                                dbFormat.formattedQuality()
                            } else {
                                dbFormat.formattedBitrate()
                            }
                            if (liveIsLossless && !dbIsLossless) {
                                // Never let stale cached lossy DB metadata override a live FLAC/ALAC stream
                                liveFormat
                            } else if (dbIsLossless && quality == "Unknown" && liveValid) {
                                liveFormat
                            } else {
                                "${dbFormat.codecLabel()} | $quality"
                            }
                        } else if (liveValid) {
                            liveFormat
                        } else {
                            ""
                        }
                    }
                }
                .collect { format ->
                    updateUiState { it.copy(codecInfo = format) }
                }
        }

        coroutineScope.launch {
            connectionFlow
                .filterNotNull()
                .flatMapLatest { it.shuffleModeEnabled }
                .collect { enabled ->
                    updateUiState { it.copy(shuffleState = if (enabled) "on" else "off") }
                }
        }

        coroutineScope.launch {
            connectionFlow
                .filterNotNull()
                .flatMapLatest { it.repeatMode }
                .collect { mode ->
                    val state = when (mode) {
                        Player.REPEAT_MODE_OFF -> "off"
                        Player.REPEAT_MODE_ONE -> "one"
                        Player.REPEAT_MODE_ALL -> "all"
                        else -> "off"
                    }
                    updateUiState { it.copy(repeatState = state) }
                }
        }
    }

    fun togglePlayPause() {
        val player = audioPlayerProvider() ?: return
        if (player.playbackState == Player.STATE_ENDED) {
            player.seekTo(0)
        } else if (player.playbackState == Player.STATE_BUFFERING) {
            if (player.playWhenReady) {
                player.pause()
            } else {
                playerConnectionProvider()?.service?.forceRevivePlayback()
            }
            return
        }
        if (player.playWhenReady) player.pause() else player.play()
    }

    fun playNext() {
        playerConnectionProvider()?.seekToNext()
    }

    fun playPrevious() {
        playerConnectionProvider()?.seekToPrevious()
    }

    fun forceSkipPrevious() {
        playerConnectionProvider()?.forceSkipPrevious()
    }

    fun toggleShuffle() {
        val player = audioPlayerProvider() ?: return
        player.shuffleModeEnabled = !player.shuffleModeEnabled
    }

    fun toggleRepeat() {
        val player = audioPlayerProvider() ?: return
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun toggleLike() {
        playerConnectionProvider()?.toggleLike()
    }

    fun adjustSleepTimer(minutes: Int) {
        val timer = sleepTimer ?: return
        val currentSeconds = timer.remainingSeconds.value
        val newMinutes = (currentSeconds / 60) + minutes
        if (newMinutes > 0) {
            timer.start(newMinutes.toInt())
        } else {
            timer.stop()
        }
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimer?.start(minutes)
    }

    fun stopSleepTimer() {
        sleepTimer?.stop()
    }
}
