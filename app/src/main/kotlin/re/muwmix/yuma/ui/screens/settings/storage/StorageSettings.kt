/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package re.muwmix.yuma.ui.screens.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import re.muwmix.yuma.ui.component.YumaPopupSheet
import re.muwmix.yuma.ui.screens.settings.components.YumaSettingsScaffold
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.datasource.cache.Cache
import androidx.navigation.NavController
import coil3.annotation.ExperimentalCoilApi
import coil3.imageLoader
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.MaxCanvasCacheSizeKey
import re.muwmix.yuma.constants.MaxImageCacheSizeKey
import re.muwmix.yuma.constants.MaxSongCacheSizeKey
import re.muwmix.yuma.constants.SmartTrimmerKey
import re.muwmix.yuma.constants.SongCacheQuality
import re.muwmix.yuma.constants.SongCacheQualityKey
import re.muwmix.yuma.di.CanvasCache
import re.muwmix.yuma.extensions.directorySizeBytes
import re.muwmix.yuma.extensions.tryOrNull
import re.muwmix.yuma.storage.StorageFolderKind
import re.muwmix.yuma.storage.StorageLocationKind
import re.muwmix.yuma.storage.StorageLocationRepository
import re.muwmix.yuma.ui.component.ActionPromptDialog
import re.muwmix.yuma.ui.component.IconButton
import re.muwmix.yuma.ui.component.ListPreference
import re.muwmix.yuma.ui.component.PreferenceEntry
import re.muwmix.yuma.ui.component.PreferenceGroup
import re.muwmix.yuma.ui.component.PreferenceGroupTitle
import re.muwmix.yuma.ui.component.SwitchPreference
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.player.CanvasArtworkPlaybackCache
import re.muwmix.yuma.ui.utils.backToMain
import re.muwmix.yuma.ui.utils.formatFileSize
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference
import re.muwmix.yuma.storage.StorageCacheClearUiKind
import re.muwmix.yuma.storage.StorageCacheClearUiModel
import re.muwmix.yuma.storage.StorageFolderUiModel
import re.muwmix.yuma.storage.StorageLocationUiModel
import re.muwmix.yuma.storage.StorageLocationUiOptions
import re.muwmix.yuma.storage.StorageMigrationUiModel
import re.muwmix.yuma.storage.StorageMigrationUiPhase
import re.muwmix.yuma.storage.StorageSettingsScreenState
import re.muwmix.yuma.storage.StorageSettingsViewModel
import re.muwmix.yuma.ui.settings.SettingsDimensions

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface StorageSettingsEntryPoint {
    @CanvasCache
    fun canvasCache(): Cache
}

