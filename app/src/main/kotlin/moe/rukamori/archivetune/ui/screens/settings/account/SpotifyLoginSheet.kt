/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalAutofillManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.spotify.SpotifyAccountUiState
import moe.rukamori.archivetune.spotify.SpotifyLoginStep
import moe.rukamori.archivetune.ui.component.YumaPopupSheet
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.ui.theme.yumaGlassCard

@Composable
fun SpotifyLoginFallback(
    onLoginClick: () -> Unit,
    modifier: Modifier = Modifier,
    requiresRelogin: Boolean = false,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .yumaGlassCard(shape = RoundedCornerShape(SettingsDimensions.RadiusXL))
                .padding(SettingsDimensions.SpaceXL),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.spotify_icon),
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(SettingsDimensions.SpaceL))
        Text(
            text =
                stringResource(
                    if (requiresRelogin) R.string.spotify_relogin_required else R.string.spotify_not_connected,
                ),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(SettingsDimensions.SpaceXL))
        Box(
            modifier =
                Modifier
                    .clip(RoundedCornerShape(SettingsDimensions.RadiusL))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .yumaClickable(onClick = onLoginClick)
                    .padding(horizontal = SettingsDimensions.SpaceXL, vertical = SettingsDimensions.SpaceM),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.spotify_connect),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun SpotifyLoginSheet(
    uiState: SpotifyAccountUiState,
    onLoginWithEmail: (email: String) -> Unit,
    onLoginWithPassword: (usernameOrEmail: String, password: String) -> Unit,
    onSubmitOtpCode: (code: String) -> Unit,
    onCancelLogin: () -> Unit,
    onDismiss: () -> Unit,
    onLoginWithGoogle: (authCode: String?, idToken: String?) -> Unit = { _, _ -> },
    onConnected: () -> Unit = {},
) {
    var wasAuthenticatedOnOpen by rememberSaveable { mutableStateOf(uiState.isAuthenticated) }

    LaunchedEffect(uiState.isAuthenticated) {
        if (uiState.isAuthenticated && !wasAuthenticatedOnOpen) {
            onConnected()
            onDismiss()
        } else if (!uiState.isAuthenticated) {
            wasAuthenticatedOnOpen = false
        }
    }

    val handleDismiss: () -> Unit = {
        if (uiState.isLoggingIn) {
            onCancelLogin()
        }
        onDismiss()
    }

    Dialog(
        onDismissRequest = handleDismiss,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.setDimAmount(0f)
        }

        YumaPopupSheet(
            visible = true,
            onDismiss = handleDismiss,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            BackHandler(enabled = uiState.isLoggingIn) {
                onCancelLogin()
            }

            SpotifyLoginFormContent(
                uiState = uiState,
                onLoginWithEmail = onLoginWithEmail,
                onLoginWithPassword = onLoginWithPassword,
                onLoginWithGoogle = onLoginWithGoogle,
                onSubmitOtpCode = onSubmitOtpCode,
                onCancelLogin = onCancelLogin,
                onDismiss = handleDismiss,
            )
        }
    }
}

