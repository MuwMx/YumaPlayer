/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.settings.account.providers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.spotify.SpotifyAccountUiState
import re.muwmix.yuma.ui.component.YumaAlertDialog
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.component.YumaGooSwitch
import re.muwmix.yuma.ui.screens.settings.SpotifyLoginSheet
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow

@Composable
fun AccountSpotifyLoginSheet(
    show: Boolean,
    spotifyState: SpotifyAccountUiState,
    onDismiss: () -> Unit,
    onLoginWithEmail: (email: String) -> Unit,
    onSubmitOtpCode: (code: String) -> Unit,
    onCancelLogin: () -> Unit,
    onLoginWithGoogle: (authCode: String?, idToken: String?) -> Unit = { _, _ -> },
) {
    if (show) {
        SpotifyLoginSheet(
            uiState = spotifyState,
            onLoginWithEmail = onLoginWithEmail,
            onSubmitOtpCode = onSubmitOtpCode,
            onCancelLogin = onCancelLogin,
            onDismiss = onDismiss,
            onLoginWithGoogle = onLoginWithGoogle,
        )
    }
}

@Composable
internal fun SpotifyOptionsDialog(
    spotifyState: SpotifyAccountUiState,
    showSpotifyPlaylists: Boolean,
    onShowSpotifyPlaylistsChange: (Boolean) -> Unit,
    onConnectSpotify: () -> Unit,
    onLogout: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val tokens = LocalYumaDesignTokens.current
    val optionShape = rememberYumaCardShape(
        tokens = tokens,
        radiusOverrideDp = tokens.cornerRadiusDp.coerceAtMost(16f),
    )
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 2.dp else 0.dp
    val clipModifier = if (tokens.pixelCornersEnabled) Modifier else Modifier.clip(optionShape)

    YumaAlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(text = stringResource(R.string.spotify_account))
        },
        text = {
            Column(
                modifier = Modifier.padding(end = shadowPad, bottom = shadowPad),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!spotifyState.isAuthenticated) {
                    val primaryContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .yumaClickable(onClick = onConnectSpotify)
                            .yumaHardShadow(
                                shape = optionShape,
                                enabled = tokens.hardShadowEnabled,
                                offsetX = 2.dp,
                                offsetY = 2.dp,
                            )
                            .yumaGlassCard(
                                shape = optionShape,
                                backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                            )
                            .then(clipModifier)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        CompositionLocalProvider(LocalContentColor provides primaryContentColor) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.spotify_icon),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.spotify_connect),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text =
                                            stringResource(
                                                if (spotifyState.requiresRelogin) {
                                                    R.string.spotify_relogin_required
                                                } else {
                                                    R.string.spotify_not_connected
                                                },
                                            ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = primaryContentColor.copy(alpha = 0.75f),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val secondaryContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .yumaClickable(onClick = {
                                onShowSpotifyPlaylistsChange(!showSpotifyPlaylists)
                            })
                            .yumaHardShadow(
                                shape = optionShape,
                                enabled = tokens.hardShadowEnabled,
                                offsetX = 2.dp,
                                offsetY = 2.dp,
                            )
                            .yumaGlassCard(
                                shape = optionShape,
                                backgroundColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            )
                            .then(clipModifier)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        CompositionLocalProvider(LocalContentColor provides secondaryContentColor) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.spotify_icon),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.spotify_show_playlist),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = stringResource(R.string.spotify_show_playlist_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = secondaryContentColor.copy(alpha = 0.75f),
                                    )
                                }
                                YumaGooSwitch(
                                    checked = showSpotifyPlaylists,
                                    onCheckedChange = onShowSpotifyPlaylistsChange,
                                )
                            }
                        }
                    }

                    val errorContentColor = MaterialTheme.colorScheme.error
                    val dialogSurface = LocalYumaSurfaceColor.current
                        .takeOrElse { MaterialTheme.colorScheme.surfaceContainerHigh }
                        .copy(alpha = 1f)
                    val logoutBackground = if (tokens.pixelCornersEnabled) {
                        lerp(dialogSurface, MaterialTheme.colorScheme.errorContainer, 0.30f).copy(alpha = 1f)
                    } else {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.30f)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .yumaClickable(onClick = onLogout)
                            .yumaHardShadow(
                                shape = optionShape,
                                enabled = tokens.hardShadowEnabled,
                                offsetX = 2.dp,
                                offsetY = 2.dp,
                            )
                            .yumaGlassCard(
                                shape = optionShape,
                                backgroundColor = logoutBackground,
                            )
                            .then(clipModifier)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        CompositionLocalProvider(LocalContentColor provides errorContentColor) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.logout),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(R.string.action_logout),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            YumaButton(
                onClick = onDismissRequest,
                variant = YumaButtonVariant.Secondary,
            ) {
                Text(text = stringResource(R.string.cancel))
            }
        },
    )
}
