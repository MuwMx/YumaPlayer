package com.yuma.domain.model

import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable

/**
 * Domain model representing a music track.
 * Platform-agnostic - used across Android, Desktop, and shared logic.
 */
@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Int,
    val isrc: String? = null,
    val coverUrl: String? = null,
    val quality: AudioQuality = AudioQuality.HIGH,
    val format: AudioFormat = AudioFormat.FLAC,
    val bitDepth: Int = 16,
    val sampleRateHz: Int = 44100,
    val bitrateKbps: Int = 320,
    val tidalId: String? = null,
    val spotifyId: String? = null,
    val youtubeId: String? = null,
    val sourceService: SourceService = SourceService.LOCAL,
    val dateAdded: LocalDateTime = LocalDateTime.now(),
    val dateDownload: LocalDateTime? = null,
    val localPath: String? = null,
    val lyrics: String? = null,
    val replayGainDb: Double = -6.5,
    val bpm: Int = 120,
    val genre: String? = null,
    val year: Int? = null,
    val credits: TrackCredits? = null,
) {
    val displayTitle: String
        get() = if (title.isNotEmpty()) title else "Unknown Track"

    val displayArtist: String
        get() = if (artist.isNotEmpty()) artist else "Unknown Artist"

    val displayAlbum: String
        get() = if (album.isNotEmpty()) album else "Unknown Album"

    val isDownloaded: Boolean
        get() = localPath != null && localPath!.isNotEmpty()

    val fileSizeMb: Double
        get() = (durationSec.toDouble() * bitrateKbps / 8192).toDouble()

    fun copyWithLocalPath(path: String): Track = copy(localPath = path, dateDownload = LocalDateTime.now())
    fun copyWithQuality(quality: AudioQuality): Track = copy(quality = quality)
}

@Serializable
enum class AudioQuality {
    LOW,           // 96-128 kbps lossy
    HIGH,          // 256-320 kbps lossy (AAC/MP3/OGG)
    LOSSLESS,      // 16-bit/44.1kHz FLAC (~1411 kbps)
    HI_RES_LOSSLESS // 24-bit/96kHz+ FLAC (~2800+ kbps)
}

@Serializable
enum class AudioFormat {
    FLAC, MP3, AAC, OGG, OPUS, WAV, M4A
}

@Serializable
enum class SourceService {
    LOCAL, SPOTIFY, TIDAL, YOUTUBE_MUSIC, QOBUZ, DEEZER, SOUNDCLOUD, ADDON
}

@Serializable
data class TrackCredits(
    val producer: String? = null,
    val composer: String? = null,
    val label: String? = null,
    val mastering: String? = null,
    val isrc: String? = null,
)