@Composable
private fun SpotifyLoginFormContent(
    uiState: SpotifyAccountUiState,
    onLoginWithEmail: (email: String) -> Unit,
    onLoginWithPassword: (usernameOrEmail: String, password: String) -> Unit,
    onLoginWithGoogle: (authCode: String?, idToken: String?) -> Unit,
    onSubmitOtpCode: (code: String) -> Unit,
    onCancelLogin: () -> Unit,
    onDismiss: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val autofillManager = LocalAutofillManager.current
    var identifier by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordMode by rememberSaveable { mutableStateOf(false) }
    var otpCode by rememberSaveable { mutableStateOf("") }
    var showGoogleSignIn by rememberSaveable { mutableStateOf(false) }

    val step = uiState.loginStep
    val isWorking = uiState.isLoggingIn

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceM),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceM),
        ) {
            Icon(
                painter = painterResource(R.drawable.spotify_icon),
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.spotify_login_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }

        if (uiState.requiresRelogin && uiState.errorMessage == null && step is SpotifyLoginStep.Credentials) {
            Surface(
                shape = RoundedCornerShape(SettingsDimensions.RadiusM),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.spotify_relogin_required),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(SettingsDimensions.SpaceM),
                )
            }
        }

        uiState.errorMessage?.takeIf { it.isNotBlank() }?.let { error ->
            Surface(
                shape = RoundedCornerShape(SettingsDimensions.RadiusM),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(SettingsDimensions.SpaceM),
                )
            }
        }

        when (step) {
            is SpotifyLoginStep.OtpChallenge -> {
                Text(
                    text = stringResource(R.string.spotify_login_code_prompt, step.codeLength),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                OutlinedTextField(
                    value = otpCode,
                    onValueChange = { value ->
                        otpCode = value.filter { it in '0'..'9' }.take(step.codeLength)
                    },
                    label = { Text(stringResource(R.string.spotify_login_code_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(SettingsDimensions.RadiusL),
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    onClick = {
                        autofillManager?.cancel()
                        focusManager.clearFocus()
                        onSubmitOtpCode(otpCode)
                        otpCode = ""
                    },
                    enabled = otpCode.length == step.codeLength,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(SettingsDimensions.RadiusL),
                ) {
                    Text(stringResource(R.string.spotify_login_code_confirm))
                }

                TextButton(
                    onClick = {
                        otpCode = ""
                        onCancelLogin()
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            }

            SpotifyLoginStep.Credentials -> {
                Text(
                    text = stringResource(R.string.spotify_login_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                OutlinedTextField(
                    value = identifier,
                    onValueChange = { identifier = it },
                    label = {
                        Text(
                            stringResource(
                                if (passwordMode) R.string.spotify_login_user_label else R.string.spotify_login_email_label,
                            ),
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    enabled = !isWorking,
                    singleLine = true,
                    shape = RoundedCornerShape(SettingsDimensions.RadiusL),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .semantics {
                                contentType = ContentType.Username + ContentType.EmailAddress
                            },
                )

                if (passwordMode) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.spotify_login_password_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        enabled = !isWorking,
                        singleLine = true,
                        shape = RoundedCornerShape(SettingsDimensions.RadiusL),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .semantics {
                                    contentType = ContentType.Password
                                },
                    )
                }

                Button(
                    onClick = {
                        if (!passwordMode) autofillManager?.cancel()
                        focusManager.clearFocus()
                        if (passwordMode) {
                            onLoginWithPassword(identifier.trim(), password)
                        } else {
                            onLoginWithEmail(identifier.trim())
                        }
                        password = ""
                    },
                    enabled = !isWorking && identifier.isNotBlank() && (!passwordMode || password.isNotEmpty()),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(SettingsDimensions.RadiusL),
                ) {
                    if (isWorking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(modifier = Modifier.size(SettingsDimensions.SpaceS))
                        Text(stringResource(R.string.spotify_login_connecting))
                    } else {
                        Text(
                            stringResource(
                                if (passwordMode) R.string.spotify_login_with_password else R.string.spotify_login_send_code,
                            ),
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        autofillManager?.cancel()
                        focusManager.clearFocus()
                        showGoogleSignIn = true
                    },
                    enabled = !isWorking,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(SettingsDimensions.RadiusL),
                ) {
                    Text(stringResource(R.string.spotify_login_continue_google))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = {
                            passwordMode = !passwordMode
                            password = ""
                        },
                        enabled = !isWorking,
                    ) {
                        Text(
                            stringResource(
                                if (passwordMode) R.string.spotify_login_use_code else R.string.spotify_login_use_password,
                            ),
                        )
                    }

                    TextButton(
                        onClick = {
                            if (isWorking) onCancelLogin() else onDismiss()
                        },
                    ) {
                        Text(stringResource(android.R.string.cancel))
                    }
                }
            }
        }

        if (showGoogleSignIn) {
            SpotifyGoogleSignIn(
                onSigned = { code, idToken ->
                    showGoogleSignIn = false
                    onLoginWithGoogle(code, idToken)
                },
                onFailed = {
                    showGoogleSignIn = false
                },
                onClose = {
                    showGoogleSignIn = false
                },
            )
        }
    }
}