@OptIn(ExperimentalCoilApi::class, ExperimentalMaterial3Api::class)
@Composable
fun StorageSettings(
    navController: NavController,
    viewModel: StorageSettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val imageDiskCache = context.imageLoader.diskCache ?: return
    val playerCache = LocalPlayerConnection.current?.service?.playerCache ?: return
    val downloadCache = LocalPlayerConnection.current?.service?.downloadCache ?: return
    val canvasCache =
        remember(context) {
            runCatching {
                EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    StorageSettingsEntryPoint::class.java,
                ).canvasCache()
            }.getOrNull()
        }
    val screenState by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel, context) {
        viewModel.effects.collect { effect ->
            snackbarHostState.currentSnackbarData?.dismiss()
            if (effect.restartApp) {
                snackbarHostState.showSnackbar(
                    message = context.getString(effect.messageResId),
                    duration = SnackbarDuration.Indefinite,
                )
            } else {
                snackbarHostState.showSnackbar(context.getString(effect.messageResId))
            }
        }
    }

    val downloadCacheDir =
        remember(context) {
            StorageLocationRepository.cacheDirectory(context, StorageFolderKind.DOWNLOADS)
        }
    val playerCacheDir =
        remember(context) {
            StorageLocationRepository.cacheDirectory(context, StorageFolderKind.SONG_CACHE)
        }
    val canvasCacheDir =
        remember(context) {
            StorageLocationRepository.cacheDirectory(context, StorageFolderKind.CANVAS_CACHE)
        }
    val cacheSizeValues =
        remember {
            listOf(0, 128, 256, 512, 1024, 2048, 4096, 8192)
        }
    val cacheSizeValuesWithUnlimited =
        remember {
            cacheSizeValues + (-1)
        }
    val canvasCacheSizeValues =
        remember {
            listOf(0, 64, 128, 256, 512, 1024, 2048, 4096, 8192, -1)
        }

    val (smartTrimmer, onSmartTrimmerChange) =
        rememberPreference(
            key = SmartTrimmerKey,
            defaultValue = false,
        )
    val (maxImageCacheSize, onMaxImageCacheSizeChange) =
        rememberPreference(
            key = MaxImageCacheSizeKey,
            defaultValue = 512,
        )
    val (maxSongCacheSize, onMaxSongCacheSizeChange) =
        rememberPreference(
            key = MaxSongCacheSizeKey,
            defaultValue = 1024,
        )
    val (songCacheQuality, onSongCacheQualityChange) =
        rememberEnumPreference(
            key = SongCacheQualityKey,
            defaultValue = SongCacheQuality.SAME_AS_STREAMING,
        )
    val (maxCanvasCacheSize, onMaxCanvasCacheSizeChange) =
        rememberPreference(
            key = MaxCanvasCacheSizeKey,
            defaultValue = CanvasArtworkPlaybackCache.DEFAULT_MAX_SIZE_MEGABYTES,
        )
    var clearCacheDialog by remember { mutableStateOf(false) }
    var clearDownloads by remember { mutableStateOf(false) }
    var clearImageCacheDialog by remember { mutableStateOf(false) }
    var clearCanvasCacheDialog by remember { mutableStateOf(false) }
    var imageCacheSize by remember { mutableLongStateOf(0L) }
    var playerCacheSize by remember { mutableLongStateOf(0L) }
    var downloadCacheSize by remember { mutableLongStateOf(0L) }
    var canvasCacheBytes by remember { mutableLongStateOf(0L) }
    val isCacheClearInProgress =
        (screenState as? StorageSettingsScreenState.Success)
            ?.model
            ?.cacheClear != null

    val maxImageCacheSizeBytes =
        if (maxImageCacheSize > 0) {
            cacheSizeMegabytesToBytes(maxImageCacheSize)
        } else {
            0L
        }
    val imageCacheProgress by animateFloatAsState(
        targetValue =
            if (maxImageCacheSizeBytes > 0) {
                (imageCacheSize.toFloat() / maxImageCacheSizeBytes).coerceIn(0f, 1f)
            } else {
                0f
            },
        label = "imageCacheProgress",
    )
    val maxSongCacheSizeBytes =
        if (maxSongCacheSize > 0) {
            cacheSizeMegabytesToBytes(maxSongCacheSize)
        } else {
            0L
        }
    val playerCacheProgress by animateFloatAsState(
        targetValue =
            if (maxSongCacheSizeBytes > 0) {
                (playerCacheSize.toFloat() / maxSongCacheSizeBytes).coerceIn(0f, 1f)
            } else {
                0f
            },
        label = "playerCacheProgress",
    )
    val canvasCacheProgress by animateFloatAsState(
        targetValue =
            if (maxCanvasCacheSize > 0) {
                val maxCanvasCacheSizeBytes = cacheSizeMegabytesToBytes(maxCanvasCacheSize)
                (canvasCacheBytes.toFloat() / maxCanvasCacheSizeBytes).coerceIn(0f, 1f)
            } else {
                0f
            },
        label = "canvasCacheProgress",
    )
    val isSmartTrimmerAvailable = maxImageCacheSize != 0 || maxSongCacheSize != 0

    LaunchedEffect(isSmartTrimmerAvailable) {
        if (!isSmartTrimmerAvailable && smartTrimmer) onSmartTrimmerChange(false)
    }
    LaunchedEffect(maxImageCacheSize) {
        if (maxImageCacheSize == 0) {
            viewModel.clearImageCache(showFeedback = false)
        }
    }
    LaunchedEffect(maxSongCacheSize) {
        if (maxSongCacheSize == 0) {
            viewModel.clearSongCache(showFeedback = false)
        }
    }
    LaunchedEffect(maxCanvasCacheSize) {
        CanvasArtworkPlaybackCache.setMaxSize(maxCanvasCacheSize)
        if (maxCanvasCacheSize == 0) {
            viewModel.clearCanvasCache(showFeedback = false)
        }
    }
    LaunchedEffect(imageDiskCache, isCacheClearInProgress) {
        if (isCacheClearInProgress) return@LaunchedEffect
        while (isActive) {
            imageCacheSize =
                withContext(Dispatchers.IO) {
                    tryOrNull { imageDiskCache.size } ?: 0L
                }
            delay(StorageRefreshIntervalMillis)
        }
    }
    LaunchedEffect(playerCache, playerCacheDir, isCacheClearInProgress) {
        if (isCacheClearInProgress) return@LaunchedEffect
        while (isActive) {
            playerCacheSize =
                withContext(Dispatchers.IO) {
                    val cacheSpace = tryOrNull { playerCache.cacheSpace } ?: 0L
                    if (cacheSpace == 0L) playerCacheDir.directorySizeBytes() else cacheSpace
                }
            delay(StorageRefreshIntervalMillis)
        }
    }
    LaunchedEffect(downloadCache, downloadCacheDir, isCacheClearInProgress) {
        if (isCacheClearInProgress) return@LaunchedEffect
        while (isActive) {
            downloadCacheSize =
                withContext(Dispatchers.IO) {
                    val cacheSpace = tryOrNull { downloadCache.cacheSpace } ?: 0L
                    if (cacheSpace == 0L) downloadCacheDir.directorySizeBytes() else cacheSpace
                }
            delay(StorageRefreshIntervalMillis)
        }
    }
    LaunchedEffect(canvasCache, canvasCacheDir, isCacheClearInProgress) {
        if (isCacheClearInProgress) return@LaunchedEffect
        while (isActive) {
            canvasCacheBytes =
                withContext(Dispatchers.IO) {
                    val cacheSpace = tryOrNull { canvasCache?.cacheSpace } ?: 0L
                    if (cacheSpace == 0L) canvasCacheDir.directorySizeBytes() else cacheSpace
                }
            delay(StorageRefreshIntervalMillis)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        YumaSettingsScaffold(
            title = { Text(stringResource(R.string.storage)) },
        onBackClick = navController::navigateUp,
        onBackLongClick = navController::backToMain,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier =
                    Modifier
                        .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom))
                        .padding(SettingsDimensions.ScreenHorizontalPadding),
            )
        },
    ) {
        StorageBreakdownCard(
            downloadBytes = downloadCacheSize,
            songCacheBytes = playerCacheSize,
            imageCacheBytes = imageCacheSize,
            canvasCacheBytes = canvasCacheBytes,
        )

        Spacer(modifier = Modifier.height(SettingsDimensions.SectionSpacing))

        StorageFolderSection(
                state = screenState,
                smartTrimmer = smartTrimmer,
                isSmartTrimmerAvailable = isSmartTrimmerAvailable,
                onSmartTrimmerChange = onSmartTrimmerChange,
                onSelectFolder = viewModel::openStorageLocationPicker,
            )

            PreferenceGroupTitle(title = stringResource(R.string.downloaded_songs))
            StorageClearButton(
                label = if (downloadCacheSize > 0L) {
                    "${stringResource(R.string.clear_all_downloads)} (${formatFileSize(downloadCacheSize)})"
                } else {
                    stringResource(R.string.clear_all_downloads)
                },
                enabled = downloadCacheSize > 0L && !isCacheClearInProgress,
                onClick = { clearDownloads = true },
            )
            Spacer(modifier = Modifier.height(SettingsDimensions.SectionSpacing))

            if (clearDownloads) {
                ActionPromptDialog(
                    title = stringResource(R.string.clear_all_downloads),
                    onDismiss = { clearDownloads = false },
                    onConfirm = {
                        viewModel.clearDownloads()
                        clearDownloads = false
                    },
                    onCancel = { clearDownloads = false },
                    content = {
                        Text(text = stringResource(R.string.clear_downloads_dialog))
                    },
                )
            }

            PreferenceGroup(title = stringResource(R.string.song_cache)) {
                item {
                    ListPreference(
                        title = { Text(stringResource(R.string.max_song_cache_size)) },
                        description =
                            if (maxSongCacheSize == -1) {
                                stringResource(R.string.size_used, formatFileSize(playerCacheSize))
                            } else {
                                stringResource(
                                    R.string.storage_size_ratio,
                                    formatFileSize(playerCacheSize),
                                    formatFileSize(maxSongCacheSizeBytes),
                                )
                            },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_music),
                                contentDescription = null,
                            )
                        },
                        selectedValue = maxSongCacheSize,
                        values = cacheSizeValuesWithUnlimited,
                        valueText = {
                            when (it) {
                                0 -> stringResource(R.string.disable)
                                -1 -> stringResource(R.string.unlimited)
                                else -> formatFileSize(cacheSizeMegabytesToBytes(it))
                            }
                        },
                        onValueSelected = onMaxSongCacheSizeChange,
                    )
                }
                item(visible = maxSongCacheSize > 0) {
                    CacheUsagePreference(progress = playerCacheProgress)
                }
                item(visible = maxSongCacheSize != 0) {
                    val songCacheQualityLabel: @Composable (SongCacheQuality) -> String = { quality ->
                        when (quality) {
                            SongCacheQuality.SAME_AS_STREAMING -> stringResource(R.string.song_cache_quality_same)
                            SongCacheQuality.LOW -> stringResource(R.string.song_cache_quality_low)
                            SongCacheQuality.HIGH -> stringResource(R.string.song_cache_quality_high)
                            SongCacheQuality.HIGHEST -> stringResource(R.string.song_cache_quality_highest)
                            SongCacheQuality.FLAC_CD -> stringResource(R.string.song_cache_quality_flac_cd)
                            SongCacheQuality.FLAC_HI_RES -> stringResource(R.string.song_cache_quality_flac_hi_res)
                            SongCacheQuality.FLAC_MAX -> stringResource(R.string.song_cache_quality_flac_max)
                        }
                    }
                    ListPreference(
                        title = { Text(stringResource(R.string.song_cache_quality)) },
                        description = songCacheQualityLabel(songCacheQuality),
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_music),
                                contentDescription = null,
                            )
                        },
                        selectedValue = songCacheQuality,
                        values = SongCacheQuality.entries,
                        valueText = { quality -> songCacheQualityLabel(quality) },
                        onValueSelected = onSongCacheQualityChange,
                    )
                }
            }
            Spacer(modifier = Modifier.height(SettingsDimensions.SpaceS))
            StorageClearButton(
                label = stringResource(R.string.clear_song_cache),
                enabled = playerCacheSize > 0L && !isCacheClearInProgress,
                onClick = { clearCacheDialog = true },
            )
            Spacer(modifier = Modifier.height(SettingsDimensions.SectionSpacing))

            if (clearCacheDialog) {
                ActionPromptDialog(
                    title = stringResource(R.string.clear_song_cache),
                    onDismiss = { clearCacheDialog = false },
                    onConfirm = {
                        viewModel.clearSongCache()
                        clearCacheDialog = false
                    },
                    onCancel = { clearCacheDialog = false },
                    content = {
                        Text(text = stringResource(R.string.clear_song_cache_dialog))
                    },
                )
            }

            PreferenceGroup(title = stringResource(R.string.image_cache)) {
                item {
                    ListPreference(
                        title = { Text(stringResource(R.string.max_image_cache_size)) },
                        description =
                            when {
                                maxImageCacheSize < 0 -> {
                                    stringResource(R.string.size_used, formatFileSize(imageCacheSize))
                                }

                                maxImageCacheSize > 0 -> {
                                    stringResource(
                                        R.string.storage_size_ratio,
                                        formatFileSize(imageCacheSize),
                                        formatFileSize(maxImageCacheSizeBytes),
                                    )
                                }

                                else -> {
                                    stringResource(R.string.disable)
                                }
                            },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.image),
                                contentDescription = null,
                            )
                        },
                        selectedValue = maxImageCacheSize,
                        values = cacheSizeValuesWithUnlimited,
                        valueText = {
                            when (it) {
                                0 -> stringResource(R.string.disable)
                                -1 -> stringResource(R.string.unlimited)
                                else -> formatFileSize(cacheSizeMegabytesToBytes(it))
                            }
                        },
                        onValueSelected = onMaxImageCacheSizeChange,
                    )
                }
                item(visible = maxImageCacheSize > 0) {
                    CacheUsagePreference(progress = imageCacheProgress)
                }
            }
            Spacer(modifier = Modifier.height(SettingsDimensions.SpaceS))
            StorageClearButton(
                label = stringResource(R.string.clear_image_cache),
                enabled = imageCacheSize > 0L && !isCacheClearInProgress,
                onClick = { clearImageCacheDialog = true },
            )
            Spacer(modifier = Modifier.height(SettingsDimensions.SectionSpacing))

            if (clearImageCacheDialog) {
                ActionPromptDialog(
                    title = stringResource(R.string.clear_image_cache),
                    onDismiss = { clearImageCacheDialog = false },
                    onConfirm = {
                        viewModel.clearImageCache()
                        clearImageCacheDialog = false
                    },
                    onCancel = { clearImageCacheDialog = false },
                    content = {
                        Text(text = stringResource(R.string.clear_image_cache_dialog))
                    },
                )
            }

            PreferenceGroup(title = stringResource(R.string.canvas_cache)) {
                item {
                    ListPreference(
                        title = { Text(stringResource(R.string.max_cache_size)) },
                        description =
                            when {
                                maxCanvasCacheSize < 0 -> {
                                    stringResource(R.string.size_used, formatFileSize(canvasCacheBytes))
                                }

                                maxCanvasCacheSize > 0 -> {
                                    stringResource(
                                        R.string.storage_size_ratio,
                                        formatFileSize(canvasCacheBytes),
                                        formatFileSize(cacheSizeMegabytesToBytes(maxCanvasCacheSize)),
                                    )
                                }

                                else -> {
                                    stringResource(R.string.disable)
                                }
                            },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.motion_photos_on),
                                contentDescription = null,
                            )
                        },
                        selectedValue = maxCanvasCacheSize,
                        values = canvasCacheSizeValues,
                        valueText = {
                            when (it) {
                                0 -> stringResource(R.string.disable)
                                -1 -> stringResource(R.string.unlimited)
                                else -> formatFileSize(cacheSizeMegabytesToBytes(it))
                            }
                        },
                        onValueSelected = onMaxCanvasCacheSizeChange,
                    )
                }
                item(visible = maxCanvasCacheSize > 0) {
                    CacheUsagePreference(progress = canvasCacheProgress)
                }
            }
            Spacer(modifier = Modifier.height(SettingsDimensions.SpaceS))
            StorageClearButton(
                label = stringResource(R.string.clear_canvas_cache),
                enabled = canvasCacheBytes > 0L && !isCacheClearInProgress,
                onClick = { clearCanvasCacheDialog = true },
            )

            if (clearCanvasCacheDialog) {
                ActionPromptDialog(
                    title = stringResource(R.string.clear_canvas_cache),
                    onDismiss = { clearCanvasCacheDialog = false },
                    onConfirm = {
                        viewModel.clearCanvasCache()
                        clearCanvasCacheDialog = false
                    },
                    onCancel = { clearCanvasCacheDialog = false },
                    content = {
                        Text(text = stringResource(R.string.clear_canvas_cache_dialog))
                    },
                )
            }
        }

    val successState = screenState as? StorageSettingsScreenState.Success
    StorageLocationPickerSheet(
        visible = successState?.model?.picker?.visible == true,
        options = successState?.model?.storageOptions,
        selectedOptionId = successState?.model?.picker?.selectedOptionId ?: successState?.model?.folder?.selectedOptionId ?: "",
        onOptionSelected = viewModel::chooseStorageLocation,
        onDismiss = viewModel::dismissStorageLocationPicker,
        onConfirm = viewModel::applyStorageLocationSelection,
    )
    successState?.model?.migration?.let { migration ->
        StorageMigrationProgressDialog(migration = migration)
    }
    successState?.model?.cacheClear?.let { cacheClear ->
        StorageCacheClearProgressDialog(cacheClear = cacheClear)
    }
    }
}

