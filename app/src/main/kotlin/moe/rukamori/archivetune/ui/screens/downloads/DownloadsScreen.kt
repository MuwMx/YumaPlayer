package moe.rukamori.archivetune.ui.screens.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yuma.domain.repository.DownloadStatus
import com.yuma.domain.repository.DownloadTask
import com.yuma.download.DownloadManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.kmp.KmpModule
import moe.rukamori.archivetune.ui.theme.YumaColors

@Composable
fun DownloadsScreen(
    onBack: () -> Unit,
) {
    val viewModel = viewModel<DownloadsViewModel>()

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        TopAppBar(
            title = { Text("Gerenciador de Downloads", fontSize = 20.sp) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(painterResource("ic_arrow_back.xml"), contentDescription = "Back") } },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = YumaColors.surfaceContainerHigh,
                titleContentColor = YumaColors.onSurface
            ),
            actions = {
                IconButton(onClick = { viewModel.clearCompleted() }) {
                    Icon(painterResource("ic_clear_all.xml"), contentDescription = "Limpar concluídos")
                }
                IconButton(onClick = { viewModel.clearFailed() }) {
                    Icon(painterResource("ic_delete.xml"), contentDescription = "Limpar falhados")
                }
            }
        )

        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Stats Header
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = YumaColors.surfaceContainerHigh)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatCard("Total", "${stats.total}", YumaColors.primaryContainer, YumaColors.onPrimaryContainer)
                            StatCard("Baixando", "${stats.downloading}", YumaColors.secondaryContainer, YumaColors.onSecondaryContainer)
                            StatCard("Concluídos", "${stats.completed}", YumaColors.tertiaryContainer, YumaColors.onTertiaryContainer)
                            StatCard("Falharam", "${stats.failed}", YumaColors.errorContainer, YumaColors.onErrorContainer)
                        }

                        if (stats.totalBytes > 0) {
                            LinearProgressIndicator(
                                progress = stats.overallProgress,
                                modifier = Modifier.fillMaxWidth(),
                                color = YumaColors.primary,
                                trackColor = YumaColors.surfaceContainer
                            )
                            Text(
                                "Progresso total: ${(stats.overallProgress * 100).toInt()}% • ${formatBytes(stats.downloadedBytes)} / ${formatBytes(stats.totalBytes)}",
                                fontSize = 12.sp,
                                color = YumaColors.onSurfaceVariant
                            )
                        }
                    }
                }

                // Filter Tabs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterTab("Todos", isSelected = uiState.filter == DownloadFilter.ALL, onClick = { viewModel.setFilter(DownloadFilter.ALL) })
                    FilterTab("Baixando", isSelected = uiState.filter == DownloadFilter.DOWNLOADING, onClick = { viewModel.setFilter(DownloadFilter.DOWNLOADING) })
                    FilterTab("Pausados", isSelected = uiState.filter == DownloadFilter.PAUSED, onClick = { viewModel.setFilter(DownloadFilter.PAUSED) })
                    FilterTab("Concluídos", isSelected = uiState.filter == DownloadFilter.COMPLETED, onClick = { viewModel.setFilter(DownloadFilter.COMPLETED) })
                    FilterTab("Falharam", isSelected = uiState.filter == DownloadFilter.FAILED, onClick = { viewModel.setFilter(DownloadFilter.FAILED) })
                }

                // Download List
                if (uiState.filteredTasks.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(painterResource("ic_download.xml"), contentDescription = "Downloads", tint = YumaColors.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.size(64.dp))
                            Text("Nenhum download ${uiState.filter.label.toLowerCase()}", fontSize = 16.sp, color = YumaColors.onSurfaceVariant)
                            Text("Adicione faixas via TIDAL ou Conversor", fontSize = 12.sp, color = YumaColors.onSurfaceVariant.copy(alpha = 0.7f))
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.filteredTasks.forEach { task ->
                            DownloadTaskCard(
                                task = task,
                                onPause = { viewModel.pauseDownload(task.id) },
                                onResume = { viewModel.resumeDownload(task.id) },
                                onCancel = { viewModel.cancelDownload(task.id) },
                                onRetry = { viewModel.retryDownload(task.id) },
                                onOpenFile = { viewModel.openFile(task) },
                                onOpenFolder = { viewModel.openFolder(task) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StatCard(label: String, value: String, bgColor: Color, textColor: Color) {
    Card(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = bgColor)
    ) {
        Column(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = textColor)
            Text(label, fontSize = 10.sp, color = textColor.copy(alpha = 0.8f))
        }
    }
}

@Composable
fun FilterTab(label: String, isSelected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        colors = if (isSelected) CardDefaults.cardColors(
            containerColor = YumaColors.primaryContainer,
            contentColor = YumaColors.onPrimaryContainer
        ) else CardDefaults.cardColors(
            containerColor = YumaColors.surfaceContainer,
            contentColor = YumaColors.onSurfaceVariant
        ),
        shape = RoundedCornerShape(20.dp)
    ) {
        Text(label, fontSize = 12.sp, fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal)
    }
}

@Composable
fun DownloadTaskCard(
    task: DownloadTask,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onOpenFile: () -> Unit,
    onOpenFolder: () -> Unit,
) {
    val statusColor = when (task.status) {
        DownloadStatus.DOWNLOADING -> YumaColors.primary
        DownloadStatus.PAUSED -> YumaColors.warning
        DownloadStatus.COMPLETED -> YumaColors.tertiary
        DownloadStatus.FAILED -> YumaColors.error
        DownloadStatus.CANCELLED -> YumaColors.onSurfaceVariant.copy(alpha = 0.5f)
        else -> YumaColors.onSurfaceVariant
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (task.status == DownloadStatus.DOWNLOADING) YumaColors.primaryContainer.copy(alpha = 0.1f)
            else if (task.status == DownloadStatus.FAILED) YumaColors.errorContainer.copy(alpha = 0.1f)
            else YumaColors.surfaceContainerHigh
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(task.track.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = YumaColors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${task.track.artist} • ${task.track.album}", fontSize = 11.sp, color = YumaColors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                // Status Badge
                Box(
                    modifier = Modifier.padding(start = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        task.status.displayName,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = YumaColors.onSurface
                    )
                }
                    .background(
                        color = statusColor.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            }

            // Progress Bar
            if (task.status in setOf(DownloadStatus.DOWNLOADING, DownloadStatus.PAUSED)) {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = task.progress.coerceIn(0f, 1f),
                        modifier = Modifier.fillMaxWidth(),
                        color = statusColor,
                        trackColor = YumaColors.surfaceContainer
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "${(task.progress * 100).toInt()}% • ${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)}",
                            fontSize = 11.sp,
                            color = YumaColors.onSurfaceVariant
                        )
                        if (task.status == DownloadStatus.DOWNLOADING) {
                            Text(
                                formatSpeed(task.downloadSpeed),
                                fontSize = 11.sp,
                                color = YumaColors.primary
                            )
                        }
                    }
                }
            }

            // Actions
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (task.status) {
                    DownloadStatus.DOWNLOADING -> {
                        IconButton(onClick = onPause) {
                            Icon(painterResource("ic_pause.xml"), contentDescription = "Pausar")
                        }
                        IconButton(onClick = onCancel) {
                            Icon(painterResource("ic_cancel.xml"), contentDescription = "Cancelar", tint = YumaColors.error)
                        }
                    }
                    DownloadStatus.PAUSED -> {
                        IconButton(onClick = onResume) {
                            Icon(painterResource("ic_play_arrow.xml"), contentDescription = "Retomar", tint = YumaColors.primary)
                        }
                        IconButton(onClick = onCancel) {
                            Icon(painterResource("ic_cancel.xml"), contentDescription = "Cancelar", tint = YumaColors.error)
                        }
                    }
                    DownloadStatus.FAILED -> {
                        IconButton(onClick = onRetry) {
                            Icon(painterResource("ic_refresh.xml"), contentDescription = "Tentar novamente", tint = YumaColors.primary)
                        }
                        IconButton(onClick = onCancel) {
                            Icon(painterResource("ic_delete.xml"), contentDescription = "Remover", tint = YumaColors.error)
                        }
                    }
                    DownloadStatus.COMPLETED -> {
                        IconButton(onClick = onOpenFile) {
                            Icon(painterResource("ic_file_open.xml"), contentDescription = "Abrir arquivo")
                        }
                        IconButton(onClick = onOpenFolder) {
                            Icon(painterResource("ic_folder_open.xml"), contentDescription = "Abrir pasta")
                        }
                    }
                    DownloadStatus.CANCELLED -> {
                        IconButton(onClick = onRetry) {
                            Icon(painterResource("ic_refresh.xml"), contentDescription = "Baixar novamente", tint = YumaColors.primary)
                        }
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    return when {
        bytes >= 1024L * 1024 * 1024 -> String.format("%.1f GB", bytes / (1024.0 * 1024 * 1024))
        bytes >= 1024L * 1024 -> String.format("%.1f MB", bytes / (1024.0 * 1024))
        bytes >= 1024L -> String.format("%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}

private fun formatSpeed(bytesPerSecond: Long): String {
    return "${formatBytes(bytesPerSecond)}/s"
}

extension DownloadStatus {
    val displayName: String
        get() = when (this) {
            DownloadStatus.PENDING -> "Pendente"
            DownloadStatus.DOWNLOADING -> "Baixando"
            DownloadStatus.PAUSED -> "Pausado"
            DownloadStatus.COMPLETED -> "Concluído"
            DownloadStatus.FAILED -> "Falhou"
            DownloadStatus.CANCELLED -> "Cancelado"
        }
}