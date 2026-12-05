package com.yuma.desktop.platform

import com.yuma.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Desktop Audio Player using libmpv via JNI
 * Provides gapless playback, crossfade, FLAC support
 */
class DesktopAudioPlayer(
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + Job())
) {

    private val mpvHandle: Long = initMpv()
    private var currentTrack: Track? = null
    private var nextTrack: Track? = null
    private val playbackQueue = Channel<Track>(10)

    private val _playbackState = MutableStateFlow(PlaybackState.IDLE)
    val playbackState = _playbackState.asStateFlow()

    private val _currentPosition = MutableStateFlow(0L)
    val currentPosition = _currentPosition.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    val duration = _duration.asStateFlow()

    private val _volume = MutableStateFlow(1.0f)
    val volume = _volume.asStateFlow()

    init {
        configureMpv()
        startPlaybackLoop()
    }

    private external fun initMpv(): Long

    private external fun configureMpv(handle: Long)

    private external fun loadFile(handle: Long, path: String): Int

    private external fun setPause(handle: Long, pause: Boolean)

    private external fun seek(handle: Long, position: Double)

    private external fun setVolume(handle: Long, volume: Float)

    private external fun getTimePos(handle: Long): Double

    private external fun getDuration(handle: Long): Double

    private external fun getPause(handle: Long): Boolean

    private external fun setProperty(handle: Long, name: String, value: String): Int

    private external fun command(handle: Long, args: Array<String>): Int

    private fun configureMpv() {
        // Enable gapless playback
        setProperty(mpvHandle, "gapless-audio", "yes")
        setProperty(mpvHandle, "audio-buffer", "0.2")
        setProperty(mpvHandle, "audio-wait-open", "yes")

        // High quality resampling
        setProperty(mpvHandle, "audio-resampler", "soxr-vhq")
        setProperty(mpvHandle, "audio-dither", "auto")

        // FLAC decoding
        setProperty(mpvHandle, "flac-decoder", "ffmpeg")

        // Event observation
        command(mpvHandle, arrayOf("observe_property", "1", "time-pos"))
        command(mpvHandle, arrayOf("observe_property", "2", "duration"))
        command(mpvHandle, arrayOf("observe_property", "3", "pause"))
        command(mpvHandle, arrayOf("observe_property", "4", "eof-reached"))
    }

    fun play(track: Track) {
        scope.launch {
            if (currentTrack != null) {
                nextTrack = track
                // Trigger crossfade
                triggerCrossfade()
            } else {
                doPlay(track)
            }
        }
    }

    private fun doPlay(track: Track) {
        currentTrack = track
        _playbackState.value = PlaybackState.LOADING

        val path = track.localPath ?: return
        val file = File(path)
        if (!file.exists()) {
            _playbackState.value = PlaybackState.ERROR
            return
        }

        val result = loadFile(mpvHandle, file.absolutePath)
        if (result >= 0) {
            _playbackState.value = PlaybackState.PLAYING
            _duration.value = (getDuration(mpvHandle) * 1000).toLong()
        } else {
            _playbackState.value = PlaybackState.ERROR
        }
    }

    private fun triggerCrossfade() {
        // Crossfade: fade out current, fade in next
        scope.launch {
            // Fade out over 5 seconds
            for (i in 10 downTo 0) {
                setVolume(mpvHandle, i / 10.0f)
                kotlinx.coroutines.delay(500)
            }

            // Stop current
            command(mpvHandle, arrayOf("stop"))

            // Play next
            nextTrack?.let { doPlay(it) }
            nextTrack = null

            // Fade in
            for (i in 0..10) {
                setVolume(mpvHandle, i / 10.0f)
                kotlinx.coroutines.delay(500)
            }
        }
    }

    fun pause() {
        setPause(mpvHandle, true)
        _playbackState.value = PlaybackState.PAUSED
    }

    fun resume() {
        setPause(mpvHandle, false)
        _playbackState.value = PlaybackState.PLAYING
    }

    fun stop() {
        command(mpvHandle, arrayOf("stop"))
        currentTrack = null
        _playbackState.value = PlaybackState.IDLE
    }

    fun seek(positionMs: Long) {
        seek(mpvHandle, positionMs / 1000.0)
    }

    fun setVolume(vol: Float) {
        _volume.value = vol.coerceIn(0f, 1f)
        setVolume(mpvHandle, _volume.value)
    }

    private fun startPlaybackLoop() {
        scope.launch {
            while (true) {
                kotlinx.coroutines.delay(500)
                if (_playbackState.value == PlaybackState.PLAYING) {
                    val pos = getTimePos(mpvHandle)
                    if (pos >= 0) {
                        _currentPosition.value = (pos * 1000).toLong()
                    }

                    // Check for end of file
                    val eof = getPropertyInt("eof-reached")
                    if (eof == 1) {
                        onTrackEnd()
                    }
                }
            }
        }
    }

    private external fun getPropertyInt(name: String): Int

    private fun onTrackEnd() {
        scope.launch {
            _playbackState.value = PlaybackState.COMPLETED
            currentTrack = null

            // Play next from queue
            val next = playbackQueue.poll()
            if (next != null) {
                doPlay(next)
            } else {
                _playbackState.value = PlaybackState.IDLE
            }
        }
    }

    fun queueNext(track: Track) {
        playbackQueue.trySend(track)
    }

    fun getCurrentTrack(): Track? = currentTrack

    fun shutdown() {
        command(mpvHandle, arrayOf("quit"))
        scope.cancel()
    }

    companion object {
        @JvmStatic
        fun loadLibrary() {
            System.loadLibrary("mpv")
        }
    }
}

enum class PlaybackState {
    IDLE, LOADING, PLAYING, PAUSED, COMPLETED, ERROR
}