package com.yuma.tidal.download

import com.yuma.domain.model.*
import com.yuma.domain.repository.DownloadTask
import com.yuma.flac.FlacTagger
import com.yuma.network.tidal.TidalApi
import com.yuma.network.tidal.PlaybackManifest
import com.yuma.network.tidal.TidalTrack
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.core.readBytes
import kotlinx.io.jvm.*
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.Inflater

/**
 * TIDAL Downloader - Ported from Zero Music mediaEngine.cjs downloadTidalTrackBinary()
 * Handles BTS direct streams and DASH MPD segmented downloads
 */
class TidalDownloader(
    private val tidalApi: TidalApi,
    private val flacTagger: FlacTagger,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    companion object {
        private const val BTS_MIME = "application/vnd.tidal.bts"
        private const val DASH_MIME = "application/dash+xml"
        private const val DOWNLOAD_TIMEOUT = 60_000
        private const val SEGMENT_TIMEOUT = 30_000
        private const val MAX_PARALLEL_SEGMENTS = 6
        private const val COVER_CACHE_SIZE = 64
    }

    // Cover cache
    private val coverCache = mutableMapOf<String, ByteArray>()
    private val coverCacheOrder = mutableListOf<String>()

    /**
     * Download a track from TIDAL
     * Returns the downloaded file path and metadata
     */
    suspend fun downloadTrack(
        task: DownloadTask,
        tidalToken: String,
        hiresToken: String? = null,
        countryCode: String = "BR",
        outputFolder: String? = null,
        progressCallback: ((Float, Long, Long) -> Unit)? = null
    ): Result<DownloadResult> = withContext(dispatcher) {
        try {
            val track = task.track
            var tidalId = track.tidalId
            var matchedTrack: TidalTrack? = null
            var knownQuality: AudioQuality? = null

            // If no tidalId, match the track first
            if (tidalId == null) {
                val matchResult = TidalTrackMatcher(tidalApi, dispatcher).matchTrack(track, countryCode)
                if (matchResult.isFailure) return Result.failure(matchResult.exceptionOrNull()!!)
                matchedTrack = matchResult.getOrNull()!!
                tidalId = matchedTrack!!.tidalId
                knownQuality = matchedTrack!!.quality
            }

            // Get playback manifest
            val quality = task.quality
            val manifestResult = tidalApi.getPlaybackManifest(tidalId!!, quality, countryCode)
            if (manifestResult.isFailure) {
                val error = manifestResult.exceptionOrNull()!!
                // 404 recovery: re-match if track unavailable
                if (error.message?.contains("404") == true && track.title.isNotEmpty() && matchedTrack == null) {
                    val rematchResult = TidalTrackMatcher(tidalApi, dispatcher).matchTrack(track, countryCode, tidalId)
                    if (rematchResult.isSuccess) {
                        matchedTrack = rematchResult.getOrNull()!!
                        tidalId = matchedTrack!!.tidalId
                        val retryManifest = tidalApi.getPlaybackManifest(tidalId!!, quality, countryCode)
                        if (retryManifest.isFailure) return Result.failure(retryManifest.exceptionOrNull()!!)
                        return downloadFromManifest(task, retryManifest.getOrNull()!!, matchedTrack!!, track, tidalToken, hiresToken, countryCode, outputFolder, progressCallback)
                    }
                }
                return Result.failure(error)
            }

            return downloadFromManifest(task, manifestResult.getOrNull()!!, matchedTrack ?: TidalTrack(id = tidalId!!.toInt(), title = track.title, duration = track.durationSec), track, tidalToken, hiresToken, countryCode, outputFolder, progressCallback)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun downloadFromManifest(
        task: DownloadTask,
        manifest: PlaybackManifest,
        tidalTrack: TidalTrack,
        originalTrack: Track,
        tidalToken: String,
        hiresToken: String?,
        countryCode: String,
        outputFolder: String?,
        progressCallback: ((Float, Long, Long) -> Unit)?
    ): Result<DownloadResult> {
        val manifestData = android.util.Base64.decode(manifest.manifest!!, android.util.Base64.DEFAULT)
        val manifestJson = String(manifestData)

        return when (manifest.manifestMimeType) {
            BTS_MIME -> downloadBtsStream(manifestJson, task, tidalTrack, originalTrack, outputFolder, progressCallback)
            DASH_MIME -> downloadDashStream(manifestJson, task, tidalTrack, originalTrack, outputFolder, progressCallback)
            else -> Result.failure(Exception("Unsupported manifest type: ${manifest.manifestMimeType}"))
        }
    }

    // BTS (Binary TIDAL Stream) - Direct HTTPS download
    private suspend fun downloadBtsStream(
        manifestJson: String,
        task: DownloadTask,
        tidalTrack: TidalTrack,
        originalTrack: Track,
        outputFolder: String?,
        progressCallback: ((Float, Long, Long) -> Unit)?
    ): Result<DownloadResult> {
        val bts = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString<BtsManifest>(manifestJson)
        val streamUrl = bts.urls?.firstOrNull() ?: return Result.failure(Exception("BTS manifest missing URL"))

        val mimeType = bts.mimeType ?: "audio/flac"
        val ext = if (mimeType.contains("flac") || bts.codecs?.any { it.contains("flac") } == true) "flac" else "m4a"

        return downloadSingleStream(streamUrl, ext, mimeType, task, tidalTrack, originalTrack, outputFolder, progressCallback)
    }

    // DASH MPD - Parallel segment download
    private suspend fun downloadDashStream(
        manifestJson: String,
        task: DownloadTask,
        tidalTrack: TidalTrack,
        originalTrack: Track,
        outputFolder: String?,
        progressCallback: ((Float, Long, Long) -> Unit)?
    ): Result<DownloadResult> {
        val segmentUrls = parseDashMpd(manifestJson)
        if (segmentUrls.isEmpty()) return Result.failure(Exception("DASH manifest has no segments"))

        val isFlac = manifestJson.contains("codecs=\"flac\"", ignoreCase = true)
        val ext = if (isFlac) "flac" else "m4a"
        val mimeType = if (isFlac) "audio/flac" else "audio/mp4"

        return downloadSegmentedStream(segmentUrls, ext, mimeType, task, tidalTrack, originalTrack, outputFolder, progressCallback)
    }

    private suspend fun downloadSingleStream(
        url: String,
        ext: String,
        mimeType: String,
        task: DownloadTask,
        tidalTrack: TidalTrack,
        originalTrack: Track,
        outputFolder: String?,
        progressCallback: ((Float, Long, Long) -> Unit)?
    ): Result<DownloadResult> {
        val connection = openConnection(url)
        connection.connectTimeout = DOWNLOAD_TIMEOUT
        connection.readTimeout = DOWNLOAD_TIMEOUT

        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            connection.disconnect()
            return Result.failure(Exception("Download failed: HTTP ${connection.responseCode}"))
        }

        val totalBytes = connection.contentLengthLong
        val inputStream = connection.inputStream
        val buffer = ByteArrayOutputStream()

        var downloaded = 0L
        val bufferArray = ByteArray(8192)
        while (true) {
            val read = inputStream.read(bufferArray)
            if (read == -1) break
            buffer.write(bufferArray, 0, read)
            downloaded += read
            progressCallback?.invoke(if (totalBytes > 0) downloaded.toFloat() / totalBytes else 0f, downloaded, totalBytes)
        }

        inputStream.close()
        connection.disconnect()

        val audioData = buffer.toByteArray()
        return finalizeDownload(audioData, ext, mimeType, task, tidalTrack, originalTrack, outputFolder)
    }

    private suspend fun downloadSegmentedStream(
        urls: List<String>,
        ext: String,
        mimeType: String,
        task: DownloadTask,
        tidalTrack: TidalTrack,
        originalTrack: Track,
        outputFolder: String?,
        progressCallback: ((Float, Long, Long) -> Unit)?
    ): Result<DownloadResult> {
        val chunks = Array<ByteArray?>(urls.size) { null }
        var totalDownloaded = 0L
        val totalUrls = urls.size

        // Download in parallel batches
        for (batchStart in urls.indices.step(MAX_PARALLEL_SEGMENTS)) {
            val batchEnd = min(batchStart + MAX_PARALLEL_SEGMENTS, urls.size)
            val batchUrls = urls.subList(batchStart, batchEnd)

            val results = batchUrls.mapIndexed { localIdx, segUrl ->
                downloadSegment(segUrl, SEGMENT_TIMEOUT).map { chunk ->
                    Pair(localIdx + batchStart, chunk)
                }
            }.awaitAll()

            for (result in results) {
                if (result.isFailure) return Result.failure(result.exceptionOrNull()!!)
                val (idx, chunk) = result.getOrNull()!!
                chunks[idx] = chunk
                totalDownloaded += chunk.size
                progressCallback?.invoke((totalDownloaded.toFloat() / urls.size), totalDownloaded.toLong(), urls.size.toLong())
            }
        }

        // Concatenate chunks
        val combined = chunks.filterNotNull().fold(ByteArrayOutputStream()) { out, chunk ->
            out.write(chunk)
            out
        }.toByteArray()

        return finalizeDownload(combined, ext, mimeType, task, tidalTrack, originalTrack, outputFolder)
    }

    private suspend fun downloadSegment(url: String, timeout: Int): Result<ByteArray> {
        return withContext(dispatcher) {
            var lastError: Exception? = null
            for (attempt in 0..1) {
                try {
                    val connection = openConnection(url)
                    connection.connectTimeout = timeout
                    connection.readTimeout = timeout

                    if (connection.responseCode != HttpURLConnection.HTTP_OK && connection.responseCode != 206) {
                        throw Exception("HTTP ${connection.responseCode}")
                    }

                    val inputStream = connection.inputStream
                    val buffer = ByteArrayOutputStream()
                    val bufferArray = ByteArray(8192)
                    while (true) {
                        val read = inputStream.read(bufferArray)
                        if (read == -1) break
                        buffer.write(bufferArray, 0, read)
                    }
                    inputStream.close()
                    connection.disconnect()
                    return Result.success(buffer.toByteArray())
                } catch (e: Exception) {
                    lastError = e
                    if (attempt == 0) Thread.sleep(250)
                }
            }
            Result.failure(lastError ?: Exception("Segment download failed"))
        }
    }

    private suspend fun finalizeDownload(
        audioData: ByteArray,
        ext: String,
        mimeType: String,
        task: DownloadTask,
        tidalTrack: TidalTrack,
        originalTrack: Track,
        outputFolder: String?
    ): Result<DownloadResult> {
        val artistName = originalTrack.artist
        val titleName = originalTrack.title
        val albumName = originalTrack.album
        val fileName = "${sanitizeFilename(artistName)} - ${sanitizeFilename(titleName)}.$ext"

        // Fetch cover art
        val coverUrl = originalTrack.coverUrl ?: tidalTrack.coverUrl
        var coverData: ByteArray? = null
        var coverMime = "image/jpeg"

        if (coverUrl != null) {
            coverData = fetchCover(coverUrl)
            if (coverData != null && coverUrl.lowercase().endsWith(".png")) coverMime = "image/png"
        }

        // Embed metadata into FLAC
        var finalAudioData = audioData
        if (ext == "flac") {
            finalAudioData = flacTagger.embedMetadata(
                audioData,
                FlacTagger.Tags(
                    title = titleName,
                    artist = artistName,
                    album = albumName,
                    year = originalTrack.year ?: java.time.Year.now().value,
                    genre = originalTrack.genre ?: "Lossless",
                    isrc = originalTrack.isrc ?: tidalTrack.isrc ?: "",
                    lyrics = originalTrack.lyrics ?: "",
                ),
                coverData,
                coverMime
            )
        }

        // Save to disk if output folder provided
        var savedPath: String? = null
        if (outputFolder != null) {
            val targetDir = File(outputFolder, sanitizeFilename(task.track.batchFolder.ifEmpty { "Downloads" }))
            targetDir.mkdirs()
            val file = File(targetDir, fileName)
            file.writeBytes(finalAudioData)
            savedPath = file.absolutePath

            // Save cover art sidecar
            if (coverData != null) {
                val coverFile = File(targetDir, "cover.jpg")
                if (!coverFile.exists()) coverFile.writeBytes(coverData)
            }

            // Save lyrics sidecar
            if (originalTrack.lyrics != null && originalTrack.lyrics!!.length > 15) {
                val lrcFile = File(targetDir, fileName.replace(Regex("\\.[^.]+$"), ".lrc"))
                lrcFile.writeText(originalTrack.lyrics!!)
            }
        }

        Result.success(DownloadResult(
            fileName = fileName,
            mimeType = mimeType,
            ext = ext,
            tidalId = tidalTrack.tidalId,
            quality = task.quality.name,
            bitDepth = originalTrack.bitDepth,
            sampleRateHz = originalTrack.sampleRateHz,
            sizeMb = (finalAudioData.size / 1024.0 / 1024.0),
            savedPath = savedPath,
            coverUrl = coverUrl,
            audioData = finalAudioData,
        ))
    }

    private fun fetchCover(url: String): ByteArray? {
        // Check cache
        return coverCache[url]?.also {
            // Move to front (LRU)
            coverCacheOrder.remove(url)
            coverCacheOrder.add(0, url)
        } ?: run {
            try {
                val connection = openConnection(url)
                connection.connectTimeout = 6000
                connection.readTimeout = 6000
                if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                    val data = connection.inputStream.readBytes()
                    connection.disconnect()
                    // Add to cache
                    if (coverCache.size >= COVER_CACHE_SIZE) {
                        val oldest = coverCacheOrder.removeAt(coverCacheOrder.lastIndex)
                        coverCache.remove(oldest)
                    }
                    coverCache[url] = data
                    coverCacheOrder.add(0, url)
                    data
                } else {
                    connection.disconnect()
                    null
                }
            } catch (e: Exception) {
                null
            }
        }
    }

    private fun openConnection(urlString: String): HttpURLConnection {
        val url = URL(urlString)
        val connection = url.openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
        connection.setRequestProperty("Referer", "https://music.youtube.com/")
        connection.doInput = true
        return connection
    }

    private fun parseDashMpd(mpdXml: String): List<String> {
        val initMatch = Regex("initialization=\"([^\"]+)\"").find(mpdXml)
        val mediaMatch = Regex("media=\"([^\"]+)\"").find(mpdXml)
        val startMatch = Regex("startNumber=\"(\\d+)\"").find(mpdXml)

        if (initMatch == null || mediaMatch == null) return emptyList()

        val initUrl = initMatch.groupValues[1].replace("&amp;", "&")
        val mediaTemplate = mediaMatch.groupValues[1].replace("&amp;", "&")
        val startNum = startMatch?.groupValues?.get(1)?.toIntOrNull() ?: 1

        // Count segments
        var segmentCount = 0
        val sRegex = Regex("<S\\b([^>]*)/?>")
        for (match in sRegex.findAll(mpdXml)) {
            val rMatch = Regex("r=\"(\\d+)\"").find(match.groupValues[1])
            segmentCount += 1 + (rMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0)
        }

        val urls = mutableListOf<String>()
        urls.add(initUrl)
        for (i in 0 until segmentCount) {
            urls.add(mediaTemplate.replace("\$Number\$", (startNum + i).toString()))
        }
        return urls
    }

    private fun sanitizeFilename(input: String): String {
        return input
            .replace(Regex("[<>:\"/\\\\|?*\\x00-\\x1F]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .substring(0, minOf(input.length, 140))
    }

    // Data classes
    @kotlinx.serialization.Serializable
    private data class BtsManifest(
        val urls: List<String>? = null,
        val mimeType: String? = null,
        val codecs: String? = null,
    )

    data class DownloadResult(
        val fileName: String,
        val mimeType: String,
        val ext: String,
        val tidalId: String,
        val quality: String,
        val bitDepth: Int,
        val sampleRateHz: Int,
        val sizeMb: Double,
        val savedPath: String?,
        val coverUrl: String?,
        val audioData: ByteArray,
    )
}