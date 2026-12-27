/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.audiolab.quality

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.component.YumaIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import re.muwmix.yuma.ui.component.YumaTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import re.muwmix.yuma.R
import re.muwmix.yuma.flaccore.monochrome.MonochromeServers
import re.muwmix.yuma.ui.component.PreferenceEntry
import re.muwmix.yuma.ui.component.PreferenceGroup
import re.muwmix.yuma.ui.component.SwitchPreference
import re.muwmix.yuma.ui.screens.settings.components.segmentedSettingsItemShape
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaSegmentPosition

@Immutable
internal data class MonochromeSessionUiState(
    val active: Boolean,
    val expirySec: Long,
)

@Composable
internal fun MonochromeConfigSheet(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    serversRaw: String,
    onServersRawChange: (String) -> Unit,
    sessionState: MonochromeSessionUiState = MonochromeSessionUiState(false, 0L),
    onDismiss: () -> Unit,
) {
    val servers = remember(serversRaw) { parseRelayServers(serversRaw) }
    var draftUrl by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var probeStates by remember { mutableStateOf<Map<String, ServerProbeState>>(emptyMap()) }
    var isProbing by remember { mutableStateOf(false) }

    val onTestClick = {
        if (!isProbing) {
            isProbing = true
            val allUrls = listOf(MonochromeServers.DefaultServer.url) + servers
            probeStates = allUrls.associateWith { ServerProbeState.Checking }
            scope.launch {
                probeStates = MonochromeServerProbe.probeAll(allUrls)
                isProbing = false
            }
        }
    }

    val submitRelay = {
        val candidate = draftUrl.trim()
        if (isValidRelayUrl(candidate)) {
            if (candidate !in servers) {
                onServersRawChange((servers + candidate).joinToString(","))
            }
            draftUrl = ""
            showError = false
        } else {
            showError = true
        }
    }

    QualityConfigSheetShell(
        title = stringResource(R.string.monochrome_config_title),
        subtitle = stringResource(R.string.monochrome_config_subtitle),
        onDismiss = onDismiss,
    ) {
        PreferenceGroup(horizontalPadding = 0.dp) {
            item {
                SwitchPreference(
                    title = { Text(stringResource(R.string.monochrome_enable)) },
                    icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                    checked = enabled,
                    onCheckedChange = onEnabledChange,
                )
            }
            item {
                val nowSec = System.currentTimeMillis() / 1000L
                val remainingSec = sessionState.expirySec - nowSec
                PreferenceEntry(
                    title = { Text(stringResource(R.string.monochrome_session_title)) },
                    description = when {
                        sessionState.active && sessionState.expirySec > nowSec ->
                            stringResource(
                                R.string.monochrome_session_active_remaining,
                                remainingSec / 3600,
                                (remainingSec % 3600) / 60,
                            )
                        sessionState.active -> stringResource(R.string.provider_status_monochrome_working)
                        else -> stringResource(R.string.monochrome_session_inactive_desc)
                    },
                    icon = { Icon(painterResource(R.drawable.language), null) },
                )
            }
            item {
                PreferenceEntry(
                    title = { Text(stringResource(R.string.monochrome_builtin_server)) },
                    description = stringResource(R.string.monochrome_builtin_server_host),
                    content = {
                        val status = probeStates[MonochromeServers.DefaultServer.url]
                        if (status != null) {
                            Spacer(Modifier.height(2.dp))
                            ServerStatusText(status)
                        }
                    },
                    icon = { Icon(painterResource(R.drawable.cached), null) },
                    trailingContent = {
                        YumaButton(
                            onClick = onTestClick,
                            variant = YumaButtonVariant.Secondary,
                            enabled = !isProbing,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.monochrome_server_test),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    },
                )
            }
        }

        Spacer(Modifier.height(SettingsDimensions.SectionSpacing))

        Text(
            text = stringResource(R.string.monochrome_custom_relays),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = SettingsDimensions.SectionHeaderBottomPadding),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            YumaTextField(
                value = draftUrl,
                onValueChange = {
                    draftUrl = it
                    if (showError) showError = false
                },
                modifier = Modifier.weight(1f),
                singleLine = true,
                isError = showError,
                placeholder = { Text(stringResource(R.string.monochrome_relay_hint)) },
                supportingText = if (showError) {
                    { Text(stringResource(R.string.monochrome_relay_invalid)) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { submitRelay() }),
            )
            Spacer(Modifier.width(8.dp))
            YumaIconButton(
                onClick = submitRelay,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                size = 40.dp,
            ) {
                Icon(
                    painter = painterResource(R.drawable.add),
                    contentDescription = stringResource(R.string.monochrome_relay_add),
                )
            }
        }

        Spacer(Modifier.height(SettingsDimensions.SectionSpacing))

        if (servers.isEmpty()) {
            Text(
                text = stringResource(R.string.monochrome_no_relays),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentedItemGap),
            ) {
                itemsIndexed(
                    items = servers,
                    key = { _, url -> url },
                ) { index, url ->
                    val tokens = LocalYumaDesignTokens.current
                    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
                    val shape = segmentedSettingsItemShape(index, servers.size)
                    val position = yumaSegmentPosition(index, servers.size)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = shadowPad, bottom = shadowPad)
                            .yumaHardShadow(
                                shape = shape,
                                enabled = tokens.hardShadowEnabled,
                                offsetX = 2.dp,
                                offsetY = 2.dp,
                                segmentPosition = position,
                            )
                            .yumaGlassCard(shape = shape, position = position)
                            .clip(shape)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = url,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val status = probeStates[url]
                            if (status != null) {
                                Spacer(Modifier.height(2.dp))
                                ServerStatusText(status)
                            }
                        }
                        IconButton(
                            onClick = {
                                val updated = servers.filterNot { it == url }
                                onServersRawChange(updated.joinToString(","))
                            },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.delete),
                                contentDescription = stringResource(R.string.monochrome_relay_remove),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
