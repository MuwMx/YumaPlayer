package com.yuma.desktop.platform

import com.yuma.domain.model.Track
import javafx.application.Platform
import javafx.beans.property.DoubleProperty
import javafx.beans.property.SimpleDoubleProperty
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Desktop Audio Player using JavaFX MediaPlayer (fallback)
 * Provides basic playback, crossfade, FLAC support via JavaFX
 */
class JavaFxAudioPlayer(
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + Job())
) {

    private var currentPlayer: MediaPlayer? = null
    private var nextPlayer: MediaPlayer? = null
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
        startPositionUpdater()
    }

    fun play(track: Track) {
        val path = track.localPath ?: return
        val file = File(path)
        if (!file.exists()) {
            _playbackState.value = PlaybackState.ERROR
            return
        }

        Platform.runLater {
            val media = Media(file.toURI().toString())
            val player = MediaPlayer(media)

            player.volume = _volume.value.toDouble()

            if (currentPlayer != null) {
                // Crossfade: prepare next player
                nextPlayer = player
                nextTrack = track
                startCrossfade()
            } else {
                doPlay(player, track)
            }
        }
    }

    private fun doPlay(player: MediaPlayer, track: Track) {
        currentPlayer = player
        currentTrack = track
        _playbackState.value = PlaybackState.PLAYING

        player.setOnReady {
            _duration.value = player.totalDuration.toMillis()
            player.play()
        }

        player.setOnEndOfMedia {
            onTrackEnd()
        }

        player.setOnError {
            val error = player.error
            if (error != null) {
                println("MediaPlayer error: ${error.message}")
                _playbackState.value = PlaybackState.ERROR
            }
        }

        player.volumeProperty().bindBidirectional(_volume.asDoubleProperty())
    }

    private fun startCrossfade() {
        val current = currentPlayer
        val next = nextPlayer
        nextTrack?.let { track ->
            _playbackState.value = PlaybackState.LOADING
        }

        // Fade out current over 5 seconds
        scope.launch {
            for (i in 10 downTo 0) {
                val vol = i / 10.0
                Platform.runLater { current?.volume = vol }
                kotlinx.coroutines.delay(500)
            }

            Platform.runLater {
                current?.stop()
                current?.dispose()
            }

            next?.let { player ->
                doPlay(player, nextTrack!!)
                nextTrack = null
                nextPlayer = null

                // Fade in
                for (i in 0..10) {
                    val vol = i / 10.0
                    Platform.runLater { currentPlayer?.volume = vol }
                    kotlinx.coroutines.delay(500)
                }
            }
        }
    }

    private fun onTrackEnd() {
        Platform.runLater {
            currentPlayer?.dispose()
            currentPlayer = null
            currentTrack = null

            val next = playbackQueue.poll()
            if (next != null) {
                play(next)
            } else {
                _playbackState.value = PlaybackState.IDLE
            }
        }
    }

    fun pause() {
        Platform.runLater {
            currentPlayer?.pause()
            _playbackState.value = PlaybackState.PAUSED
        }
    }

    fun resume() {
        Platform.runLater {
            currentPlayer?.play()
            _playbackState.value = PlaybackState.PLAYING
        }
    }

    fun stop() {
        Platform.runLater {
            currentPlayer?.stop()
            currentPlayer?.dispose()
            currentPlayer = null
            nextPlayer?.dispose()
            nextPlayer = null
            currentTrack = null
            nextTrack = null
            _playbackState.value = PlaybackState.IDLE
        }
    }

    fun seek(positionMs: Long) {
        Platform.runLater {
            currentPlayer?.seek(javafx.util.Duration.millis(positionMs.toDouble()))
        }
    }

    fun setVolume(vol: Float) {
        _volume.value = vol.coerceIn(0f, 1f)
        Platform.runLater {
            currentPlayer?.volume = _volume.value.toDouble()
        }
    }

    private fun startPositionUpdater() {
        scope.launch {
            while (true) {
                kotlinx.coroutines.delay(500)
                Platform.runLater {
                    currentPlayer?.currentTime?.let { time ->
                        _currentPosition.value = time.toMillis()
                    }
                    currentPlayer?.totalDuration?.let { duration ->
                        _duration.value = duration.toMillis()
                    }
                }
            }
        }
    }

    fun queueNext(track: Track) {
        playbackQueue.trySend(track)
    }

    fun getCurrentTrack(): Track? = currentTrack

    fun shutdown() {
        stop()
        scope.cancel()
    }

    private fun MutableStateFlow<Float>.asDoubleProperty(): DoubleProperty {
        return object : DoubleProperty() {
            override fun get(): Double = value.toDouble()
            override fun set(value: Double) {
                this@asDoubleProperty.value = value.toFloat()
            }
            override fun getBean(): Any = this@JavaFxAudioPlayer
            override fun getName(): String = "volume"
        }
    }
}

enum class PlaybackState {
    IDLE, LOADING, PLAYING, PAUSED, COMPLETED, ERROR
}