/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3Api::class)

package re.muwmix.yuma.ui.screens.audiolab.quality

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.AudioQuality
import re.muwmix.yuma.constants.AudioQualityKey
import re.muwmix.yuma.constants.DownloadLocationUriKey
import re.muwmix.yuma.constants.EnableLosslessKey
import re.muwmix.yuma.constants.EnableMonochromeKey
import re.muwmix.yuma.constants.EnableQobuzKey
import re.muwmix.yuma.constants.FlacDownloadQualityKey
import re.muwmix.yuma.constants.FlacQuality
import re.muwmix.yuma.constants.FlacStreamingQualityKey
import re.muwmix.yuma.constants.LosslessProviderOrderKey
import re.muwmix.yuma.constants.MemoryCacheToggleKey
import re.muwmix.yuma.constants.MonochromeServersKey
import re.muwmix.yuma.constants.MonochromeSessionExpiresKey
import re.muwmix.yuma.constants.MonochromeSessionKey
import re.muwmix.yuma.constants.PlaybackSource
import re.muwmix.yuma.constants.PlaybackSourceKey
import re.muwmix.yuma.constants.QobuzAppIdKey
import re.muwmix.yuma.constants.QobuzAppSecretKey
import re.muwmix.yuma.constants.QobuzUserAuthTokenKey
import re.muwmix.yuma.ui.component.EnumListPreference
import re.muwmix.yuma.ui.component.PreferenceEntry
import re.muwmix.yuma.ui.component.PreferenceGroup
import re.muwmix.yuma.ui.component.PreferenceGroupTitle
import re.muwmix.yuma.ui.component.SwitchPreference
import re.muwmix.yuma.ui.screens.settings.components.YumaSettingsScaffold
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference
import re.muwmix.yuma.viewmodels.AudioAddonsViewModel
import re.muwmix.yuma.viewmodels.QobuzAccountViewModel

