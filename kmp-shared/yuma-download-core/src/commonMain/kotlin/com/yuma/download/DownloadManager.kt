package com.yuma.download

import com.yuma.domain.model.*
import com.yuma.domain.repository.*
import com.yuma.tidal.download.TidalDownloader
import com.yuma.flac.FlacTagger
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import java.util.concurrent.ConcurrentHashMap

/**
 * Download Manager - Core download queue management
 * Handles queue, progress tracking, retry logic, pause/resume/cancel
 */
class DownloadManager(
    private val tidalDownloader: TidalDownloader,
    private val flacTagger: FlacTagger,
    private val downloadRepository: DownloadRepository,
    private val settingsRepository: SettingsRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val maxConcurrentDownloads: Int = 3,
) {

    private val activeDownloads = mutableMapOf<String, DownloadJob>()
    private val downloadSemaphore = Semaphore(maxConcurrentDownloads)
    private val _queueState = MutableStateFlow<Map<String, DownloadTask>>(emptyMap())
    val queueState: StateFlow<Map<String, DownloadTask>> = _queueState

    init {
        loadQueue()
    }

    private fun loadQueue() {
        CoroutineScope(dispatcher).launch {
            val result = downloadRepository.getDownloadQueue()
            if (result.isSuccess) {
                val queue = result.getOrNull()!!.associateBy { it.id }
                _queueState.value = queue
                // Auto-resume pending downloads
                for (task in queue.values.filter { it.status == DownloadStatus.PENDING || it.status == DownloadStatus.DOWNLOADING }) {
                    if (task.status == DownloadStatus.DOWNLOADING) {
                        // Was downloading when app closed - mark as paused for resume
                        downloadRepository.pauseDownload(task.id)
                        val updated = task.copyWithStatus(DownloadStatus.PAUSED)
                        downloadRepository.addDownload(updated)
                        _queueState.value = _queueState.value + (task.id to updated)
                    } else {
                        startDownload(updated)
                    }
                }
            }
        }
    }

    suspend fun addToQueue(task: DownloadTask): Result<Unit> {
        return downloadRepository.addDownload(task).onSuccess {
            _queueState.value = _queueState.value + (task.id to task)
            if (task.status == DownloadStatus.PENDING) {
                startDownload(task)
            }
        }
    }

    suspend fun addMultipleToQueue(tasks: List<DownloadTask>): Result<Unit> {
        var successCount = 0
        for (task in tasks) {
            addToQueue(task).onSuccess { successCount++ }
        }
        return if (successCount == tasks.size) Result.success(Unit) else Result.failure(Exception("Some downloads failed to queue"))
    }

    private fun startDownload(task: DownloadTask) {
        if (activeDownloads.containsKey(task.id)) return

        CoroutineScope(dispatcher).launch {
            val job = DownloadJob(task.id) { status, progress, downloaded, total ->
                updateProgress(task.id, status, progress, downloaded, total)
            }

            activeDownloads[task.id] = job
            downloadSemaphore.withPermit {
                job.start()
            }
            activeDownloads.remove(task.id)
        }
    }

    private inner class DownloadJob(
        val taskId: String,
        val onProgress: (DownloadStatus, Float, Long, Long) -> Unit
    ) {
        private var _isCancelled = false
        private var currentTask: DownloadTask? = null

        fun start() {
            val task = _queueState.value[taskId] ?: return
            currentTask = task

            val updated = task.copyWithStatus(DownloadStatus.DOWNLOADING).copy(startedAt = Clock.System.now().toEpochMilliseconds())
            downloadRepository.addDownload(updated)
            _queueState.value = _queueState.value + (taskId to updated)
            onProgress(DownloadStatus.DOWNLOADING, 0f, 0, task.totalBytes)

            val tidalToken = getTidalToken() ?: return fail("No TIDAL token")
            val hiresToken = getHiresToken()
            val outputFolder = getOutputFolder()

            val result = tidalDownloader.downloadTrack(
                updated,
                tidalToken,
                hiresToken,
                "BR",
                outputFolder,
                { status, progress, downloaded, total ->
                    onProgress(status, progress, downloaded, total)
                }
            )

            if (_isCancelled) {
                handleCancellation(taskId)
                return
            }

            result.onSuccess { downloadResult ->
                handleSuccess(taskId, downloadResult)
            }.onFailure { error ->
                handleFailure(taskId, error)
            }
        }

        fun cancel() {
            _isCancelled = true
        }
    }

    private fun updateProgress(taskId: String, status: DownloadStatus, progress: Float, downloaded: Long, total: Long) {
        val task = _queueState.value[taskId] ?: return
        val updated = task.copyWithProgress(progress, downloaded).copyWithStatus(status)
        downloadRepository.addDownload(updated)
        _queueState.value = _queueState.value + (taskId to updated)
    }

    private fun handleSuccess(taskId: String, result: com.yuma.tidal.download.TidalDownloader.DownloadResult) {
        val task = _queueState.value[taskId] ?: return
        val updated = task
            .copyWithStatus(DownloadStatus.COMPLETED)
            .copy(progress = 1f, downloadedBytes = result.audioData.size.toLong(), totalBytes = result.audioData.size.toLong(), completedAt = Clock.System.now().toEpochMilliseconds())
            .copy(track = task.track.copyWithLocalPath(result.savedPath ?: "").copyWithQuality(AudioQuality.valueOf(result.quality)))

        downloadRepository.addDownload(updated)
        _queueState.value = _queueState.value + (taskId to updated)

        // Update track in library
        updateTrackInLibrary(updated.track)
    }

    private fun handleFailure(taskId: String, error: Throwable) {
        val task = _queueState.value[taskId] ?: return

        if (task.retryCount < task.maxRetries) {
            // Retry with exponential backoff
            val delay = (2.0 * Math.pow(2.0, task.retryCount.toDouble())).toLong() * 1000
            CoroutineScope(dispatcher).launch {
                delay(delay)
                if (!_isCancelled) {
                    val retried = task.copy(retryCount = task.retryCount + 1, status = DownloadStatus.PENDING, errorMessage = error.message)
                    downloadRepository.addDownload(retried)
                    _queueState.value = _queueState.value + (taskId to retried)
                    startDownload(retried)
                }
            }
        } else {
            val failed = task.copyWithStatus(DownloadStatus.FAILED).copy(errorMessage = error.message)
            downloadRepository.addDownload(failed)
            _queueState.value = _queueState.value + (taskId to failed)
        }
    }

    private fun handleCancellation(taskId: String) {
        val task = _queueState.value[taskId] ?: return
        val cancelled = task.copyWithStatus(DownloadStatus.CANCELLED)
        downloadRepository.addDownload(cancelled)
        _queueState.value = _queueState.value + (taskId to cancelled)
    }

    suspend fun pauseDownload(id: String): Result<Unit> {
        val job = activeDownloads[id]?.cancel()
        val task = _queueState.value[id] ?: return Result.failure(Exception("Task not found"))
        val paused = task.copyWithStatus(DownloadStatus.PAUSED)
        downloadRepository.addDownload(paused)
        _queueState.value = _queueState.value + (id to paused)
        return downloadRepository.pauseDownload(listOf(id))
    }

    suspend fun resumeDownload(id: String): Result<Unit> {
        val task = _queueState.value[id] ?: return Result.failure(Exception("Task not found"))
        if (task.status !in setOf(DownloadStatus.PAUSED, DownloadStatus.FAILED)) {
            return Result.failure(Exception("Task cannot be resumed"))
        }
        val resumed = task.copyWithStatus(DownloadStatus.PENDING).copy(retryCount = 0, errorMessage = null)
        downloadRepository.addDownload(resumed)
        _queueState.value = _queueState.value + (id to resumed)
        startDownload(resumed)
        return Result.success(Unit)
    }

    suspend fun cancelDownload(id: String): Result<Unit> {
        activeDownloads[id]?.cancel()
        val task = _queueState.value[id] ?: return Result.failure(Exception("Task not found"))
        val cancelled = task.copyWithStatus(DownloadStatus.CANCELLED)
        downloadRepository.addDownload(cancelled)
        _queueState.value = _queueState.value - id
        return downloadRepository.cancelDownload(listOf(id))
    }

    suspend fun retryDownload(id: String): Result<Unit> {
        val task = _queueState.value[id] ?: return Result.failure(Exception("Task not found"))
        if (task.status != DownloadStatus.FAILED) {
            return Result.failure(Exception("Only failed tasks can be retried"))
        }
        val retried = task.copyWithStatus(DownloadStatus.PENDING).copy(retryCount = 0, errorMessage = null)
        downloadRepository.addDownload(retried)
        _queueState.value = _queueState.value + (id to retried)
        startDownload(retried)
        return Result.success(Unit)
    }

    suspend fun clearCompleted(): Result<Int> {
        val completed = _queueState.value.values.filter { it.status == DownloadStatus.COMPLETED }.map { it.id }
        for (id in completed) {
            _queueState.value = _queueState.value - id
        }
        return downloadRepository.clearCompleted()
    }

    suspend fun clearFailed(): Result<Int> {
        val failed = _queueState.value.values.filter { it.status == DownloadStatus.FAILED }.map { it.id }
        for (id in failed) {
            _queueState.value = _queueState.value - id
        }
        return downloadRepository.clearFailed()
    }

    private fun getTidalToken(): String? = runBlocking { settingsRepository.getString("tidal_access_token", "").getOrNull() }?.takeIf { it.isNotBlank() }

    private fun getHiresToken(): String? = runBlocking { settingsRepository.getString("tidal_hires_token", "").getOrNull() }?.takeIf { it.isNotBlank() }

    private fun getOutputFolder(): String? = runBlocking { settingsRepository.getString("download_output_folder", "").getOrNull() }?.takeIf { it.isNotBlank() }

    private suspend fun updateTrackInLibrary(track: Track) {
        // Update in track repository
    }

    fun observeQueue(): StateFlow<List<DownloadTask>> = _queueState.map { it.values.toList() }.distinctUntilChanged()

    fun getTask(id: String): DownloadTask? = _queueState.value[id]

    fun getActiveCount(): Int = activeDownloads.size

    fun getQueueStats(): QueueStats {
        val tasks = _queueState.value.values
        return QueueStats(
            total = tasks.size,
            pending = tasks.count { it.status == DownloadStatus.PENDING },
            downloading = tasks.count { it.status == DownloadStatus.DOWNLOADING },
            paused = tasks.count { it.status == DownloadStatus.PAUSED },
            completed = tasks.count { it.status == DownloadStatus.COMPLETED },
            failed = tasks.count { it.status == DownloadStatus.FAILED },
            totalBytes = tasks.sumOf { it.totalBytes },
            downloadedBytes = tasks.sumOf { it.downloadedBytes },
        )
    }

    data class QueueStats(
        val total: Int,
        val pending: Int,
        val downloading: Int,
        val paused: Int,
        val completed: Int,
        val failed: Int,
        val totalBytes: Long,
        val downloadedBytes: Long,
    ) {
        val overallProgress: Float
            get() = if (totalBytes > 0) downloadedBytes.toFloat() / totalBytes else 0f
    }
}