package moe.rukamori.archivetune.ui.screens.converter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yuma.download.PlaylistConverter
import com.yuma.domain.model.AudioQuality
import com.yuma.domain.repository.DownloadTask
import com.yuma.network.spotify.SpotifyApi
import com.yuma.network.spotify.SpotifyApi.SpotifyFormattedTrack
import com.yuma.tidal.matching.TidalTrackMatcher
import com.yuma.tidal.download.TidalDownloader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.kmp.KmpModule
import moe.rukamori.archivetune.ui.theme.YumaColors
import moe.rukamori.archivetune.utils.showToast

@Composable
fun ConverterScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel = viewModel<ConverterViewModel>()

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        TopAppBar(
            title = { Text("Conversor Spotify → TIDAL", fontSize = 20.sp) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(painterResource("ic_arrow_back.xml"), contentDescription = "Back") } },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = YumaColors.surfaceContainerHigh,
                titleContentColor = YumaColors.onSurface
            )
        )

        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Input Section
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = YumaColors.surfaceContainerHigh)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Importar Playlist do Spotify", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = YumaColors.onSurface)
                        Text("Cole o link da playlist, álbum ou faixa do Spotify", fontSize = 12.sp, color = YumaColors.onSurfaceVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextField(
                                value = uiState.inputUrl,
                                onValueChange = { viewModel.onUrlChange(it) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                placeholder = { Text("https://open.spotify.com/playlist/...", color = YumaColors.onSurfaceVariant.copy(alpha = 0.6f)) },
                                singleLine = true,
                                colors = TextFieldDefaults.textFieldColors(
                                    containerColor = YumaColors.surfaceContainer,
                                    focusedContainerColor = YumaColors.surfaceContainerHighest
                                )
                            )
                            IconButton(onClick = { pasteFromClipboard(context, viewModel) }) {
                                Icon(painterResource("ic_content_paste.xml"), contentDescription = "Colar")
                            }
                        }

                        Button(
                            onClick = { viewModel.resolvePlaylist() },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = uiState.inputUrl.isNotBlank() && uiState.status == ConverterStatus.IDLE
                        ) {
                            if (uiState.status == ConverterStatus.RESOLVING) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 3.dp)
                                spacer(8.dp)
                                Text("Resolvendo...", fontSize = 14.sp)
                            } else {
                                Text("Resolver Playlist", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }

                // Resolved Playlist Info
                if (uiState.resolvedPlaylist != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = YumaColors.surfaceContainerHigh)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(uiState.resolvedPlaylist!!.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = YumaColors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${uiState.resolvedPlaylist!!.tracks.size} faixas • ISRC: ${uiState.resolvedPlaylist!!.isrcMatchRate}%", fontSize = 12.sp, color = YumaColors.onSurfaceVariant)
                                }
                            }

                            // Quality Selection
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Qualidade:", fontSize = 14.sp, color = YumaColors.onSurface)
                                AudioQuality.values().forEach { quality ->
                                    val selected = uiState.selectedQuality == quality
                                    Button(
                                        onClick = { viewModel.onQualityChange(quality) },
                                        modifier = Modifier.weight(1f),
                                        colors = if (selected) CardDefaults.cardColors(
                                            containerColor = YumaColors.primaryContainer,
                                            contentColor = YumaColors.onPrimaryContainer
                                        ) else CardDefaults.cardColors(
                                            containerColor = YumaColors.surfaceContainer,
                                            contentColor = YumaColors.onSurfaceVariant
                                        ),
                                        shape = RoundedCornerShape(20.dp)
                                    ) {
                                        Text(quality.displayName, fontSize = 12.sp)
                                    }
                                }
                            }

                            // Options
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                androidx.compose.material3.Checkbox(
                                    checked = uiState.allowDowngrade,
                                    onCheckedChange = { viewModel.onAllowDowngradeChange(it) },
                                    colors = androidx.compose.material3.CheckboxDefaults.colors(
                                        checkedColor = YumaColors.primary,
                                        uncheckedColor = YumaColors.onSurfaceVariant
                                    )
                                )
                                Text("Permitir fallback (SoundCloud) se não achar no TIDAL", fontSize = 12.sp, color = YumaColors.onSurfaceVariant)
                            }

                            Button(
                                onClick = { viewModel.startConversion() },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = uiState.status == ConverterStatus.RESOLVED
                            ) {
                                Text("Iniciar Conversão", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }

                // Conversion Progress
                if (uiState.status in setOf(
                    ConverterStatus.MATCHING,
                    ConverterStatus.DOWNLOADING,
                    ConverterStatus.COMPLETED,
                    ConverterStatus.FAILED
                )) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = YumaColors.surfaceContainerHigh)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // Progress Header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Progresso da Conversão", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = YumaColors.onSurface)
                                if (uiState.conversionProgress != null) {
                                    Text(
                                        "${uiState.conversionProgress!!.processedTracks}/${uiState.conversionProgress!!.totalTracks} (${(uiState.conversionProgress!!.overallProgress * 100).toInt()}%)",
                                        fontSize = 14.sp,
                                        color = YumaColors.primary
                                    )
                                }
                            }

                            // Overall Progress Bar
                            if (uiState.conversionProgress != null) {
                                LinearProgressIndicator(
                                    progress = uiState.conversionProgress!!.overallProgress,
                                    modifier = Modifier.fillMaxWidth(),
                                    color = YumaColors.primary,
                                    trackColor = YumaColors.surfaceContainer
                                )
                            }

                            // Stats Grid
                            if (uiState.conversionProgress != null) {
                                val p = uiState.conversionProgress!!
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StatCard("Correspondidas", "${p.matchedTracks}", YumaColors.tertiaryContainer, YumaColors.onTertiaryContainer)
                                    StatCard("Baixadas", "${p.downloadedTracks}", YumaColors.primaryContainer, YumaColors.onPrimaryContainer)
                                    StatCard("Falharam", "${p.failedTracks}", YumaColors.errorContainer, YumaColors.onErrorContainer)
                                    StatCard("Taxa Match", "${(p.matchRate * 100).toInt()}%", YumaColors.secondaryContainer, YumaColors.onSecondaryContainer)
                                }
                            }

                            // Current Track
                            if (uiState.conversionProgress?.currentTrack != null) {
                                Text(
                                    "Processando: ${uiState.conversionProgress!!.currentTrack}",
                                    fontSize = 12.sp,
                                    color = YumaColors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            // Track List with Status
                            if (uiState.trackResults.isNotEmpty()) {
                                Divider(color = YumaColors.outlineVariant)
                                Text("Faixas", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = YumaColors.onSurface)

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    uiState.trackResults.forEach { result ->
                                        TrackResultRow(result = result)
                                    }
                                }
                            }

                            // Completion Actions
                            when (uiState.status) {
                                ConverterStatus.COMPLETED -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { viewModel.openOutputFolder() },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Abrir Pasta", fontSize = 14.sp)
                                        }
                                        Button(
                                            onClick = { viewModel.shareResult() },
                                            modifier = Modifier.weight(1f),
                                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                                containerColor = YumaColors.primaryContainer,
                                                contentColor = YumaColors.onPrimaryContainer
                                            )
                                        ) {
                                            Text("Compartilhar", fontSize = 14.sp)
                                        }
                                    }
                                }
                                ConverterStatus.FAILED -> {
                                    Text(
                                        "Erro: ${uiState.errorMessage ?: "Conversão falhou"}",
                                        fontSize = 12.sp,
                                        color = YumaColors.error,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = { viewModel.retry() },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Tentar Novamente", fontSize = 14.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                // History
                if (uiState.history.isNotEmpty() && uiState.status == ConverterStatus.IDLE) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = YumaColors.surfaceContainerHigh)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Histórico de Conversões", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = YumaColors.onSurface)
                            uiState.history.forEach { h ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(h.playlistTitle, fontSize = 14.sp, color = YumaColors.onSurface)
                                        Text("${h.totalTracks} faixas • ${(h.matchRate * 100).toInt()}% match • ${(h.downloadRate * 100).toInt()}% downloaded", fontSize = 11.sp, color = YumaColors.onSurfaceVariant)
                                    }
                                }
                                Divider(color = YumaColors.outlineVariant)
                            }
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
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = textColor)
            Text(label, fontSize = 10.sp, color = textColor.copy(alpha = 0.8f))
        }
    }
}

