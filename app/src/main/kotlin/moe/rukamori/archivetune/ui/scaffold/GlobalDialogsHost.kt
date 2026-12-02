/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.scaffold

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.datastore.preferences.core.edit
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.exoplayer.offline.Download
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.BuildConfig
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.app.init.SplashGate
import moe.rukamori.archivetune.constants.AppBarHeight
import moe.rukamori.archivetune.constants.HasPressedStarKey
import moe.rukamori.archivetune.constants.LaunchCountKey
import moe.rukamori.archivetune.constants.RemindAfterKey
import moe.rukamori.archivetune.constants.UpdateChannel
import moe.rukamori.archivetune.defaultUpdateChannel
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.network.NetworkBannerUiState
import moe.rukamori.archivetune.storage.BackupCategory
import moe.rukamori.archivetune.storage.BackupRestoreViewModel
import moe.rukamori.archivetune.ui.component.BottomSheetMenu
import moe.rukamori.archivetune.ui.component.BottomSheetPage
import moe.rukamori.archivetune.ui.component.DownloadBatchSummaryPopup
import moe.rukamori.archivetune.ui.component.DownloadPopupState
import moe.rukamori.archivetune.ui.component.LocalBottomSheetPageState
import moe.rukamori.archivetune.ui.component.LocalMenuState
import moe.rukamori.archivetune.ui.component.MarkdownText
import moe.rukamori.archivetune.ui.component.NetworkStatusBanner
import moe.rukamori.archivetune.ui.component.SineWaveLine
import moe.rukamori.archivetune.ui.component.StarDialog
import moe.rukamori.archivetune.ui.component.YumaMascot
import moe.rukamori.archivetune.ui.component.YumaMood
import moe.rukamori.archivetune.ui.main.LocalDownloadUtil
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.menu.YouTubeSongMenu
import moe.rukamori.archivetune.ui.utils.sendRemoveDownloads
import moe.rukamori.archivetune.utils.UpdateNotificationManager
import moe.rukamori.archivetune.utils.Updater
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.get
import moe.rukamori.archivetune.utils.reportException
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun BoxScope.GlobalDialogsHost(
    navController: NavController,
    networkBannerState: NetworkBannerUiState,
    pendingBackupRestoreUri: Uri?,
    onDismissBackupRestore: () -> Unit,
    splashDone: Boolean,
    shouldShowTopBar: Boolean = false,
    topInset: Dp = WindowInsets.systemBars.asPaddingValues().calculateTopPadding(),
    updateChannel: UpdateChannel = defaultUpdateChannel,
    coroutineScope: CoroutineScope = rememberCoroutineScope(),
) {
    val playerConnection = LocalPlayerConnection.current
    val downloadUtil = LocalDownloadUtil.current
    val downloads by downloadUtil.downloads.collectAsStateWithLifecycle()
    val batchSummary by downloadUtil.batchSummary.collectAsStateWithLifecycle()
    var batchTrackedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var activeSessionDismissed by remember { mutableStateOf(false) }
    val activeDownloadIds =
        remember(downloads) {
            downloads.filterValues { it.isActiveDownload() }.keys
        }

    LaunchedEffect(activeDownloadIds) {
        if (activeDownloadIds.isEmpty()) {
            batchTrackedIds = emptySet()
            activeSessionDismissed = false
        } else {
            if (batchTrackedIds.isEmpty()) {
                activeSessionDismissed = false
                downloadUtil.dismissBatchSummary()
            }
            batchTrackedIds = batchTrackedIds + activeDownloadIds
        }
    }

    val downloadPopupState =
        remember(downloads, activeDownloadIds, batchTrackedIds, activeSessionDismissed, batchSummary) {
            when {
                activeDownloadIds.isNotEmpty() && !activeSessionDismissed -> {
                    val trackedIds = batchTrackedIds + activeDownloadIds
                    val totalCount = trackedIds.size.coerceAtLeast(1)
                    var finishedCount = 0
                    var progressSum = 0f
                    trackedIds.forEach { id ->
                        val download = downloads[id]
                        when (download?.state) {
                            Download.STATE_COMPLETED,
                            Download.STATE_FAILED,
                            -> {
                                finishedCount++
                                progressSum += 1f
                            }

                            Download.STATE_QUEUED,
                            Download.STATE_DOWNLOADING,
                            Download.STATE_RESTARTING,
                            -> {
                                val itemProgress =
                                    download.percentDownloaded
                                        .takeIf { it >= 0f }
                                        ?.div(100f)
                                        ?: 0f
                                progressSum += itemProgress.coerceIn(0f, 1f)
                            }
                        }
                    }
                    DownloadPopupState.Active(
                        activeCount = activeDownloadIds.size,
                        finishedCount = finishedCount,
                        totalCount = totalCount,
                        progress = (progressSum / totalCount).coerceIn(0f, 1f),
                    )
                }

                activeDownloadIds.isEmpty() && batchSummary != null -> {
                    batchSummary?.let { DownloadPopupState.Summary(it) }
                }

                else -> null
            }
        }
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val menuState = LocalMenuState.current
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    var latestVersionName by remember { mutableStateOf(BuildConfig.VERSION_NAME) }
    var latestUpdateChannel by remember { mutableStateOf(defaultUpdateChannel) }
    var latestImageUrl by remember { mutableStateOf<String?>(null) }
    var releaseNotes by remember { mutableStateOf<String?>(null) }

    val updateSheetContent: @Composable ColumnScope.() -> Unit = {
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            YumaMascot(
                mood = YumaMood.Chill,
                modifier = Modifier
                    .fillMaxWidth(0.44f)
                    .widthIn(min = 130.dp, max = 180.dp)
                    .aspectRatio(1f),
            )
            Spacer(Modifier.height(8.dp))
            SineWaveLine(
                modifier = Modifier.fillMaxWidth().height(26.dp).padding(horizontal = 8.dp),
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.75f),
                alpha = 0.95f,
                strokeWidth = 4.dp,
                amplitude = 4.dp,
                waves = 7.6f,
                animate = true,
                animationDurationMillis = 2000,
                samples = 400,
            )
        }
        latestImageUrl?.takeIf { it.isNotBlank() }?.let { url ->
            AsyncImage(
                model = ImageRequest.Builder(context).data(url).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp).clip(RoundedCornerShape(16.dp)),
            )
        }
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
        ) {
            val notes = releaseNotes
            if (!notes.isNullOrBlank()) {
                MarkdownText(
                    markdown = notes,
                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            } else {
                Text(
                    text = stringResource(R.string.release_notes_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        androidx.compose.material3.Button(
            onClick = {
                bottomSheetPageState.dismiss()
                if (BuildConfig.DISTRIBUTION.equals("gms", ignoreCase = true)) {
                    navController.navigate("settings/update?autostart=1") {
                        launchSingleTop = true
                    }
                } else {
                    val releaseUrl =
                        if (latestUpdateChannel == UpdateChannel.DAILY_NIGHTLY) {
                            Updater.getLatestCanaryDownloadUrl().ifBlank {
                                "https://github.com/MuwMx/YumaCanary/releases/latest"
                            }
                        } else {
                            Updater.getLatestDownloadUrl().ifBlank {
                                "https://github.com/MuwMx/YumaPlayer/releases/latest"
                            }
                        }
                    try {
                        uriHandler.openUri(releaseUrl)
                    } catch (_: Exception) {
                        navController.navigate("settings/update") {
                            launchSingleTop = true
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 16.dp),
            shapes = ButtonDefaults.shapes(),
        ) {
            Text(text = stringResource(R.string.update_text))
        }
    }

    LaunchedEffect(Unit) {
        while (playerConnection == null) {
            delay(100.milliseconds)
        }
        SplashGate.awaitSplashDone(5000L)
        delay(2000L)
        if (
            System.currentTimeMillis() - Updater.lastCheckTime > 1.days.inWholeMilliseconds
        ) {
            val isCanary =
                BuildConfig.VERSION_NAME.startsWith("canary.") ||
                    BuildConfig.NIGHTLY_BUILD_HASH.isNotBlank()
            val targetChannel = if (isCanary) UpdateChannel.DAILY_NIGHTLY else UpdateChannel.STABLE
            val releaseResult =
                if (targetChannel == UpdateChannel.DAILY_NIGHTLY) {
                    Updater.getLatestCanaryReleaseInfo()
                } else {
                    Updater.getLatestReleaseInfo()
                }
            releaseResult.onSuccess { release ->
                val versionName =
                    if (targetChannel == UpdateChannel.DAILY_NIGHTLY) {
                        Updater.getCanaryReleaseVersionName(release)
                    } else {
                        Updater.getReleaseVersionName(release)
                    }
                if (Updater.isUpdateAvailable(versionName, BuildConfig.VERSION_NAME)) {
                    latestUpdateChannel = targetChannel
                    latestImageUrl = release.imageUrl
                    releaseNotes = release.body
                    latestVersionName = versionName
                }
            }
        }
        UpdateNotificationManager.checkForUpdates(context)
    }

    LaunchedEffect(latestVersionName, latestUpdateChannel, updateChannel, splashDone) {
        val isCanary =
            BuildConfig.VERSION_NAME.startsWith("canary.") ||
                BuildConfig.NIGHTLY_BUILD_HASH.isNotBlank()
        val expectedChannel = if (isCanary) UpdateChannel.DAILY_NIGHTLY else UpdateChannel.STABLE
        if (
            splashDone &&
            latestUpdateChannel == expectedChannel &&
            Updater.isUpdateAvailable(latestVersionName, BuildConfig.VERSION_NAME)
        ) {
            bottomSheetPageState.show(updateSheetContent)
        }
    }

    var showStarDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(3000.milliseconds)

        val (newCount, hasPressed, remindAfter) =
            withContext(Dispatchers.IO) {
                val current = context.dataStore[LaunchCountKey] ?: 0
                val updated = current + 1
                context.dataStore.edit { prefs ->
                    prefs[LaunchCountKey] = updated
                }
                val hp = context.dataStore[HasPressedStarKey] ?: false
                val ra = context.dataStore[RemindAfterKey] ?: 3
                Triple(updated, hp, ra)
            }

        if (!hasPressed && newCount >= remindAfter) {
            var waited = 0L
            val waitStep = 500L
            val maxWait = 30_000L
            while (bottomSheetPageState.isVisible && waited < maxWait) {
                delay(waitStep.milliseconds)
                waited += waitStep
            }
            showStarDialog = true
        }
    }

    if (showStarDialog) {
        val deferStarPrompt: () -> Unit = {
            coroutineScope.launch {
                try {
                    val launch = withContext(Dispatchers.IO) { context.dataStore[LaunchCountKey] ?: 0 }
                    withContext(Dispatchers.IO) {
                        context.dataStore.edit { prefs ->
                            prefs[RemindAfterKey] = launch + 20
                        }
                    }
                } catch (e: Exception) {
                    reportException(e)
                } finally {
                    showStarDialog = false
                }
            }
        }

        StarDialog(
            onDismissRequest = deferStarPrompt,
            onSupport = {
                coroutineScope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            context.dataStore.edit { prefs ->
                                prefs[HasPressedStarKey] = true
                                prefs[RemindAfterKey] = Int.MAX_VALUE
                            }
                        }
                    } catch (e: Exception) {
                        reportException(e)
                    } finally {
                        showStarDialog = false
                    }
                }
            },
            onLater = deferStarPrompt,
        )
    }

    BottomSheetMenu(
        state = menuState,
        modifier = Modifier.fillMaxSize(),
    )

    BottomSheetPage(
        state = bottomSheetPageState,
        modifier = Modifier.align(Alignment.BottomCenter),
    )

    var sharedSong by remember { mutableStateOf<SongItem?>(null) }

    sharedSong?.let { song ->
        playerConnection?.let {
            Dialog(
                onDismissRequest = { sharedSong = null },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                Surface(
                    modifier = Modifier.padding(24.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = AlertDialogDefaults.containerColor,
                    tonalElevation = AlertDialogDefaults.TonalElevation,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        YouTubeSongMenu(
                            song = song,
                            navController = navController,
                            onDismiss = { sharedSong = null },
                        )
                    }
                }
            }
        }
    }

    NetworkStatusBanner(
        state = networkBannerState,
        modifier =
            Modifier
                .align(Alignment.TopCenter)
                .padding(
                    top = if (shouldShowTopBar) topInset + AppBarHeight + 8.dp else topInset + 8.dp,
                    start = 16.dp,
                    end = 16.dp,
                ).zIndex(10f),
    )

    DownloadBatchSummaryPopup(
        state = downloadPopupState,
        onOpenDownloads = {
            val currentState = downloadPopupState
            if (currentState is DownloadPopupState.Summary) {
                downloadUtil.dismissBatchSummary()
            }
            val route =
                when (currentState) {
                    is DownloadPopupState.Active -> "auto_playlist/downloaded?tab=progress"
                    is DownloadPopupState.Summary ->
                        if (currentState.summary.failed > 0) {
                            "auto_playlist/downloaded?tab=progress"
                        } else {
                            "auto_playlist/downloaded"
                        }
                    null -> "auto_playlist/downloaded"
                }
            navController.navigate(route) {
                launchSingleTop = true
            }
        },
        onCancelDownloads = {
            val idsToCancel = activeDownloadIds.toList()
            if (idsToCancel.isNotEmpty()) {
                activeSessionDismissed = true
                sendRemoveDownloads(context, idsToCancel)
            }
        },
        onDismiss = {
            when (downloadPopupState) {
                is DownloadPopupState.Active -> activeSessionDismissed = true
                is DownloadPopupState.Summary -> downloadUtil.dismissBatchSummary()
                null -> Unit
            }
        },
        modifier =
            Modifier
                .align(Alignment.TopCenter)
                .zIndex(11f),
    )

    pendingBackupRestoreUri?.let { uri ->
        BackupRestoreFromIntentDialog(
            uri = uri,
            onDismiss = onDismissBackupRestore,
        )
    }
}

@Composable
private fun BackupRestoreFromIntentDialog(
    uri: Uri,
    onDismiss: () -> Unit,
    viewModel: BackupRestoreViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(BackupCategory.entries.toSet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.restore), null) },
        title = { Text(stringResource(R.string.restore_options_title)) },
        text = {
            Column {
                BackupCategory.entries.forEach { category ->
                    val isChecked = category in selected
                    val labelRes =
                        when (category) {
                            BackupCategory.LIBRARY -> R.string.backup_category_library
                            BackupCategory.ACCOUNT -> R.string.backup_category_account
                            BackupCategory.SETTINGS -> R.string.backup_category_settings
                        }
                    val descRes =
                        when (category) {
                            BackupCategory.LIBRARY -> R.string.backup_category_library_desc
                            BackupCategory.ACCOUNT -> R.string.backup_category_account_desc
                            BackupCategory.SETTINGS -> R.string.backup_category_settings_desc
                        }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = Color.Transparent,
                        onClick = {
                            selected = if (isChecked) selected - category else selected + category
                        },
                    ) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 72.dp)
                                    .padding(horizontal = 4.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(descRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    selected = if (checked) selected + category else selected - category
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    viewModel.restore(context, uri, selected)
                },
                enabled = selected.isNotEmpty(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.action_restore))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

private fun Download.isActiveDownload(): Boolean =
    state == Download.STATE_QUEUED ||
        state == Download.STATE_DOWNLOADING ||
        state == Download.STATE_RESTARTING
