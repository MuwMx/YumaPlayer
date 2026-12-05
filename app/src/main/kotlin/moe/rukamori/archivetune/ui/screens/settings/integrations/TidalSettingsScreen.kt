package moe.rukamori.archivetune.ui.screens.settings.integrations

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import com.yuma.domain.repository.SecureStorageRepository
import com.yuma.domain.repository.TidalAuthTokens
import com.yuma.network.tidal.TidalApi
import com.yuma.network.tidal.TidalProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.kmp.KmpModule
import moe.rukamori.archivetune.ui.theme.YumaColors
import moe.rukamori.archivetune.utils.showToast

@Composable
fun TidalSettingsScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel = viewModel<TidalSettingsViewModel>()

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        TopAppBar(
            title = { Text("TIDAL", fontSize = 20.sp) },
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
                // Connection Status
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (uiState.isConnected) YumaColors.tertiaryContainer else YumaColors.surfaceContainerHigh
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    if (uiState.isConnected) "TIDAL Conectado" else "TIDAL Desconectado",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (uiState.isConnected) YumaColors.onTertiaryContainer else YumaColors.onSurface
                                )
                                if (uiState.isConnected) {
                                    Text(
                                        "Conta: ${uiState.username ?: "Desconhecido"} • ${uiState.countryCode ?: "BR"}",
                                        fontSize = 12.sp,
                                        color = if (uiState.isConnected) YumaColors.onTertiaryContainer.copy(alpha = 0.8f) else YumaColors.onSurfaceVariant
                                    )
                                }
                            }

                            if (uiState.isConnected) {
                                Button(
                                    onClick = { viewModel.disconnect() },
                                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                        containerColor = YumaColors.errorContainer,
                                        contentColor = YumaColors.onErrorContainer
                                    )
                                ) {
                                    Text("Desconectar", fontSize = 14.sp)
                                }
                            } else if (uiState.isConnecting) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 3.dp)
                            } else {
                                Button(
                                    onClick = { viewModel.connect() },
                                    enabled = !uiState.isConnecting,
                                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                        containerColor = YumaColors.primaryContainer,
                                        contentColor = YumaColors.onPrimaryContainer
                                    )
                                ) {
                                    Text("Conectar TIDAL", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }

                        if (uiState.isConnected && uiState.tokens != null) {
                            Divider(color = YumaColors.outlineVariant)

                            // Token Status
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                TokenStatusRow(
                                    label = "Token Principal (Lossless 16-bit)",
                                    isValid = !uiState.tokens!!.isExpired,
                                    expiresAt = uiState.tokens!!.expiresAt
                                )
                                if (uiState.tokens!!.hiresAccessToken != null) {
                                    TokenStatusRow(
                                        label = "Token Hi-Res (24-bit)",
                                        isValid = !uiState.tokens!!.isHiresExpired,
                                        expiresAt = uiState.tokens!!.hiresExpiresAt
                                    )
                                }
                            }
                        }

                        // Device Auth Flow (when connecting)
                        if (uiState.isConnecting && uiState.pendingDeviceAuth != null) {
                            Divider(color = YumaColors.outlineVariant)
                            DeviceAuthFlowCard(deviceAuth = uiState.pendingDeviceAuth!!, onCancel = { viewModel.cancelAuth() })
                        }
                    }
                }

                // Quality Settings
                if (uiState.isConnected) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = YumaColors.surfaceContainerHigh)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Qualidade de Download", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = YumaColors.onSurface)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                com.yuma.domain.model.AudioQuality.values().filter { it.ordinal >= com.yuma.domain.model.AudioQuality.LOSSLESS.ordinal }.forEach { quality ->
                                    val selected = uiState.selectedQuality == quality
                                    Button(
                                        onClick = { viewModel.setQuality(quality) },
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
                        }
                    }
                }

                // Output Folder
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = YumaColors.surfaceContainerHigh)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Pasta de Downloads", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = YumaColors.onSurface)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                uiState.outputFolder ?: "Padrão (Música/YumaPlayer)",
                                fontSize = 14.sp,
                                color = YumaColors.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Button(onClick = { viewModel.pickFolder() }) {
                                Text("Alterar", fontSize = 14.sp)
                            }
                        }
                    }
                }

                // Advanced
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = YumaColors.surfaceContainerHigh)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Avançado", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = YumaColors.onSurface)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Permitir fallback (SoundCloud)", fontSize = 14.sp, color = YumaColors.onSurface)
                            androidx.compose.material3.Switch(
                                checked = uiState.allowDowngrade,
                                onCheckedChange = { viewModel.setAllowDowngrade(it) },
                                colors = androidx.compose.material3.SwitchDefaults.colors(
                                    checkedThumbColor = YumaColors.primary,
                                    checkedTrackColor = YumaColors.primaryContainer
                                )
                            )
                        }

                        Divider(color = YumaColors.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Download concorrente", fontSize = 14.sp, color = YumaColors.onSurface)
                            androidx.compose.material3.Text(
                                text = "${uiState.maxConcurrentDownloads}",
                                fontSize = 14.sp,
                                color = YumaColors.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(onClick = { viewModel.setMaxConcurrent(max(1, uiState.maxConcurrentDownloads - 1)) }) {
                                    Icon(painterResource("ic_remove.xml"), contentDescription = "Diminuir")
                                }
                                IconButton(onClick = { viewModel.setMaxConcurrent(min(5, uiState.maxConcurrentDownloads + 1)) }) {
                                    Icon(painterResource("ic_add.xml"), contentDescription = "Aumentar")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TokenStatusRow(label: String, isValid: Boolean, expiresAt: Long) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp, color = YumaColors.onSurface)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier.size(8.dp),
                contentAlignment = Alignment.Center
            )
                .background(
                    color = if (isValid) YumaColors.tertiary else YumaColors.error,
                    shape = RoundedCornerShape(4.dp)
                )
            Text(
                if (isValid) "Válido até ${formatExpiry(expiresAt)}" else "Expirado",
                fontSize = 11.sp,
                color = if (isValid) YumaColors.onSurfaceVariant else YumaColors.error
            )
        }
    }
}

