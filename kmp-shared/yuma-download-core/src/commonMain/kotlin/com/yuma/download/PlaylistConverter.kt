package com.yuma.download

import com.yuma.domain.model.*
import com.yuma.domain.repository.*
import com.yuma.network.spotify.SpotifyApi
import com.yuma.network.spotify.SpotifyApi.SpotifyFormattedTrack
import com.yuma.tidal.matching.TidalTrackMatcher
import com.yuma.tidal.download.TidalDownloader
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.Clock
import java.util.concurrent.atomic.AtomicInteger

/**
 * Playlist Converter - Spotify to TIDAL FLAC conversion pipeline
 * Ported from Zero Music's resolvePlaylistUrl + download flow
 */
class PlaylistConverter(
    private val spotifyApi: SpotifyApi,
    private val tidalMatcher: TidalTrackMatcher,
    private val tidalDownloader: TidalDownloader,
    private val downloadManager: DownloadManager,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    data class ConversionProgress(
        val conversionId: String,
        val playlistTitle: String,
        val totalTracks: Int,
        val processedTracks: Int,
        val matchedTracks: Int,
        val downloadedTracks: Int,
        val failedTracks: Int,
        val currentTrack: String? = null,
        val status: ConversionStatus = ConversionStatus.PENDING,
        val errorMessage: String? = null,
        val startTime: Long = Clock.System.now().toEpochMilliseconds(),
        val endTime: Long = 0,
    ) {
        val matchRate: Float
            get() = if (totalTracks > 0) matchedTracks.toFloat() / totalTracks else 0f

        val downloadRate: Float
            get() = if (matchedTracks > 0) downloadedTracks.toFloat() / matchedTracks else 0f

        val overallProgress: Float
            get() = if (totalTracks > 0) processedTracks.toFloat() / totalTracks else 0f
    }

    enum class ConversionStatus {
        PENDING, MATCHING, DOWNLOADING, COMPLETED, FAILED, CANCELLED
    }

    data class ConversionResult(
        val conversionId: String,
        val playlistTitle: String,
        val totalTracks: Int,
        val matchedTracks: Int,
        val downloadedTracks: Int,
        val failedTracks: Int,
        val matchRate: Float,
        val downloadRate: Float,
        val outputFolder: String,
        val durationMs: Long,
        val trackResults: List<TrackResult>,
    )

    data class TrackResult(
        val spotifyTrack: SpotifyFormattedTrack,
        val tidalTrack: com.yuma.network.tidal.TidalTrack? = null,
        val status: TrackStatus = TrackStatus.PENDING,
        val errorMessage: String? = null,
        val localPath: String? = null,
    )

    enum class TrackStatus {
        PENDING, MATCHING, MATCHED, DOWNLOADING, DOWNLOADED, FAILED, SKIPPED
    }

    private val _activeConversions = MutableStateFlow<Map<String, ConversionProgress>>(emptyMap())
    val activeConversions: StateFlow<Map<String, ConversionProgress>> = _activeConversions

    /**
     * Convert a Spotify playlist to TIDAL FLAC downloads
     */
    suspend fun convertSpotifyPlaylist(
        spotifyUrl: String,
        outputFolder: String? = null,
        quality: AudioQuality = AudioQuality.HI_RES_LOSSLESS,
        allowDowngrade: Boolean = true,
        progressCallback: ((ConversionProgress) -> Unit)? = null
    ): Result<ConversionResult> = coroutineScope {
        val conversionId = "conv_${Clock.System.now().toEpochMilliseconds()}_${(0..9).map { (65 + (Math.random() * 25)).toInt() }.joinToString("")}"

        try {
            // 1. Resolve Spotify playlist
            updateProgress(conversionId, ConversionProgress(
                conversionId = conversionId,
                playlistTitle = "Resolving...",
                totalTracks = 0,
                processedTracks = 0,
                matchedTracks = 0,
                downloadedTracks = 0,
                failedTracks = 0,
                status = ConversionStatus.PENDING,
            ), progressCallback)

            val resolveResult = spotifyApi.resolveSpotifyUrl(spotifyUrl)
            if (resolveResult.isFailure) {
                return@coroutineScope Result.failure(resolveResult.exceptionOrNull()!!)
            }

            val resolved = resolveResult.getOrNull()!!
            if (!resolved.isPlaylist) {
                return@coroutineScope Result.failure(Exception("URL is not a playlist"))
            }

            val spotifyTracks = resolved.tracks
            val playlistTitle = resolved.title
            val safeFolderName = sanitizeFilename(playlistTitle)

            // 2. Match tracks to TIDAL
            updateProgress(conversionId, ConversionProgress(
                conversionId = conversionId,
                playlistTitle = playlistTitle,
                totalTracks = spotifyTracks.size,
                processedTracks = 0,
                matchedTracks = 0,
                downloadedTracks = 0,
                failedTracks = 0,
                status = ConversionStatus.MATCHING,
            ), progressCallback)

            val trackResults = mutableListOf<TrackResult>()
            val matchedTracks = mutableListOf<Pair<SpotifyFormattedTrack, com.yuma.network.tidal.TidalTrack>>()
            val failedMatches = mutableListOf<SpotifyFormattedTrack>()

            val processedCount = AtomicInteger(0)

            // Match in parallel with controlled concurrency
            awaitAll(spotifyTracks.map { spotifyTrack ->
                async {
                    updateProgress(conversionId, _activeConversions.value[conversionId]?.copy(
                        currentTrack = spotifyTrack.title,
                        processedTracks = processedCount.incrementAndGet(),
                    ) ?: return@async, progressCallback)

                    val trackResult = TrackResult(spotifyTrack = spotifyTrack, status = TrackStatus.MATCHING)
                    trackResults.add(trackResult)

                    val matchResult = tidalMatcher.matchTrack(
                        spotifyTrack.toTrack(),
                        "BR"
                    )

                    if (matchResult.isSuccess) {
                        val tidalTrack = matchResult.getOrNull()!!
                        trackResults[trackResults.indexOf(trackResult)] = trackResult.copy(
                            tidalTrack = tidalTrack,
                            status = TrackStatus.MATCHED,
                        )
                        matchedTracks.add(spotifyTrack to tidalTrack)
                    } else {
                        trackResults[trackResults.indexOf(trackResult)] = trackResult.copy(
                            status = TrackStatus.FAILED,
                            errorMessage = matchResult.exceptionOrNull()?.message ?: "Match failed",
                        )
                        failedMatches.add(spotifyTrack)
                    }
                }
            })

            // 3. Download matched tracks
            updateProgress(conversionId, ConversionProgress(
                conversionId = conversionId,
                playlistTitle = playlistTitle,
                totalTracks = spotifyTracks.size,
                processedTracks = spotifyTracks.size,
                matchedTracks = matchedTracks.size,
                downloadedTracks = 0,
                failedTracks = failedMatches.size,
                status = ConversionStatus.DOWNLOADING,
            ), progressCallback)

            val downloadedCount = AtomicInteger(0)
            val failedCount = AtomicInteger(failedMatches.size)

            for ((spotifyTrack, tidalTrack) in matchedTracks) {
                updateProgress(conversionId, _activeConversions.value[conversionId]?.copy(
                    currentTrack = spotifyTrack.title,
                    downloadedTracks = downloadedCount.get(),
                    failedTracks = failedCount.get(),
                ) ?: return@coroutineScope, progressCallback)

                val trackResultIdx = trackResults.indexOfFirst { it.spotifyTrack.id == spotifyTrack.id }
                if (trackResultIdx >= 0) {
                    trackResults[trackResultIdx] = trackResults[trackResultIdx].copy(status = TrackStatus.DOWNLOADING)
                }

                val downloadTask = DownloadTask(
                    id = "dl_${spotifyTrack.id}",
                    track = tidalTrack.toTrack().copy(
                        batchFolder = safeFolderName,
                        quality = quality,
                    ),
                    quality = quality,
                    allowDowngrade = allowDowngrade,
                    outputFolder = outputFolder,
                    batchFolder = safeFolderName,
                )

                val downloadResult = downloadManager.downloadTrack(
                    downloadTask,
                    getTidalToken()!!,
                    getHiresToken(),
                    "BR",
                    outputFolder
                ).await()

                if (downloadResult.isSuccess) {
                    val dlResult = downloadResult.getOrNull()!!
                    downloadedCount.incrementAndGet()
                    if (trackResultIdx >= 0) {
                        trackResults[trackResultIdx] = trackResults[trackResultIdx].copy(
                            status = TrackStatus.DOWNLOADED,
                            localPath = dlResult.savedPath,
                        )
                    }
                } else {
                    failedCount.incrementAndGet()
                    if (trackResultIdx >= 0) {
                        trackResults[trackResultIdx] = trackResults[trackResultIdx].copy(
                            status = TrackStatus.FAILED,
                            errorMessage = downloadResult.exceptionOrNull()?.message,
                        )
                    }
                }

                updateProgress(conversionId, _activeConversions.value[conversionId]?.copy(
                    downloadedTracks = downloadedCount.get(),
                    failedTracks = failedCount.get(),
                ) ?: return@coroutineScope, progressCallback)
            }

            // 4. Final result
            val endTime = Clock.System.now().toEpochMilliseconds()
            val startTime = _activeConversions.value[conversionId]?.startTime ?: endTime

            val finalProgress = ConversionProgress(
                conversionId = conversionId,
                playlistTitle = playlistTitle,
                totalTracks = spotifyTracks.size,
                processedTracks = spotifyTracks.size,
                matchedTracks = matchedTracks.size,
                downloadedTracks = downloadedCount.get(),
                failedTracks = failedCount.get(),
                status = ConversionStatus.COMPLETED,
                startTime = startTime,
                endTime = endTime,
            )

            _activeConversions.value = _activeConversions.value + (conversionId to finalProgress)
            progressCallback?.invoke(finalProgress)

            Result.success(ConversionResult(
                conversionId = conversionId,
                playlistTitle = playlistTitle,
                totalTracks = spotifyTracks.size,
                matchedTracks = matchedTracks.size,
                downloadedTracks = downloadedCount.get(),
                failedTracks = failedCount.get(),
                matchRate = if (spotifyTracks.size > 0) matchedTracks.size.toFloat() / spotifyTracks.size else 0f,
                downloadRate = if (matchedTracks.size > 0) downloadedCount.get().toFloat() / matchedTracks.size else 0f,
                outputFolder = outputFolder ?: getDefaultOutputFolder() + "/$safeFolderName",
                durationMs = endTime - startTime,
                trackResults = trackResults,
            ))

        } catch (e: Exception) {
            val errorProgress = _activeConversions.value[conversionId]?.copy(
                status = ConversionStatus.FAILED,
                errorMessage = e.message,
                endTime = Clock.System.now().toEpochMilliseconds(),
            ) ?: ConversionProgress(
                conversionId = conversionId,
                playlistTitle = "Unknown",
                totalTracks = 0,
                processedTracks = 0,
                matchedTracks = 0,
                downloadedTracks = 0,
                failedTracks = 0,
                status = ConversionStatus.FAILED,
                errorMessage = e.message,
                endTime = Clock.System.now().toEpochMilliseconds(),
            )
            _activeConversions.value = _activeConversions.value + (conversionId to errorProgress)
            progressCallback?.invoke(errorProgress)
            Result.failure(e)
        }
    }

    private fun updateProgress(
        conversionId: String,
        progress: ConversionProgress,
        callback: ((ConversionProgress) -> Unit)?
    ) {
        _activeConversions.value = _activeConversions.value + (conversionId to progress)
        callback?.invoke(progress)
    }

    fun getConversionProgress(conversionId: String): ConversionProgress? = _activeConversions.value[conversionId]

    fun observeConversions(): StateFlow<List<ConversionProgress>> = _activeConversions.map { it.values.toList() }

    private suspend fun getTidalToken(): String? = TODO("Get from settings repository")

    private suspend fun getHiresToken(): String? = TODO("Get from settings repository")

    private suspend fun getDefaultOutputFolder(): String = TODO("Get from settings repository")

    private fun sanitizeFilename(input: String): String {
        return input
            .replace(Regex("[<>:\"/\\\\|?*\\x00-\\x1F]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .substring(0, minOf(input.length, 140))
    }

    // Extension to convert SpotifyFormattedTrack to domain Track
    private fun SpotifyFormattedTrack.toTrack(): Track {
        return Track(
            id = id,
            title = title,
            artist = artist,
            album = album,
            durationSec = durationSec,
            isrc = isrc,
            coverUrl = coverUrl,
            quality = quality,
            format = AudioFormat.FLAC,
            bitDepth = bitDepth,
            sampleRateHz = sampleRateHz,
            bitrateKbps = bitrateKbps,
            sourceService = sourceService,
            batchFolder = batchFolder,
            lyrics = lrcText,
            replayGainDb = credits.replayGainDb,
            bpm = credits.bpm,
            genre = genre,
            year = credits.year,
            credits = TrackCredits(
                producer = credits.producer,
                composer = credits.composer,
                label = credits.label,
                mastering = credits.mastering,
                isrc = credits.isrc,
            ),
        )
    }

    // Extension to convert TidalTrack to domain Track
    private fun com.yuma.network.tidal.TidalTrack.toTrack(): Track {
        return Track(
            id = "tidal-$tidalId",
            title = title,
            artist = displayArtist,
            album = displayAlbum,
            durationSec = duration,
            isrc = isrc,
            coverUrl = coverUrl,
            quality = quality,
            format = AudioFormat.FLAC,
            bitDepth = if (quality == AudioQuality.HI_RES_LOSSLESS) 24 else 16,
            sampleRateHz = if (quality == AudioQuality.HI_RES_LOSSLESS) 96000 else 44100,
            bitrateKbps = when (quality) {
                AudioQuality.HI_RES_LOSSLESS -> 2800
                AudioQuality.LOSSLESS -> 1411
                else -> 320
            },
            tidalId = tidalId,
            sourceService = SourceService.TIDAL,
        )
    }
}