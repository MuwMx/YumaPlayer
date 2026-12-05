package moe.rukamori.archivetune.ui.screens.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yuma.domain.repository.DownloadManager
import com.yuma.domain.repository.DownloadRepository
import com.yuma.domain.repository.DownloadStatus
import com.yuma.domain.repository.DownloadTask
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.kmp.KmpModule

class DownloadsViewModel : ViewModel() {

    private val kmp = KmpModule.getInstance(moe.rukamori.archivetune.App.instance!!)
    private val downloadManager = kmp.downloadManager

    private val _filter = MutableStateFlow(DownloadFilter.ALL)
    val filter = _filter.asStateFlow()

    val uiState = combine(
        downloadManager.observeQueue(),
        filter
    ) { tasks, filter ->
        val filtered = when (filter) {
            DownloadFilter.ALL -> tasks
            DownloadFilter.DOWNLOADING -> tasks.filter { it.status in setOf(DownloadStatus.DOWNLOADING, DownloadStatus.PENDING) }
            DownloadFilter.PAUSED -> tasks.filter { it.status == DownloadStatus.PAUSED }
            DownloadFilter.COMPLETED -> tasks.filter { it.status == DownloadStatus.COMPLETED }
            DownloadFilter.FAILED -> tasks.filter { it.status == DownloadStatus.FAILED }
        }
        DownloadsUiState(
            filter = filter,
            filteredTasks = filtered,
            allTasks = tasks
        )
    }.distinctUntilChanged().asStateFlow()

    val stats = downloadManager.observeQueue().map { tasks ->
        DownloadStats(
            total = tasks.size,
            downloading = tasks.count { it.status in setOf(DownloadStatus.DOWNLOADING, DownloadStatus.PENDING) },
            paused = tasks.count { it.status == DownloadStatus.PAUSED },
            completed = tasks.count { it.status == DownloadStatus.COMPLETED },
            failed = tasks.count { it.status == DownloadStatus.FAILED },
            totalBytes = tasks.sumOf { it.totalBytes },
            downloadedBytes = tasks.sumOf { it.downloadedBytes },
        )
    }.distinctUntilChanged().asStateFlow()

    fun setFilter(newFilter: DownloadFilter) {
        _filter.value = newFilter
    }

    fun pauseDownload(id: String) {
        viewModelScope.launch {
            downloadManager.pauseDownload(id)
        }
    }

    fun resumeDownload(id: String) {
        viewModelScope.launch {
            downloadManager.resumeDownload(id)
        }
    }

    fun cancelDownload(id: String) {
        viewModelScope.launch {
            downloadManager.cancelDownload(id)
        }
    }

    fun retryDownload(id: String) {
        viewModelScope.launch {
            downloadManager.retryDownload(id)
        }
    }

    fun clearCompleted() {
        viewModelScope.launch {
            downloadManager.clearCompleted()
        }
    }

    fun clearFailed() {
        viewModelScope.launch {
            downloadManager.clearFailed()
        }
    }

    fun openFile(task: DownloadTask) {
        // TODO: Implement file opening
    }

    fun openFolder(task: DownloadTask) {
        // TODO: Implement folder opening
    }
}

data class DownloadsUiState(
    val filter: DownloadFilter = DownloadFilter.ALL,
    val filteredTasks: List<DownloadTask> = emptyList(),
    val allTasks: List<DownloadTask> = emptyList(),
)

enum class DownloadFilter(val label: String) {
    ALL("Todos"),
    DOWNLOADING("Baixando"),
    PAUSED("Pausados"),
    COMPLETED("Concluídos"),
    FAILED("Falharam"),
}

data class DownloadStats(
    val total: Int,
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