@Composable
fun TrackResultRow(result: ConverterViewModel.TrackResultUi) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = when (result.status) {
            ConverterViewModel.TrackStatus.DOWNLOADED -> YumaColors.primaryContainer.copy(alpha = 0.3f)
            ConverterViewModel.TrackStatus.FAILED -> YumaColors.errorContainer.copy(alpha = 0.3f)
            ConverterViewModel.TrackStatus.MATCHED, ConverterViewModel.TrackStatus.DOWNLOADING -> YumaColors.secondaryContainer.copy(alpha = 0.3f)
            else -> YumaColors.surfaceContainer
        })
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Status Icon
            Box(
                modifier = Modifier.size(32.dp),
                contentAlignment = Alignment.Center
            ) {
                when (result.status) {
                    ConverterViewModel.TrackStatus.PENDING -> CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    ConverterViewModel.TrackStatus.MATCHING -> CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    ConverterViewModel.TrackStatus.MATCHED -> Icon(painterResource("ic_check_circle.xml"), contentDescription = "Matched", tint = YumaColors.primary)
                    ConverterViewModel.TrackStatus.DOWNLOADING -> CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    ConverterViewModel.TrackStatus.DOWNLOADED -> Icon(painterResource("ic_download_done.xml"), contentDescription = "Downloaded", tint = YumaColors.primary)
                    ConverterViewModel.TrackStatus.FAILED -> Icon(painterResource("ic_error.xml"), contentDescription = "Failed", tint = YumaColors.error)
                    ConverterViewModel.TrackStatus.SKIPPED -> Icon(painterResource("ic_skip_next.xml"), contentDescription = "Skipped", tint = YumaColors.onSurfaceVariant)
                }
            }

            // Track Info
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                Text(result.spotifyTitle, fontSize = 13.sp, color = YumaColors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(result.spotifyArtist, fontSize = 11.sp, color = YumaColors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            // Match Info
            if (result.tidalMatch != null) {
                Text(
                    "${(result.tidalMatch!!.confidence * 100).toInt()}% • ${result.tidalMatch!!.quality.displayName}",
                    fontSize = 11.sp,
                    color = YumaColors.onSurfaceVariant
                )
            }
        }
    }
}

private fun pasteFromClipboard(context: Context, viewModel: ConverterViewModel) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val text = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
    if (text.isNotBlank()) {
        viewModel.onUrlChange(text)
    }
}