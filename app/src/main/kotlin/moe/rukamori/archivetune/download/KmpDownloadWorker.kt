package moe.rukamori.archivetune.download

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.yuma.domain.repository.DownloadManager
import com.yuma.domain.repository.DownloadRepository
import com.yuma.domain.repository.DownloadStatus
import com.yuma.domain.repository.DownloadTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.kmp.KmpModule
import moe.rukamori.archivetune.utils.showToast

/**
 * WorkManager worker for background downloads using KMP DownloadManager
 */
class KmpDownloadWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    private val kmp = KmpModule.getInstance(moe.rukamori.archivetune.App.instance!!)
    private val downloadManager = kmp.downloadManager

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val taskId = inputData.getString("task_id") ?: return@withContext Result.failure()
        val taskResult = downloadManager.getTask(taskId)

        taskResult?.let { task ->
            if (task.status in setOf(DownloadStatus.PENDING, DownloadStatus.DOWNLOADING)) {
                // Resume download
                downloadManager.resumeDownload(taskId)
                return@withContext Result.success()
            }
        }

        Result.failure()
    }

    companion object {
        const val TASK_ID_KEY = "task_id"
    }
}

/**
 * Periodic worker to check and retry failed downloads
 */
class DownloadRetryWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    private val kmp = KmpModule.getInstance(moe.rukamori.archivetune.App.instance!!)
    private val downloadManager = kmp.downloadManager

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val tasks = downloadManager.observeQueue().first()
        val failedTasks = tasks.filter { it.status == DownloadStatus.FAILED && it.retryCount < it.maxRetries }

        if (failedTasks.isNotEmpty()) {
            failedTasks.forEach { task ->
                downloadManager.retryDownload(task.id)
            }
            return@withContext Result.success()
        }

        Result.success()
    }
}

/**
 * Worker to sync download queue state on app start
 */
class DownloadQueueSyncWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    private val kmp = KmpModule.getInstance(moe.rukamori.archivetune.App.instance!!)
    private val downloadManager = kmp.downloadManager

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        // The DownloadManager constructor already loads the queue
        // This worker just ensures it runs on app start
        Result.success()
    }
}