@Composable
fun AudioQualitySourcesScreen(
    navController: NavController,
    addonsViewModel: AudioAddonsViewModel = hiltViewModel(),
    qobuzAccountViewModel: QobuzAccountViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val addonsState by addonsViewModel.uiState.collectAsStateWithLifecycle()
    val qobuzAccountState by qobuzAccountViewModel.uiState.collectAsStateWithLifecycle()
    val (enableLossless, onEnableLosslessChange) = rememberPreference(EnableLosslessKey, false)
    val (playbackSource, onPlaybackSourceChange) = rememberEnumPreference(PlaybackSourceKey, PlaybackSource.YT_MUSIC)
    val (enableMonochrome, onEnableMonochromeChange) = rememberPreference(EnableMonochromeKey, true)
    val (monochromeServers, onMonochromeServersChange) = rememberPreference(MonochromeServersKey, "")
    val (monochromeSession, onMonochromeSessionChange) = rememberPreference(MonochromeSessionKey, "")
    val (monochromeSessionExpires, onMonochromeSessionExpiresChange) = rememberPreference(MonochromeSessionExpiresKey, "")
    val (enableQobuz, onEnableQobuzChange) = rememberPreference(EnableQobuzKey, true)
    val (providerOrderRaw, onProviderOrderRawChange) = rememberPreference(LosslessProviderOrderKey, "monochrome,qbdlx")
    val (audioQuality, onAudioQualityChange) = rememberEnumPreference(AudioQualityKey, AudioQuality.AUTO)
    val (flacStreamingQuality, onFlacStreamingQualityChange) = rememberEnumPreference(FlacStreamingQualityKey, FlacQuality.CD)
    val (flacDownloadQuality, onFlacDownloadQualityChange) = rememberEnumPreference(FlacDownloadQualityKey, FlacQuality.HI_RES)
    val (memoryCacheToggle, onMemoryCacheToggleChange) = rememberPreference(MemoryCacheToggleKey, false)
    val (downloadLocationUri, onDownloadLocationUriChange) = rememberPreference(DownloadLocationUriKey, "")
    val (qobuzAppId, onQobuzAppIdChange) = rememberPreference(QobuzAppIdKey, "")
    val (qobuzAppSecret, onQobuzAppSecretChange) = rememberPreference(QobuzAppSecretKey, "")
    val (qobuzUserAuthToken, onQobuzUserAuthTokenChange) = rememberPreference(QobuzUserAuthTokenKey, "")
    var activeSheet by remember { mutableStateOf<String?>(null) }

    val monochromeBrowserLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val token = data?.getStringExtra(MonochromeSessionBrowserActivity.EXTRA_SESSION_TOKEN).orEmpty()
            val expires = data?.getLongExtra(MonochromeSessionBrowserActivity.EXTRA_SESSION_EXPIRES, 0L) ?: 0L
            if (token.isNotBlank()) {
                onMonochromeSessionChange(token)
                onMonochromeSessionExpiresChange(if (expires > 0L) expires.toString() else "")
                val remSec = (expires - (System.currentTimeMillis() / 1000L)).coerceAtLeast(0L)
                Toast.makeText(
                    context,
                    context.getString(R.string.monochrome_session_synced_toast, remSec / 3600L, (remSec % 3600L) / 60L),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let {
            onDownloadLocationUriChange(it.toString())
            try {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            } catch (_: SecurityException) {
                Toast.makeText(context, context.getString(R.string.folder_persist_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val losslessEnabled = enableLossless || playbackSource == PlaybackSource.FLAC
    val addonsById = remember(addonsState.addons) { addonsState.addons.associateBy { it.id } }
    val addonIds = remember(addonsState.addons) { addonsState.addons.map { it.id } }
    val providerOrder = remember(providerOrderRaw, addonIds) { normalizeProviderOrder(providerOrderRaw, addonIds) }
    val addonItems = rememberAddonProviderItems(addonsState.addons, addonsState.probeStates, losslessEnabled)
    val customRelayCount = remember(monochromeServers) { parseRelayServers(monochromeServers).size }
    val qobuzReady = (qobuzAppId.isNotBlank() && qobuzAppSecret.isNotBlank() && qobuzUserAuthToken.isNotBlank()) ||
        qobuzAccountState.connectedEmail.isNotBlank()
    val flacFolderPath = remember(downloadLocationUri, context) { resolveFolderPath(context, downloadLocationUri) }

    val monochromeExpirySec = monochromeSessionExpires.toLongOrNull() ?: 0L
    val monochromeSessionActive = monochromeSession.isNotBlank() &&
        (monochromeExpirySec == 0L || monochromeExpirySec > (System.currentTimeMillis() / 1000L))
    val monochromeUi = ProviderItemUi(
        id = "monochrome",
        name = stringResource(R.string.provider_monochrome),
        status = when {
            !enableMonochrome -> stringResource(R.string.provider_status_monochrome_disabled)
            !monochromeSessionActive -> stringResource(R.string.provider_status_monochrome_not_working)
            customRelayCount > 0 -> stringResource(R.string.provider_status_monochrome_working_relays, customRelayCount)
            else -> stringResource(R.string.provider_status_monochrome_working)
        },
        active = losslessEnabled && enableMonochrome && monochromeSessionActive,
    )
    val qobuzUi = ProviderItemUi(
        id = "qbdlx",
        name = stringResource(R.string.provider_qobuz),
        status = when {
            !enableQobuz -> stringResource(R.string.provider_status_qobuz_disabled)
            qobuzReady -> stringResource(R.string.provider_status_qobuz_ready)
            else -> stringResource(R.string.provider_status_qobuz_unconfigured)
        },
        active = losslessEnabled && enableQobuz && qobuzReady,
    )
    val ytMusicFallback = ProviderItemUi("yt_music", stringResource(R.string.provider_yt_music), stringResource(R.string.provider_status_yt_fallback), true)

    Box(modifier = Modifier.fillMaxSize()) {
        YumaSettingsScaffold(
            title = { Text(stringResource(R.string.audio_quality_sources_title)) },
            onBackClick = { navController.navigateUp() },
    ) {
        PreferenceGroupTitle(title = stringResource(R.string.stream_priority_section))
        ProviderOrderCard(
            order = providerOrder,
            providerUi = { id ->
                when (id) {
                    "monochrome" -> monochromeUi
                    "qbdlx" -> qobuzUi
                    else -> addonItems[id] ?: ProviderItemUi(id, id, "", losslessEnabled)
                }
            },
            fallbackItem = ytMusicFallback,
            onReorder = { updated -> onProviderOrderRawChange(updated.joinToString(",")) },
            onTap = { id -> activeSheet = id },
            modifier = Modifier.padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
        )
        Text(
            text = stringResource(R.string.stream_priority_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(
                horizontal = SettingsDimensions.SectionHeaderHorizontalPadding,
                vertical = SettingsDimensions.SectionHeaderBottomPadding,
            ),
        )
        Spacer(Modifier.height(SettingsDimensions.SectionSpacing))

        PreferenceGroup(title = stringResource(R.string.quality_settings_section)) {
            item {
                SwitchPreference(
                    title = { Text(stringResource(R.string.enable_lossless)) },
                    icon = { Icon(painterResource(R.drawable.album), null) },
                    checked = losslessEnabled,
                    onCheckedChange = { enabled ->
                        onEnableLosslessChange(enabled)
                        onPlaybackSourceChange(if (enabled) PlaybackSource.FLAC else PlaybackSource.YT_MUSIC)
                    },
                )
            }
            item {
                EnumListPreference(
                    title = { Text(stringResource(R.string.audio_quality_streaming)) },
                    icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                    selectedValue = audioQuality,
                    onValueSelected = onAudioQualityChange,
                    valueText = { q -> audioQualityLabel(q) },
                )
            }
            if (losslessEnabled) {
                item {
                    EnumListPreference(
                        title = { Text(stringResource(R.string.flac_streaming_quality)) },
                        icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                        selectedValue = flacStreamingQuality,
                        onValueSelected = onFlacStreamingQualityChange,
                        valueText = { q -> flacQualityLabel(q) },
                    )
                }
                item {
                    EnumListPreference(
                        title = { Text(stringResource(R.string.flac_download_quality)) },
                        icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                        selectedValue = flacDownloadQuality,
                        onValueSelected = onFlacDownloadQualityChange,
                        valueText = { q -> flacQualityLabel(q) },
                    )
                }
                item {
                    SwitchPreference(
                        title = { Text(stringResource(R.string.memory_cache_toggle)) },
                        icon = { Icon(painterResource(R.drawable.cached), null) },
                        checked = memoryCacheToggle,
                        onCheckedChange = onMemoryCacheToggleChange,
                    )
                }
                item {
                    PreferenceEntry(
                        title = { Text(stringResource(R.string.select_flac_download_folder)) },
                        description = flacFolderPath,
                        icon = { Icon(painterResource(R.drawable.snippet_folder), null) },
                        onClick = { folderPickerLauncher.launch(null) },
                    )
                }
            }
        }
        if (losslessEnabled && !(enableQobuz && qobuzReady)) {
            Text(
                text = stringResource(R.string.monochrome_streaming_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(
                    horizontal = SettingsDimensions.SectionHeaderHorizontalPadding,
                    vertical = SettingsDimensions.SectionHeaderBottomPadding,
                ),
            )
        }
        }

        when (activeSheet) {
            "monochrome" -> MonochromeConfigSheet(
                enabled = enableMonochrome,
                onEnabledChange = onEnableMonochromeChange,
                serversRaw = monochromeServers,
                onServersRawChange = onMonochromeServersChange,
                sessionState = MonochromeSessionUiState(monochromeSessionActive, monochromeExpirySec),
                onOpenSessionBrowser = {
                    val intent = Intent(context, MonochromeSessionBrowserActivity::class.java).apply {
                        putExtra(MonochromeSessionBrowserActivity.EXTRA_PREV_EXPIRES_SEC, monochromeExpirySec)
                    }
                    monochromeBrowserLauncher.launch(intent)
                },
                onDismiss = { activeSheet = null },
            )
            "qbdlx" -> QobuzConfigSheet(
                enabled = enableQobuz,
                onEnabledChange = onEnableQobuzChange,
                connectedEmail = qobuzAccountState.connectedEmail,
                isLoading = qobuzAccountState.isLoading,
                error = qobuzAccountState.error,
                onConnect = qobuzAccountViewModel::connect,
                onDisconnect = qobuzAccountViewModel::disconnect,
                onClearError = qobuzAccountViewModel::clearError,
                appId = qobuzAppId,
                onAppIdChange = onQobuzAppIdChange,
                appSecret = qobuzAppSecret,
                onAppSecretChange = onQobuzAppSecretChange,
                userAuthToken = qobuzUserAuthToken,
                onUserAuthTokenChange = onQobuzUserAuthTokenChange,
            ) { activeSheet = null }
            else -> AddonSheetHost(
                activeSheet = activeSheet,
                addonsState = addonsState,
                addonsById = addonsById,
                onAddRepository = { url, onSuccess ->
                    addonsViewModel.addRepository(url) { addedIds ->
                        onProviderOrderRawChange(normalizeProviderOrder(providerOrderRaw, addonIds + addedIds).joinToString(","))
                        onSuccess(addedIds)
                    }
                },
                onToggleRepository = addonsViewModel::setRepositoryEnabled,
                onSetRepositoryQuality = addonsViewModel::setRepositoryQuality,
                onRemoveRepository = addonsViewModel::removeRepository,
                onTestAddon = addonsViewModel::testAddon,
                onRefresh = addonsViewModel::refresh,
                onClearError = addonsViewModel::clearError,
                onDismiss = { activeSheet = null },
            )
        }
    }
}