@Composable
fun DeviceAuthFlowCard(deviceAuth: com.yuma.network.tidal.TidalApi.DeviceAuthResponse, onCancel: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Autenticação TIDAL", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = YumaColors.onSurface)
        Text("Acesse o link abaixo e insira o código de 5 letras", fontSize = 14.sp, color = YumaColors.onSurfaceVariant, textAlign = TextAlign.Center)

        // QR Code
        Box(
            modifier = Modifier.size(200.dp),
            contentAlignment = Alignment.Center
        ) {
            val qrBitmap = remember(deviceAuth.verificationUrlComplete) {
                generateQRCode(deviceAuth.verificationUrlComplete)
            }
            qrBitmap?.let { bitmap ->
                androidx.compose.ui.graphics.ImageBitmap.imageResource(bitmap.asImageBitmap())
            }
        }

        // User Code
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = YumaColors.primaryContainer)
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text("Código de Acesso", fontSize = 12.sp, color = YumaColors.onPrimaryContainer, fontWeight = FontWeight.Medium)
                Text(
                    deviceAuth.userCode.uppercase().chunked(1).joinToString(" "),
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold,
                    color = YumaColors.onPrimaryContainer,
                    letterSpacing = 8.sp
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = { copyToClipboard(deviceAuth.userCode) },
                modifier = Modifier.weight(1f)
            ) {
                Text("Copiar Código", fontSize = 16.sp)
            }
            Button(
                onClick = { openBrowser(deviceAuth.verificationUrl) },
                modifier = Modifier.weight(1f)
            ) {
                Text("Abrir link.tidal.com", fontSize = 16.sp)
            }
        }

        Button(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth(),
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                containerColor = YumaColors.errorContainer,
                contentColor = YumaColors.onErrorContainer
            )
        ) {
            Text("Cancelar", fontSize = 16.sp)
        }

        Text(
            "O código expira em ${deviceAuth.expiresIn / 60} minutos.\nAguarde a autorização no navegador...",
            fontSize = 12.sp,
            color = YumaColors.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun TokenStatusRow(label: String, isValid: Boolean, expiresAt: Long) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp, color = YumaColors.onSurface)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier.size(8.dp),
                contentAlignment = Alignment.Center
            )
                .background(
                    color = if (isValid) YumaColors.tertiary else YumaColors.error,
                    shape = RoundedCornerShape(4.dp)
                )
            Text(
                if (isValid) "Válido até ${formatExpiry(expiresAt)}" else "Expirado",
                fontSize = 11.sp,
                color = if (isValid) YumaColors.onSurfaceVariant else YumaColors.error
            )
        }
    }
}

@Composable
fun copyToClipboard(text: String) {
    val context = LocalContext.current
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("TIDAL Code", text)
    clipboard.primaryClip = clip
    context.showToast("Código copiado: $text")
}

@Composable
fun openBrowser(url: String) {
    val context = LocalContext.current
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

@Composable
fun generateQRCode(text: String): android.graphics.Bitmap? {
    val writer = MultiFormatWriter()
    val bitMatrix: BitMatrix
    try {
        bitMatrix = writer.encode(text, BarcodeFormat.QR_CODE, 200, 200)
    } catch (e: Exception) {
        return null
    }
    val width = bitMatrix.width
    val height = bitMatrix.height
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
    for (x in 0 until width) {
        for (y in 0 until height) {
            bitmap.setPixel(x, y, if (bitMatrix[x, y]) Color.BLACK else Color.WHITE)
        }
    }
    return bitmap
}

private fun formatExpiry(timestamp: Long): String {
    val diff = timestamp - System.currentTimeMillis()
    val days = diff / (1000L * 60 * 60 * 24)
    val hours = (diff % (1000L * 60 * 60 * 24)) / (1000L * 60 * 60)
    return if (days > 0) "${days}d ${hours}h" else "${hours}h"
}