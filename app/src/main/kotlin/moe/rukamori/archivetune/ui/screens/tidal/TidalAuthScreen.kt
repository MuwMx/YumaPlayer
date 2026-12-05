package moe.rukamori.archivetune.ui.screens.tidal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yuma.domain.repository.TidalAuthTokens
import com.yuma.network.tidal.TidalApi
import com.yuma.network.tidal.TidalProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.kmp.KmpModule
import moe.rukamori.archivetune.ui.theme.YumaColors
import moe.rukamori.archivetune.utils.showToast

@Composable
fun TidalAuthScreen(
    onAuthSuccess: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel = viewModel<TidalAuthViewModel>()

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .widthIn(max = 480.dp),
            colors = CardDefaults.cardColors(
                containerColor = YumaColors.surfaceContainerHigh
            )
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Conectar TIDAL", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = YumaColors.onSurface)
                    Text("Login via código de 5 letras no link.tidal.com", fontSize = 14.sp, color = YumaColors.onSurfaceVariant)
                }

                when (uiState.status) {
                    TidalAuthStatus.IDLE -> {
                        IdleState(onStartAuth = { viewModel.startAuth() })
                    }
                    TidalAuthStatus.WAITING_FOR_CODE -> {
                        WaitingForCodeState(
                            deviceAuth = uiState.deviceAuth!!,
                            onCopyCode = { copyToClipboard(context, uiState.deviceAuth!!.userCode) },
                            onOpenLink = { openBrowser(context, uiState.deviceAuth!!.verificationUrl) },
                            onCancel = { viewModel.cancelAuth() },
                        )
                    }
                    TidalAuthStatus.COMPLETED -> {
                        CompletedState(onContinue = { onAuthSuccess() })
                    }
                    TidalAuthStatus.ERROR -> {
                        ErrorState(
                            message = uiState.errorMessage ?: "Erro desconhecido",
                            onRetry = { viewModel.startAuth() },
                            onBack = { viewModel.reset() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun IdleState(onStartAuth: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            "Você será redirecionado para link.tidal.com/XXXXX\nonde XXXXX é um código de 5 letras.",
            fontSize = 14.sp,
            color = YumaColors.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Button(
            onClick = onStartAuth,
            modifier = Modifier.fillMaxWidth().widthIn(max = 300.dp)
        ) {
            Text("Iniciar Login TIDAL", fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun WaitingForCodeState(
    deviceAuth: TidalApi.DeviceAuthResponse,
    onCopyCode: () -> Unit,
    onOpenLink: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Code display
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = YumaColors.primaryContainer)
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text("Seu Código", fontSize = 12.sp, color = YumaColors.onPrimaryContainer, fontWeight = FontWeight.Medium)
                Text(
                    deviceAuth.userCode.uppercase().chunked(1).joinToString(" "),
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold,
                    color = YumaColors.onPrimaryContainer,
                    letterSpacing = 8.sp
                )
            }
        }

        // Actions
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onCopyCode,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Copiar Código", fontSize = 16.sp)
            }
            Button(
                onClick = onOpenLink,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Abrir link.tidal.com", fontSize = 16.sp)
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
fun CompletedState(onContinue: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(64.dp),
            color = YumaColors.primary,
            strokeWidth = 6.dp
        )
        Text("Conectado com sucesso!", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = YumaColors.onSurface)
        Text("Sua conta TIDAL está vinculada ao Yuma Player", fontSize = 14.sp, color = YumaColors.onSurfaceVariant, textAlign = TextAlign.Center)
        Button(
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth().widthIn(max = 200.dp)
        ) {
            Text("Continuar", fontSize = 16.sp)
        }
    }
}

@Composable
fun ErrorState(message: String, onRetry: () -> Unit, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Erro na Autenticação", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = YumaColors.error)
        Text(message, fontSize = 14.sp, color = YumaColors.onSurfaceVariant, textAlign = TextAlign.Center)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                Text("Tentar Novamente", fontSize = 16.sp)
            }
            Button(
                onClick = onBack,
                modifier = Modifier.fillMaxWidth(),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = YumaColors.primary
                )
            ) {
                Text("Voltar", fontSize = 16.sp)
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("TIDAL Code", text)
    clipboard.primaryClip = clip
    context.showToast("Código copiado: $text")
}

private fun openBrowser(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}