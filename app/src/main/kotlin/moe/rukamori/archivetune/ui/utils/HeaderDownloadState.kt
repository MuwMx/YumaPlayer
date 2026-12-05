/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.utils

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.core.net.toUri
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.playback.ExoDownloadService
import moe.rukamori.archivetune.spotify.SpotifyPlaceholders

@Immutable
sealed interface HeaderDownloadState {
    data object None : HeaderDownloadState

    data object Completed : HeaderDownloadState

    @Immutable
    data class Partial(
        val progress: Float,
    ) : HeaderDownloadState
}

@Immutable
data class HeaderDownloadItem(
    val id: String,
    val title: String,
)

fun headerDownloadState(
    songIds: List<String>,
    downloads: Map<String, Download>,
): HeaderDownloadState {
    if (songIds.isEmpty()) return HeaderDownloadState.None

    var completedCount = 0
    var progressTotal = 0f
    var hasAnyDownload = false

    val distinctSongIds = songIds.distinct()

    distinctSongIds.forEach { songId ->
        val download = downloads[songId]
        when (download?.state) {
            Download.STATE_COMPLETED -> {
                completedCount++
                progressTotal += 1f
                hasAnyDownload = true
            }

            Download.STATE_QUEUED,
            Download.STATE_DOWNLOADING,
            Download.STATE_RESTARTING,
            -> {
                val progress =
                    download.percentDownloaded
                        .takeIf { it >= 0f }
                        ?.div(100f)
                        ?: 0f
                progressTotal += progress.coerceIn(0f, 1f)
                hasAnyDownload = true
            }

            Download.STATE_STOPPED -> {
                if (download.stopReason != DOWNLOAD_STOP_REASON_NONE) {
                    val progress =
                        download.percentDownloaded
                            .takeIf { it >= 0f }
                            ?.div(100f)
                            ?: 0f
                    progressTotal += progress.coerceIn(0f, 1f)
                    hasAnyDownload = true
                }
            }
        }
    }

    val distinctCount = distinctSongIds.size
    return when {
        completedCount == distinctCount -> {
            HeaderDownloadState.Completed
        }

        hasAnyDownload -> {
            HeaderDownloadState.Partial(
                progress = (progressTotal / distinctCount).coerceIn(0f, 1f),
            )
        }

        else -> {
            HeaderDownloadState.None
        }
    }
}

private val downloadDispatchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

fun sendAddMissingDownloads(
    context: Context,
    songs: List<HeaderDownloadItem>,
    downloads: Map<String, Download>,
) {
    val itemsToAdd =
        songs
            .distinctBy { it.id }
            .filter { item -> downloads[item.id]?.state.shouldRequestDownload() }
    if (itemsToAdd.isEmpty()) return

    val appContext = context.applicationContext
    downloadDispatchScope.launch {
        itemsToAdd.chunked(30).forEachIndexed { index, batch ->
            if (index > 0) {
                delay(40L)
            }
            batch.forEach { item ->
                val downloadRequest =
                    DownloadRequest
                        .Builder(item.id, item.id.toUri())
                        .setCustomCacheKey(item.id)
                        .setData(item.title.toByteArray())
                        .build()
                DownloadService.sendAddDownload(
                    appContext,
                    ExoDownloadService::class.java,
                    downloadRequest,
                    false,
                )
            }
        }
    }
}

fun sendRemoveDownloads(
    context: Context,
    songIds: List<String>,
) {
    val idsToRemove = songIds.distinct()
    if (idsToRemove.isEmpty()) return

    val appContext = context.applicationContext
    downloadDispatchScope.launch {
        idsToRemove.chunked(30).forEachIndexed { index, batch ->
            if (index > 0) {
                delay(20L)
            }
            batch.forEach { songId ->
                DownloadService.sendRemoveDownload(
                    appContext,
                    ExoDownloadService::class.java,
                    songId,
                    false,
                )
            }
        }
    }
}

fun sendPauseDownloads(
    context: Context,
    songIds: List<String>,
) {
    songIds.distinct().forEach { songId ->
        DownloadService.sendSetStopReason(
            context,
            ExoDownloadService::class.java,
            songId,
            COLLECTION_PAUSE_STOP_REASON,
            false,
        )
    }
}

fun sendResumeDownloads(
    context: Context,
    songIds: List<String>,
    downloads: Map<String, Download>,
) {
    songIds.distinct().forEach { songId ->
        val download = downloads[songId]
        when (download?.state) {
            Download.STATE_FAILED -> {
                SpotifyPlaceholders.clearUnmatched(songId)
                DownloadService.sendAddDownload(
                    context,
                    ExoDownloadService::class.java,
                    download.request,
                    false,
                )
            }

            Download.STATE_STOPPED,
            null,
            ->
                DownloadService.sendSetStopReason(
                    context,
                    ExoDownloadService::class.java,
                    songId,
                    DOWNLOAD_STOP_REASON_NONE,
                    false,
                )

            else -> Unit
        }
    }
}

fun activeDownloadIds(
    songIds: List<String>,
    downloads: Map<String, Download>,
): List<String> =
    songIds.distinct().filter { songId ->
        when (downloads[songId]?.state) {
            Download.STATE_QUEUED,
            Download.STATE_DOWNLOADING,
            Download.STATE_RESTARTING,
            -> true

            Download.STATE_STOPPED -> downloads[songId]?.stopReason != DOWNLOAD_STOP_REASON_NONE

            else -> false
        }
    }

fun hasActiveDownloads(
    songIds: List<String>,
    downloads: Map<String, Download>,
): Boolean = activeDownloadIds(songIds, downloads).isNotEmpty()

private fun Int?.shouldRequestDownload(): Boolean =
    when (this) {
        Download.STATE_COMPLETED,
        Download.STATE_QUEUED,
        Download.STATE_DOWNLOADING,
        Download.STATE_RESTARTING,
        -> false

        else -> true
    }

private const val DOWNLOAD_STOP_REASON_NONE = 0
private const val COLLECTION_PAUSE_STOP_REASON = 1
