/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.onboarding

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import re.muwmix.yuma.R
import re.muwmix.yuma.onboarding.OnboardingCommunityActionUiModel
import re.muwmix.yuma.onboarding.OnboardingEvent
import re.muwmix.yuma.onboarding.OnboardingPageId
import re.muwmix.yuma.onboarding.OnboardingPermissionAction
import re.muwmix.yuma.onboarding.OnboardingScreenState
import re.muwmix.yuma.onboarding.OnboardingUiState
import re.muwmix.yuma.onboarding.OnboardingViewModel
import kotlinx.coroutines.launch
import re.muwmix.yuma.storage.BackupCategory
import re.muwmix.yuma.storage.BackupRestoreViewModel
import re.muwmix.yuma.ui.component.DefaultDialog
import re.muwmix.yuma.ui.component.RestoreOptionsDialog
import re.muwmix.yuma.ui.menu.LoadingScreen
import re.muwmix.yuma.ui.screens.onboarding.components.GlassBottomNavigation
import re.muwmix.yuma.ui.screens.onboarding.components.OnboardingContentMaxWidth
import re.muwmix.yuma.ui.screens.onboarding.pages.CommunityPage
import re.muwmix.yuma.ui.screens.onboarding.pages.CustomizationPage
import re.muwmix.yuma.ui.screens.onboarding.pages.PermissionsPage
import re.muwmix.yuma.ui.screens.onboarding.pages.WelcomePage
import re.muwmix.yuma.ui.theme.LocalArchiveTuneFontFamily
import re.muwmix.yuma.ui.theme.yumaGlassCard

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OnboardingRoute(
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = hiltViewModel(),
    backupViewModel: BackupRestoreViewModel = hiltViewModel(),
) {
    val state by viewModel.screenState.collectAsStateWithLifecycle()
    val backupRestoreProgress by backupViewModel.backupRestoreProgress.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val restoreInvalidFallback = stringResource(R.string.onboarding_restore_invalid)
    var showRestoreDialog by remember { mutableStateOf(false) }
    var showRestoreError by remember { mutableStateOf(false) }
    var restoreErrorMessage by remember { mutableStateOf("") }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var availableCategories by remember { mutableStateOf<Set<BackupCategory>>(emptySet()) }
    var selectedCategories by remember { mutableStateOf<Set<BackupCategory>>(emptySet()) }
    val restoreLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                coroutineScope.launch {
                    val validation = backupViewModel.validateBackup(context, uri)
                    if (!validation.isValid) {
                        restoreErrorMessage =
                            validation.errorMessage ?: restoreInvalidFallback
                        showRestoreError = true
                    } else {
                        availableCategories = validation.availableCategories
                        selectedCategories = validation.availableCategories
                        pendingRestoreUri = uri
                        showRestoreDialog = true
                    }
                }
            }
        }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            viewModel.onPermissionResult()
        }
    val settingsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            viewModel.onPermissionResult()
        }

    LaunchedEffect(context, viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is OnboardingEvent.RequestPermission -> {
                    permissionLauncher.launch(event.permission)
                }

                OnboardingEvent.OpenInstallPackagesSettings -> {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        val intent =
                            Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                "package:${context.packageName}".toUri(),
                            )
                        settingsLauncher.launch(intent)
                    }
                }

                is OnboardingEvent.OpenUri -> {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(event.url))
                    context.startActivity(intent)
                }
            }
        }
    }

    OnboardingScreen(
        state = state,
        onNext = viewModel::onNext,
        onBack = viewModel::onBack,
        onComplete = viewModel::complete,
        onPermissionAction = viewModel::onPermissionAction,
        onCommunityAction = viewModel::onCommunityAction,
        onRestoreBackup = {
            restoreLauncher.launch(arrayOf("application/octet-stream", "application/zip"))
        },
        modifier = modifier,
    )

    if (showRestoreError) {
        DefaultDialog(
            onDismiss = { showRestoreError = false },
            title = { Text(stringResource(R.string.restore_failed)) },
            buttons = {
                TextButton(
                    onClick = { showRestoreError = false },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        ) {
            Text(
                text = restoreErrorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showRestoreDialog) {
        val uri = pendingRestoreUri
        if (uri != null) {
            RestoreOptionsDialog(
                title = stringResource(R.string.restore_options_title),
                confirmLabel = stringResource(R.string.action_restore),
                availableCategories = availableCategories,
                selected = selectedCategories,
                onSelectionChanged = { selectedCategories = it },
                onConfirm = {
                    showRestoreDialog = false
                    pendingRestoreUri = null
                    backupViewModel.restore(context, uri, selectedCategories)
                },
                onDismiss = {
                    showRestoreDialog = false
                    pendingRestoreUri = null
                },
            )
        }
    }

    LoadingScreen(
        isVisible = backupRestoreProgress != null,
        value = backupRestoreProgress?.percent ?: 0,
        title = backupRestoreProgress?.title,
        stepText = backupRestoreProgress?.step,
        indeterminate = backupRestoreProgress?.indeterminate ?: false,
    )
}

@Composable
fun OnboardingScreen(
    state: OnboardingScreenState,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onComplete: () -> Unit,
    onPermissionAction: (OnboardingPermissionAction) -> Unit,
    onCommunityAction: (OnboardingCommunityActionUiModel) -> Unit,
    onRestoreBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
    ) { padding ->
        when (state) {
            OnboardingScreenState.Loading -> {
                LoadingContent(contentPadding = padding)
            }

            OnboardingScreenState.Empty -> {
                MessageContent(
                    title = stringResource(R.string.onboarding_empty_title),
                    subtitle = stringResource(R.string.onboarding_empty_subtitle),
                    actionLabel = stringResource(R.string.onboarding_finish),
                    onAction = onComplete,
                    contentPadding = padding,
                )
            }

            is OnboardingScreenState.Error -> {
                MessageContent(
                    title = stringResource(state.messageResId),
                    subtitle = stringResource(R.string.onboarding_empty_subtitle),
                    actionLabel = stringResource(R.string.onboarding_finish),
                    onAction = onComplete,
                    contentPadding = padding,
                )
            }

            is OnboardingScreenState.Success -> {
                OnboardingSuccessContent(
                    uiState = state.uiState,
                    onNext = onNext,
                    onBack = onBack,
                    onPermissionAction = onPermissionAction,
                    onCommunityAction = onCommunityAction,
                    onRestoreBackup = onRestoreBackup,
                    contentPadding = padding,
                )
            }
        }
    }
}

@Composable
private fun LoadingContent(contentPadding: PaddingValues) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        LoadingIndicator()
    }
}