@Composable
private fun StorageFolderSection(
    state: StorageSettingsScreenState,
    smartTrimmer: Boolean,
    isSmartTrimmerAvailable: Boolean,
    onSmartTrimmerChange: (Boolean) -> Unit,
    onSelectFolder: () -> Unit,
) {
    PreferenceGroup(title = stringResource(R.string.storage_folder)) {
        when (state) {
            StorageSettingsScreenState.Loading -> {
                item {
                    PreferenceEntry(
                        title = { Text(stringResource(R.string.storage_folder_pick)) },
                        description = stringResource(R.string.please_wait),
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.snippet_folder),
                                contentDescription = null,
                            )
                        },
                        isEnabled = false,
                    )
                }
            }

            StorageSettingsScreenState.Empty -> Unit

            is StorageSettingsScreenState.Error -> {
                item {
                    PreferenceEntry(
                        title = { Text(stringResource(R.string.storage_folder_pick)) },
                        description = stringResource(state.messageResId),
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.error),
                                contentDescription = null,
                            )
                        },
                        onClick = onSelectFolder,
                    )
                }
            }

            is StorageSettingsScreenState.Success -> {
                item {
                    StorageFolderPreference(
                        folder = state.model.folder,
                        onSelectFolder = onSelectFolder,
                    )
                }
            }
        }

        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.smart_trimmer)) },
                description = stringResource(R.string.smart_trimmer_description),
                checked = smartTrimmer && isSmartTrimmerAvailable,
                onCheckedChange = onSmartTrimmerChange,
                isEnabled = isSmartTrimmerAvailable,
            )
        }
    }
}

