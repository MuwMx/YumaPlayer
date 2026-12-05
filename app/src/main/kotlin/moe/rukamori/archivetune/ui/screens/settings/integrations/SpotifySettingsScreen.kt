package moe.rukamori.archivetune.ui.screens.settings.integrations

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yuma.domain.repository.SecureStorageRepository
import com.yuma.domain.repository.SpotifyAuthToken
import com.yuma.network.spotify.SpotifyApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.kmp.KmpModule
import moe.rukamori.archivetune.ui.theme.YumaColors
import moe.rukamori.archivetune.utils.showToast

@Composable
fun SpotifySettingsScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel = viewModel<SpotifySettingsViewModel>()

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var spDcInput by remember { mutableStateOf(uiState.spDcInput) }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        TopAppBar(
            title = { Text("Spotify", fontSize = 20.sp) },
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
                                    if (uiState.isConnected) "Spotify Conectado" else "Spotify Desconectado",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (uiState.isConnected) YumaColors.onTertiaryContainer else YumaColors.onSurface
                                )
                                if (uiState.isConnected) {
                                    Text(
                                        "Conta: ${uiState.displayName ?: "Desconhecido"} • ${uiState.tier ?: "Free"}",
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
                            } else {
                                Button(
                                    onClick = { viewModel.verifyCredential() },
                                    enabled = spDcInput.isNotBlank() && !uiState.isConnecting,
                                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                        containerColor = YumaColors.primaryContainer,
                                        contentColor = YumaColors.onPrimaryContainer
                                    )
                                ) {
                                    if (uiState.isConnecting) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 3.dp)
                                    } else {
                                        Text("Verificar e Conectar", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }

                        if (uiState.isConnected) {
                            Divider(color = YumaColors.outlineVariant)
                            TokenStatusRow(
                                label = "Access Token",
                                isValid = !uiState.token?.isExpired!!,
                                expiresAt = uiState.token?.expiresAt ?: 0
                            )
                        }
                    }
                }

                // Credential Input (when not connected)
                if (!uiState.isConnected) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = YumaColors.surfaceContainerHigh)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Credenciais do Spotify", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = YumaColors.onSurface)
                            Text(
                                "Cole o cookie sp_dc do open.spotify.com\n(Pressione F12 → Application → Cookies → sp_dc)",
                                fontSize = 12.sp,
                                color = YumaColors.onSurfaceVariant
                            )

                            TextField(
                                value = spDcInput,
                                onValueChange = { spDcInput = it; viewModel.onSpDcChange(it) },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("sp_dc=...", color = YumaColors.onSurfaceVariant.copy(alpha = 0.6f)) },
                                singleLine = true,
                                colors = TextFieldDefaults.textFieldColors(
                                    containerColor = YumaColors.surfaceContainer,
                                    focusedContainerColor = YumaColors.surfaceContainerHighest
                                )
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { pasteFromClipboard(context, viewModel) },
                                    modifier = Modifier.weight(1f),
                                    enabled = !uiState.isConnecting
                                ) {
                                    Text("Colar da Área de Transferência", fontSize = 14.sp)
                                }
                                Button(
                                    onClick = { viewModel.verifyCredential() },
                                    modifier = Modifier.weight(1f),
                                    enabled = spDcInput.isNotBlank() && !uiState.isConnecting,
                                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                        containerColor = YumaColors.primaryContainer,
                                        contentColor = YumaColors.onPrimaryContainer
                                    )
                                ) {
                                    if (uiState.isConnecting) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 3.dp)
                                    } else {
                                        Text("Verificar e Conectar", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }

                            if (uiState.errorMessage != null) {
                                Text(uiState.errorMessage!!, fontSize = 12.sp, color = YumaColors.error)
                            }
                        }
                    }
                }

                // Features
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = YumaColors.surfaceContainerHigh)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Funcionalidades", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = YumaColors.onSurface)

                        FeatureRow(
                            title = "Catálogo Spotify",
                            subtitle = "Navegar playlists, álbuns, Daily Mix, Discover Weekly",
                            enabled = true
                        )

                        FeatureRow(
                            title = "Importar Playlists",
                            subtitle = "Converter playlists do Spotify para TIDAL FLAC",
                            enabled = true,
                            actionText = "Abrir Conversor",
                            onActionClick = { /* navigate to converter */ }
                        )

                        FeatureRow(
                            title = "Sincronizar Biblioteca",
                            subtitle = "Músicas curtidas e playlists pessoais",
                            enabled = uiState.isConnected
                        )

                        Divider(color = YumaColors.outlineVariant)

                        Text("Modo de Autenticação", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = YumaColors.onSurface)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AuthModeButton(
                                label = "Cookie sp_dc",
                                description = "Manual - cole o cookie do navegador",
                                selected = uiState.authMode == AuthMode.SP_DC_COOKIE,
                                onClick = { viewModel.setAuthMode(AuthMode.SP_DC_COOKIE) }
                            )
                            AuthModeButton(
                                label = "Token Bearer",
                                description = "Token de acesso direto (expira rápido)",
                                selected = uiState.authMode == AuthMode.BEARER_TOKEN,
                                onClick = { viewModel.setAuthMode(AuthMode.BEARER_TOKEN) }
                            )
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
fun FeatureRow(
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, color = if (enabled) YumaColors.onSurface else YumaColors.onSurfaceVariant.copy(alpha = 0.5f))
            Text(subtitle, fontSize = 12.sp, color = YumaColors.onSurfaceVariant)
        }
        if (actionText != null && onActionClick != null) {
            Button(
                onClick = onActionClick,
                enabled = enabled,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = if (enabled) YumaColors.primaryContainer else YumaColors.surfaceContainer,
                    contentColor = if (enabled) YumaColors.onPrimaryContainer else YumaColors.onSurfaceVariant
                )
            ) {
                Text(actionText, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun AuthModeButton(label: String, description: String, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.weight(1f),
        colors = if (selected) CardDefaults.cardColors(
            containerColor = YumaColors.primaryContainer,
            contentColor = YumaColors.onPrimaryContainer
        ) else CardDefaults.cardColors(
            containerColor = YumaColors.surfaceContainer,
            contentColor = YumaColors.onSurfaceVariant
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(description, fontSize = 10.sp, color = if (selected) YumaColors.onPrimaryContainer.copy(alpha = 0.7f) else YumaColors.onSurfaceVariant)
        }
    }
}

private fun formatExpiry(timestamp: Long): String {
    val diff = timestamp - System.currentTimeMillis()
    val days = diff / (1000L * 60 * 60 * 24)
    val hours = (diff % (1000L * 60 * 60 * 24)) / (1000L * 60 * 60)
    return if (days > 0) "${days}d ${hours}h" else "${hours}h"
}

private fun pasteFromClipboard(context: Context, viewModel: SpotifySettingsViewModel) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    val text = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
    if (text.isNotBlank()) {
        viewModel.onSpDcChange(text)
    }
}