@Composable
private fun MessageContent(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit,
    contentPadding: PaddingValues,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = OnboardingContentMaxWidth)
                    .yumaGlassCard(shape = RoundedCornerShape(28.dp))
                    .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                fontFamily = LocalArchiveTuneFontFamily.current,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = LocalArchiveTuneFontFamily.current,
                textAlign = TextAlign.Center,
            )
            YumaButton(
                onClick = onAction,
                variant = YumaButtonVariant.Primary,
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    text = actionLabel,
                    fontFamily = LocalArchiveTuneFontFamily.current,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun OnboardingSuccessContent(
    uiState: OnboardingUiState,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onPermissionAction: (OnboardingPermissionAction) -> Unit,
    onCommunityAction: (OnboardingCommunityActionUiModel) -> Unit,
    onRestoreBackup: () -> Unit,
    contentPadding: PaddingValues,
) {
    val pagerState =
        rememberPagerState(
            initialPage = uiState.currentPage,
            pageCount = { uiState.pages.size },
        )

    LaunchedEffect(uiState.currentPage, uiState.pages.size) {
        val targetPage = uiState.currentPage.coerceIn(0, uiState.pages.lastIndex)
        if (pagerState.currentPage != targetPage) {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(contentPadding),
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = false,
            beyondViewportPageCount = uiState.pages.size,
            key = { pageIndex -> uiState.pages[pageIndex].id },
            modifier = Modifier.weight(1f),
        ) { pageIndex ->
            when (uiState.pages[pageIndex].id) {
                OnboardingPageId.WELCOME -> {
                    WelcomePage(
                        uiState = uiState,
                        pageIndex = pageIndex,
                        onRestoreBackup = onRestoreBackup,
                    )
                }

                OnboardingPageId.PERMISSIONS -> {
                    PermissionsPage(
                        uiState = uiState,
                        pageIndex = pageIndex,
                        onPermissionAction = onPermissionAction,
                    )
                }

                OnboardingPageId.CUSTOMIZATION -> {
                    CustomizationPage(
                        uiState = uiState,
                        pageIndex = pageIndex,
                    )
                }

                OnboardingPageId.COMMUNITY -> {
                    CommunityPage(
                        uiState = uiState,
                        pageIndex = pageIndex,
                        onCommunityAction = onCommunityAction,
                    )
                }
            }
        }

        GlassBottomNavigation(
            currentPage = pagerState.currentPage,
            pageCount = uiState.pages.size,
            onBack = onBack,
            onNext = onNext,
        )
    }
}
