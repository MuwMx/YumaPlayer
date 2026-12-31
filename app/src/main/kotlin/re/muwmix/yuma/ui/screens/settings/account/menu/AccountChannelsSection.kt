/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.settings.account.menu

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.home.state.AccountChannelUiModel
import re.muwmix.yuma.home.state.AccountChannelsState
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.screens.settings.components.segmentedSettingsItemShape
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaSegmentPosition

@Composable
internal fun AccountChannelsSection(
    accountChannelsState: AccountChannelsState,
    activeDataSyncId: String?,
    onSwitchAccountChannel: (AccountChannelUiModel) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
    onSignInAgain: () -> Unit = {},
) {
    when (accountChannelsState) {
        is AccountChannelsState.Loading -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                )
            }
        }

        is AccountChannelsState.Error -> {
            AccountChannelsErrorSection(
                error = accountChannelsState,
                onRetry = onRetry,
                onSignInAgain = onSignInAgain,
                modifier = modifier,
            )
        }

        is AccountChannelsState.Success -> {
            val channelList: List<AccountChannelUiModel> = accountChannelsState.channels.items
            if (channelList.isNotEmpty()) {
                Column(
                    modifier = modifier,
                    verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentedItemGap),
                ) {
                    Text(
                        text = stringResource(R.string.youtube_channels),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                    )
                    channelList.forEachIndexed { index, channel ->
                        val isSelected = channel.isSelected || channel.dataSyncId == activeDataSyncId
                        val shape = segmentedSettingsItemShape(index, channelList.size)
                        val position = yumaSegmentPosition(index, channelList.size)
                        val baseBackground = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        }
                        val borderColor = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.White
                        }
                        val tokens = LocalYumaDesignTokens.current
                        val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = shadowPad, bottom = shadowPad)
                                .yumaClickable(pressedScale = SettingsAnimations.PressScale) {
                                    onDismissRequest()
                                    onSwitchAccountChannel(channel)
                                }
                                .yumaHardShadow(
                                    shape = shape,
                                    enabled = tokens.hardShadowEnabled,
                                    offsetX = 2.dp,
                                    offsetY = 2.dp,
                                    segmentPosition = position,
                                )
                                .yumaGlassCard(
                                    shape = shape,
                                    position = position,
                                    backgroundColor = baseBackground,
                                    borderColor = borderColor,
                                    strokeWidth = SettingsDimensions.GlassBorderThickness,
                                )
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.person),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = channel.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (isSelected) {
                                Icon(
                                    painter = painterResource(R.drawable.check),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        AccountChannelsState.Empty -> Unit
    }
}

@Composable
private fun AccountChannelsErrorSection(
    error: AccountChannelsState.Error,
    onRetry: () -> Unit,
    onSignInAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val copiedText = stringResource(R.string.copied)
    val httpLabel = stringResource(R.string.playback_error_http)

    val title: String
    val message: String
    when {
        error.isConfirmedAuthFailure -> {
            title = stringResource(R.string.account_channels_session_expired_title)
            message = stringResource(R.string.error_youtube_auth_required)
        }

        error.isNetworkFailure -> {
            title = stringResource(R.string.account_channels_network_error_title)
            message = stringResource(R.string.account_channels_network_error_message)
        }

        else -> {
            title = stringResource(R.string.account_channels_load_error_title)
            message = stringResource(R.string.account_channels_load_error_message)
        }
    }

    val hasDetails = error.diagnosticSummary.isNotBlank() ||
        error.httpStatus != null ||
        !error.reason.isNullOrBlank()
    val detailText = remember(error.diagnosticSummary, error.httpStatus, error.reason, httpLabel) {
        error.diagnosticSummary.takeIf { it.isNotBlank() } ?: buildList {
            error.httpStatus?.let { add("$httpLabel $it") }
            error.reason?.takeIf { it.isNotBlank() }?.let { add(it) }
        }.joinToString("\n")
    }
    var detailsExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceXS)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
        ) {
            if (error.isConfirmedAuthFailure) {
                YumaButton(
                    onClick = onSignInAgain,
                    variant = YumaButtonVariant.Primary,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(R.string.sign_in_again))
                }
                YumaButton(
                    onClick = onRetry,
                    variant = YumaButtonVariant.Secondary,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(R.string.retry))
                }
            } else {
                YumaButton(
                    onClick = onRetry,
                    variant = YumaButtonVariant.Primary,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(R.string.retry))
                }
            }
        }

        if (hasDetails) {
            YumaButton(
                onClick = { detailsExpanded = !detailsExpanded },
                variant = YumaButtonVariant.Ghost,
            ) {
                Text(
                    text = stringResource(
                        if (detailsExpanded) R.string.hide_details else R.string.show_details,
                    ),
                )
            }

            if (detailsExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(SettingsDimensions.RadiusM))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(SettingsDimensions.SpaceM),
                    verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
                ) {
                    Text(
                        text = detailText,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 160.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                    YumaButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText(copiedText, detailText))
                            Toast.makeText(context, copiedText, Toast.LENGTH_SHORT).show()
                        },
                        variant = YumaButtonVariant.Secondary,
                    ) {
                        Text(text = stringResource(R.string.copy))
                    }
                }
            }
        }
    }
}