@Composable
private fun StorageFolderPreference(
    folder: StorageFolderUiModel,
    onSelectFolder: () -> Unit,
) {
    PreferenceEntry(
        title = { Text(storageLocationTitle(folder.kind, folder.volumeLabel)) },
        description = stringResource(R.string.storage_location_free, formatFileSize(folder.availableBytes)),
        icon = {
            Icon(
                painter = painterResource(R.drawable.snippet_folder),
                contentDescription = null,
            )
        },
        onClick = onSelectFolder,
    )
}

@Composable
private fun StorageMigrationProgressDialog(migration: StorageMigrationUiModel) {
    val progress = migration.percent / 100f
    val progressText =
        when (migration.phase) {
            StorageMigrationUiPhase.CACHE -> stringResource(R.string.storage_migration_cache_progress, migration.percent)
            StorageMigrationUiPhase.DOWNLOADS -> stringResource(R.string.storage_migration_downloads_progress, migration.percent)
        }

    BasicAlertDialog(
        onDismissRequest = {},
        modifier = Modifier.padding(24.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                modifier =
                    Modifier
                        .size(280.dp)
                        .padding(24.dp),
            ) {
                CircularWavyProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.size(64.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = progressText,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.storage_migration_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun StorageCacheClearProgressDialog(cacheClear: StorageCacheClearUiModel) {
    val progress = (cacheClear.percent / 100f).coerceIn(0f, 1f)
    val progressText =
        when (cacheClear.kind) {
            StorageCacheClearUiKind.SONGS -> stringResource(R.string.storage_clear_song_cache_progress, cacheClear.percent)
            StorageCacheClearUiKind.DOWNLOADS -> stringResource(R.string.storage_clear_downloads_progress, cacheClear.percent)
            StorageCacheClearUiKind.IMAGES -> stringResource(R.string.storage_clear_image_cache_progress, cacheClear.percent)
            StorageCacheClearUiKind.CANVAS -> stringResource(R.string.storage_clear_canvas_cache_progress, cacheClear.percent)
        }

    BasicAlertDialog(
        onDismissRequest = {},
        modifier = Modifier.padding(24.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                modifier =
                    Modifier
                        .size(280.dp)
                        .padding(24.dp),
            ) {
                CircularWavyProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.size(64.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = progressText,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.storage_cache_clear_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun StorageLocationPickerSheet(
    visible: Boolean,
    options: StorageLocationUiOptions?,
    selectedOptionId: String,
    onOptionSelected: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val currentOptionId = options?.firstOrNull { option -> option.isSelected }?.id
    val canApplySelection = currentOptionId != selectedOptionId

    YumaPopupSheet(
        visible = visible && options != null,
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(R.string.storage_location_sheet_title),
                style = MaterialTheme.typography.headlineSmall,
            )

            if (options != null) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    for (index in 0 until options.size) {
                        val option = options[index]
                        StorageLocationOptionRow(
                            option = option,
                            selected = option.id == selectedOptionId,
                            onClick = { onOptionSelected(option.id) },
                        )
                    }
                }
            }

            YumaButton(
                onClick = onConfirm,
                variant = YumaButtonVariant.Primary,
                enabled = canApplySelection,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
            ) {
                Text(stringResource(R.string.storage_location_apply))
            }
        }
    }
}

@Composable
private fun StorageLocationOptionRow(
    option: StorageLocationUiModel,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val containerColor =
        if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
    val contentColor =
        if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        }

    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.large,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                horizontal = SettingsDimensions.BottomSheetOptionPaddingH,
                vertical = SettingsDimensions.BottomSheetOptionPaddingV,
            ),
        ) {
            Icon(
                painter = painterResource(R.drawable.storage),
                contentDescription = null,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(18.dp))
            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = storageLocationTitle(option.kind, option.volumeLabel),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.storage_location_free, formatFileSize(option.availableBytes)),
                    style = MaterialTheme.typography.bodyMedium,
                    color =
                        if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
            }
            if (selected) {
                Spacer(Modifier.width(16.dp))
                Icon(
                    painter = painterResource(R.drawable.check),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun storageLocationTitle(
    kind: StorageLocationKind,
    volumeLabel: String?,
): String =
    when (kind) {
        StorageLocationKind.INTERNAL -> {
            stringResource(R.string.storage_location_internal)
        }

        StorageLocationKind.REMOVABLE -> {
            volumeLabel
                ?.let { label -> stringResource(R.string.storage_location_removable_named, label) }
                ?: stringResource(R.string.storage_location_removable)
        }
    }

@Composable
private fun CacheUsagePreference(progress: Float) {
    val percentage = stringResource(R.string.percentage_format, (progress * 100).toInt())
    PreferenceEntry(
        title = {
            Text(stringResource(R.string.size_used, percentage))
        },
        content = {
            Spacer(Modifier.padding(top = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearWavyProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
        },
    )
}

@Composable
private fun StorageClearButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    YumaButton(
        onClick = onClick,
        variant = YumaButtonVariant.Destructive,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsDimensions.SegmentedGroupHorizontalPadding),
    ) {
        Icon(
            painter = painterResource(R.drawable.delete),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Text(text = label)
    }
}

private data class StorageBreakdownSegment(
    val label: String,
    val bytes: Long,
    val color: Color,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StorageBreakdownCard(
    downloadBytes: Long,
    songCacheBytes: Long,
    imageCacheBytes: Long,
    canvasCacheBytes: Long,
) {
    val colors = LocalYumaColors.current
    val shape = RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge)
    val totalBytes = downloadBytes + songCacheBytes + imageCacheBytes + canvasCacheBytes
    val segments = listOf(
        StorageBreakdownSegment(
            label = stringResource(R.string.downloaded_songs),
            bytes = downloadBytes,
            color = MaterialTheme.colorScheme.primary,
        ),
        StorageBreakdownSegment(
            label = stringResource(R.string.song_cache),
            bytes = songCacheBytes,
            color = MaterialTheme.colorScheme.secondary,
        ),
        StorageBreakdownSegment(
            label = stringResource(R.string.image_cache),
            bytes = imageCacheBytes,
            color = MaterialTheme.colorScheme.tertiary,
        ),
        StorageBreakdownSegment(
            label = stringResource(R.string.canvas_cache),
            bytes = canvasCacheBytes,
            color = MaterialTheme.colorScheme.primary.copy(alpha = SettingsDimensions.AlphaLow),
        ),
    )
    val activeSegments = segments.filter { it.bytes > 0L }

    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsDimensions.SegmentedGroupHorizontalPadding)
            .padding(end = shadowPad, bottom = shadowPad)
            .yumaHardShadow(
                shape = shape,
                enabled = tokens.hardShadowEnabled,
                offsetX = 2.dp,
                offsetY = 2.dp,
            )
            .yumaGlassCard(
                shape = shape,
                backgroundColor = colors.glassBackground,
                borderColor = colors.glassBorder,
                position = YumaSegmentPosition.Single,
            )
            .clip(shape)
            .padding(SettingsDimensions.SpaceL),
        verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceM),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.storage),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
            )
            Text(
                text = formatFileSize(totalBytes),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            if (totalBytes > 0L && activeSegments.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    activeSegments.forEach { segment ->
                        val fraction = (segment.bytes.toFloat() / totalBytes.toFloat()).coerceAtLeast(0.02f)
                        Box(
                            modifier = Modifier
                                .weight(fraction)
                                .fillMaxHeight()
                                .background(segment.color),
                        )
                    }
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceM),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceXS),
        ) {
            segments.forEach { segment ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(segment.color),
                    )
                    Text(
                        text = "${segment.label}: ${formatFileSize(segment.bytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
}

private const val StorageRefreshIntervalMillis = 500L
private const val CacheSizeBytesPerMegabyte = 1024L * 1024L

private fun cacheSizeMegabytesToBytes(sizeMegabytes: Int): Long = sizeMegabytes.toLong().coerceAtLeast(0L) * CacheSizeBytesPerMegabyte
