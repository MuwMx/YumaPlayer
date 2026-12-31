/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package re.muwmix.yuma.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.component.YumaCheckbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import re.muwmix.yuma.ui.component.YumaTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.window.core.layout.WindowSizeClass
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.ui.component.YumaAlertDialog
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.LocalPreferenceGroupPosition
import re.muwmix.yuma.ui.component.LocalPreferenceInGroup
import re.muwmix.yuma.ui.component.LocalPreferenceItemIndex
import re.muwmix.yuma.ui.component.PreferenceGroupPosition
import re.muwmix.yuma.ui.component.SwitchPreference
import re.muwmix.yuma.ui.component.TextFieldDialog
import re.muwmix.yuma.ui.component.YumaChip
import re.muwmix.yuma.ui.component.YumaCollapsingScaffold
import re.muwmix.yuma.ui.component.rememberCollapseProgress
import re.muwmix.yuma.ui.screens.settings.components.SettingsScreenBackground
import re.muwmix.yuma.ui.screens.settings.components.playerAwareBottomInset
import re.muwmix.yuma.ui.screens.settings.components.playerAwareBottomPadding
import re.muwmix.yuma.ui.screens.settings.components.segmentedSettingsItemShape
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaSegmentPosition
import re.muwmix.yuma.ui.utils.backToMain
import re.muwmix.yuma.together.LocalNetworkPermissionAction
import re.muwmix.yuma.together.PERMISSION_ACCESS_LOCAL_NETWORK
import re.muwmix.yuma.together.MusicTogetherActivityLogItemUiModel
import re.muwmix.yuma.together.MusicTogetherActivityLogUiModels
import re.muwmix.yuma.together.MusicTogetherDialogUiState
import re.muwmix.yuma.together.MusicTogetherEffect
import re.muwmix.yuma.together.MusicTogetherHostUiModel
import re.muwmix.yuma.together.MusicTogetherJoinUiModel
import re.muwmix.yuma.together.MusicTogetherParticipantUiModel
import re.muwmix.yuma.together.MusicTogetherParticipantUiModels
import re.muwmix.yuma.together.MusicTogetherPlaybackUiModel
import re.muwmix.yuma.together.MusicTogetherScreenState
import re.muwmix.yuma.together.MusicTogetherSessionShareUiModel
import re.muwmix.yuma.together.MusicTogetherStatusUiModel
import re.muwmix.yuma.together.MusicTogetherUiModel
import re.muwmix.yuma.together.MusicTogetherViewModel
import re.muwmix.yuma.together.isLanJoinInput
import re.muwmix.yuma.together.resolveLocalNetworkPermissionAction
import re.muwmix.yuma.ui.component.IconButton as AtIconButton
import re.muwmix.yuma.ui.settings.SettingsDimensions

private enum class PendingLanAction {
    START,
    JOIN,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicTogetherScreen(
    navController: NavController,
    viewModel: MusicTogetherViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    val screenState by viewModel.state.collectAsStateWithLifecycle()
    val windowSizeClass = currentWindowAdaptiveInfo().windowSizeClass
    val useSupportingPane = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val deniedMessage = stringResource(R.string.together_local_network_permission_denied)
    var pendingLanAction by remember { mutableStateOf<PendingLanAction?>(null) }
    var hasRequestedLocalNetwork by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(playerConnection?.service) {
        viewModel.attachService(playerConnection?.service)
    }

    fun runPendingLanAction(action: PendingLanAction) {
        when (action) {
            PendingLanAction.START -> viewModel.startSession()
            PendingLanAction.JOIN -> viewModel.joinSession()
        }
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val action = pendingLanAction
            pendingLanAction = null
            if (granted) {
                hasRequestedLocalNetwork = false
                if (action != null) {
                    runPendingLanAction(action)
                }
            } else {
                viewModel.reportLocalNetworkPermissionDenied(deniedMessage)
            }
        }

    fun proceedWithLanPermission(
        action: PendingLanAction,
        isLanMode: Boolean,
    ) {
        val permissionAction =
            resolveLocalNetworkPermissionAction(
                sdkInt = Build.VERSION.SDK_INT,
                isLanMode = isLanMode,
                isGranted =
                    ContextCompat.checkSelfPermission(
                        context,
                        PERMISSION_ACCESS_LOCAL_NETWORK,
                    ) == PackageManager.PERMISSION_GRANTED,
                hasRequestedOnce = hasRequestedLocalNetwork,
            )
        when (permissionAction) {
            LocalNetworkPermissionAction.PROCEED -> runPendingLanAction(action)
            LocalNetworkPermissionAction.REQUEST_PERMISSION -> {
                pendingLanAction = action
                hasRequestedLocalNetwork = true
                permissionLauncher.launch(PERMISSION_ACCESS_LOCAL_NETWORK)
            }
            LocalNetworkPermissionAction.SHOW_DENIED_ERROR -> {
                viewModel.reportLocalNetworkPermissionDenied(deniedMessage)
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is MusicTogetherEffect.CopyText -> {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(
                        ClipData.newPlainText(context.getString(effect.labelResId), effect.value),
                    )
                }

                is MusicTogetherEffect.ShareText -> {
                    val share =
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, effect.value)
                        }
                    context.startActivity(Intent.createChooser(share, null))
                }

                is MusicTogetherEffect.ToastMessage -> {
                    Toast.makeText(context, effect.messageResId, Toast.LENGTH_SHORT).show()
                }

                is MusicTogetherEffect.ToastText -> {
                    Toast.makeText(context, effect.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val model = (screenState as? MusicTogetherScreenState.Success)?.model
    if (model != null) {
        MusicTogetherDialogs(model = model, viewModel = viewModel)
    }

    val listState = rememberLazyListState()
    val collapseProgressState = rememberCollapseProgress(listState)

    SettingsScreenBackground {
        YumaCollapsingScaffold(
            title = stringResource(R.string.music_together),
            onBack = navController::navigateUp,
            onBackLongClick = navController::backToMain,
            progressProvider = { collapseProgressState.value },
        ) { innerPadding ->
            val headerTopPadding = innerPadding.calculateTopPadding()
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(
                            LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal),
                        ),
            ) {
                when (val state = screenState) {
                    MusicTogetherScreenState.Loading -> {
                        LoadingContent(modifier = Modifier.fillMaxSize().padding(innerPadding))
                    }

                    MusicTogetherScreenState.Empty -> {
                        EmptyContent(modifier = Modifier.fillMaxSize().padding(innerPadding))
                    }

                    is MusicTogetherScreenState.Error -> {
                        ErrorContent(
                            messageResId = state.messageResId,
                            modifier = Modifier.fillMaxSize().padding(innerPadding),
                        )
                    }

                    is MusicTogetherScreenState.Success -> {
                        MusicTogetherContent(
                            model = state.model,
                            useSupportingPane = useSupportingPane,
                            viewModel = viewModel,
                            listState = listState,
                            onStartSession = {
                                proceedWithLanPermission(
                                    action = PendingLanAction.START,
                                    isLanMode = !state.model.host.onlineMode,
                                )
                            },
                            onJoinSession = {
                                proceedWithLanPermission(
                                    action = PendingLanAction.JOIN,
                                    isLanMode = !state.model.join.onlineMode && isLanJoinInput(state.model.join.input),
                                )
                            },
                            topPadding = headerTopPadding,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicTogetherContent(
    model: MusicTogetherUiModel,
    useSupportingPane: Boolean,
    viewModel: MusicTogetherViewModel,
    listState: LazyListState,
    onStartSession: () -> Unit,
    onJoinSession: () -> Unit,
    topPadding: Dp = 0.dp,
) {
    if (useSupportingPane) {
        Row(
            modifier =
                Modifier
                    .fillMaxSize()
                    .playerAwareBottomPadding()
                    .padding(horizontal = MusicTogetherSpacing.md, vertical = MusicTogetherSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.md),
        ) {
            LazyColumn(
                state = listState,
                modifier =
                    Modifier
                        .weight(1.25f)
                        .fillMaxHeight()
                        .widthIn(max = 720.dp),
                contentPadding = PaddingValues(top = topPadding + MusicTogetherSpacing.sm, bottom = MusicTogetherSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.sm),
            ) {
                item(contentType = "status") {
                    StatusCard(
                        status = model.status,
                        sessionShare = model.sessionShare,
                        onCopy = viewModel::copySessionValue,
                        onShare = viewModel::shareSessionValue,
                        onLeave = viewModel::leaveSession,
                    )
                }
                item(contentType = "playback") {
                    PlaybackCard(playback = model.playback)
                }
                if (model.host.visible) {
                    item(contentType = "host") {
                        HostControlsCard(
                            host = model.host,
                            onlineServers = model.onlineServers,
                            viewModel = viewModel,
                            onStartSession = onStartSession,
                        )
                    }
                }
                if (!model.status.active) {
                    item(contentType = "join") {
                        JoinControlsCard(
                            join = model.join,
                            onlineServers = model.onlineServers,
                            viewModel = viewModel,
                            onJoinSession = onJoinSession,
                        )
                    }
                }
            }

            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .widthIn(max = 480.dp)
                        .padding(top = topPadding + MusicTogetherSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.sm),
            ) {
                ParticipantsCard(
                    participants = model.participants,
                    viewModel = viewModel,
                    modifier =
                        if (model.participants.isEmpty) {
                            Modifier.fillMaxWidth()
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .weight(0.45f)
                        },
                    fillAvailableHeight = !model.participants.isEmpty,
                )
                ActivityLogCard(
                    activityLog = model.activityLog,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    fillAvailableHeight = true,
                )
            }
        }
    } else {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    start = MusicTogetherSpacing.sm,
                    top = topPadding + MusicTogetherSpacing.xs,
                    end = MusicTogetherSpacing.sm,
                    bottom = SettingsDimensions.ScreenBottomPadding + playerAwareBottomInset(),
                ),
            verticalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.sm),
        ) {
            item(contentType = "status") {
                StatusCard(
                    status = model.status,
                    sessionShare = model.sessionShare,
                    onCopy = viewModel::copySessionValue,
                    onShare = viewModel::shareSessionValue,
                    onLeave = viewModel::leaveSession,
                )
            }
            item(contentType = "playback") {
                PlaybackCard(playback = model.playback)
            }
            if (model.host.visible) {
                item(contentType = "host") {
                    HostControlsCard(
                        host = model.host,
                        onlineServers = model.onlineServers,
                        viewModel = viewModel,
                        onStartSession = onStartSession,
                    )
                }
            }
            if (!model.status.active) {
                item(contentType = "join") {
                    JoinControlsCard(
                        join = model.join,
                        onlineServers = model.onlineServers,
                        viewModel = viewModel,
                        onJoinSession = onJoinSession,
                    )
                }
            }
            item(contentType = "participants") {
                ParticipantsCard(participants = model.participants, viewModel = viewModel)
            }
            item(contentType = "activity") {
                ActivityLogCard(activityLog = model.activityLog)
            }
        }
    }
}

@Composable
private fun MusicTogetherDialogs(
    model: MusicTogetherUiModel,
    viewModel: MusicTogetherViewModel,
) {
    if (model.showWelcomeDialog) {
        WelcomeDialog(
            dontShowAgain = model.welcomeDontShowAgain,
            onDontShowAgainChange = viewModel::setWelcomeDontShowAgain,
            onGotIt = viewModel::confirmWelcomeDialog,
            onDismiss = viewModel::dismissWelcomeDialog,
        )
    }

    when (val dialog = model.dialog) {
        MusicTogetherDialogUiState.None -> {
            Unit
        }

        is MusicTogetherDialogUiState.DisplayName -> {
            TextFieldDialog(
                title = { Text(text = stringResource(R.string.together_display_name)) },
                initialTextFieldValue = TextFieldValue(dialog.initialValue),
                placeholder = { Text(text = stringResource(R.string.together_display_name_placeholder)) },
                isInputValid = { it.trim().isNotBlank() },
                onDone = viewModel::submitDisplayName,
                onDismiss = viewModel::dismissDialog,
            )
        }

        is MusicTogetherDialogUiState.Port -> {
            TextFieldDialog(
                title = { Text(text = stringResource(R.string.together_port)) },
                initialTextFieldValue = TextFieldValue(dialog.initialValue),
                placeholder = { Text(text = dialog.initialValue) },
                isInputValid = { it.trim().toIntOrNull() in 1..65535 },
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                onDone = viewModel::submitPort,
                onDismiss = viewModel::dismissDialog,
            )
        }

        is MusicTogetherDialogUiState.OnlineServers -> {
            OnlineServersDialog(
                value = dialog.value,
                error = dialog.error,
                onValueChange = viewModel::updateOnlineServersInput,
                onConfirm = viewModel::submitOnlineServers,
                onDismiss = viewModel::dismissDialog,
            )
        }

        is MusicTogetherDialogUiState.Join -> {
            TextFieldDialog(
                title = { Text(text = stringResource(R.string.join_session)) },
                initialTextFieldValue = TextFieldValue(dialog.initialValue),
                placeholder = { Text(text = stringResource(dialog.placeholderResId)) },
                singleLine = false,
                maxLines = 8,
                isInputValid = {
                    if (dialog.onlineMode) {
                        it.trim().isNotBlank()
                    } else {
                        re.muwmix.yuma.together.TogetherLink
                            .decode(it) != null
                    }
                },
                onDone = viewModel::submitJoinInput,
                onDismiss = viewModel::dismissDialog,
            )
        }

        is MusicTogetherDialogUiState.KickParticipant -> {
            ConfirmParticipantDialog(
                titleResId = R.string.together_kick,
                bodyResId = R.string.together_kick_confirm,
                participantName = dialog.participantName,
                confirmResId = R.string.together_kick,
                destructive = true,
                onConfirm = { viewModel.confirmKickParticipant(dialog.participantId) },
                onDismiss = viewModel::dismissDialog,
            )
        }

        is MusicTogetherDialogUiState.BanParticipant -> {
            ConfirmParticipantDialog(
                titleResId = R.string.together_ban,
                bodyResId = R.string.together_ban_confirm,
                participantName = dialog.participantName,
                confirmResId = R.string.together_ban,
                destructive = true,
                onConfirm = { viewModel.confirmBanParticipant(dialog.participantId) },
                onDismiss = viewModel::dismissDialog,
            )
        }

        is MusicTogetherDialogUiState.TransferHost -> {
            ConfirmParticipantDialog(
                titleResId = R.string.together_transfer_host,
                bodyResId = R.string.together_transfer_host_confirm,
                participantName = dialog.participantName,
                confirmResId = R.string.together_transfer_host,
                destructive = false,
                onConfirm = { viewModel.confirmTransferHost(dialog.participantId) },
                onDismiss = viewModel::dismissDialog,
            )
        }
    }
}

@Composable
private fun StatusCard(
    status: MusicTogetherStatusUiModel,
    sessionShare: MusicTogetherSessionShareUiModel?,
    onCopy: (Int, String) -> Unit,
    onShare: (String) -> Unit,
    onLeave: () -> Unit,
) {
    val accent =
        when {
            status.error -> MaterialTheme.colorScheme.error
            status.active -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    val animationsDisabled = LocalAnimationsDisabled.current
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val cardShape = segmentedSettingsItemShape(0, 1)
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(end = shadowPad, bottom = shadowPad)
                .yumaHardShadow(
                    shape = cardShape,
                    enabled = tokens.hardShadowEnabled,
                    offsetX = 2.dp,
                    offsetY = 2.dp,
                )
                .yumaGlassCard(shape = cardShape)
                .clip(cardShape)
                .animateContentSize(
                    animationSpec = if (animationsDisabled) snap() else spring(stiffness = Spring.StiffnessMediumLow),
                ),
    ) {
        Column(
            modifier = Modifier.padding(MusicTogetherSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.sm),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.sm),
            ) {
                AccentIcon(iconResId = status.iconResId, accent = accent)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(status.titleResId),
                        style = MaterialTheme.typography.labelLarge,
                        color = accent,
                    )
                    Text(
                        text = stringResource(status.stateLabelResId),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (status.active) {
                    Box(
                        modifier =
                            Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(accent),
                    )
                }
                if (status.canLeave) {
                    YumaButton(
                        onClick = onLeave,
                        variant = YumaButtonVariant.Secondary,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.leave),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(MusicTogetherSpacing.xs))
                        Text(text = stringResource(R.string.leave))
                    }
                }
            }

            if (status.errorMessage != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        text = status.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(MusicTogetherSpacing.sm),
                    )
                }
            }

            if (sessionShare != null) {
                SessionShareCard(sessionShare = sessionShare, onCopy = onCopy, onShare = onShare)
            }
        }
    }
}

@Composable
private fun SessionShareCard(
    sessionShare: MusicTogetherSessionShareUiModel,
    onCopy: (Int, String) -> Unit,
    onShare: (String) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(MusicTogetherSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.xs),
        ) {
            Text(
                text = stringResource(sessionShare.labelResId),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = sessionShare.value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = sessionShare.maxLines,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.xs)) {
                YumaButton(
                    onClick = { onCopy(sessionShare.labelResId, sessionShare.value) },
                    variant = YumaButtonVariant.Secondary,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.copy),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(MusicTogetherSpacing.xs))
                    Text(text = stringResource(R.string.copy_link))
                }
                TextButton(
                    onClick = { onShare(sessionShare.value) },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_share),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(MusicTogetherSpacing.xs))
                    Text(text = stringResource(R.string.share))
                }
            }
        }
    }
}

@Composable
private fun PlaybackCard(playback: MusicTogetherPlaybackUiModel) {
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val cardShape = segmentedSettingsItemShape(0, 1)
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(end = shadowPad, bottom = shadowPad)
                .yumaHardShadow(
                    shape = cardShape,
                    enabled = tokens.hardShadowEnabled,
                    offsetX = 2.dp,
                    offsetY = 2.dp,
                )
                .yumaGlassCard(shape = cardShape)
                .clip(cardShape),
    ) {
        Column(
            modifier = Modifier.padding(MusicTogetherSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.sm),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.sm),
            ) {
                AccentIcon(iconResId = R.drawable.music_note, accent = MaterialTheme.colorScheme.tertiary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.together_current_playback),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = playback.title ?: stringResource(R.string.together_playback_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (playback.artists != null) {
                        Text(
                            text = playback.artists,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.xs),
            ) {
                InfoPill(text = stringResource(playback.playbackStateResId))
                InfoPill(text = stringResource(R.string.together_queue_count, playback.queueSize))
                if (playback.currentIndexLabel != null) {
                    InfoPill(text = playback.currentIndexLabel)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.xs),
            ) {
                InfoPill(
                    text =
                        if (playback.shuffleEnabled) {
                            stringResource(R.string.together_shuffle_on)
                        } else {
                            stringResource(R.string.together_shuffle_off)
                        },
                )
                InfoPill(text = stringResource(R.string.together_repeat_mode, playback.repeatMode))
            }
        }
    }
}

@Composable
private fun HostControlsCard(
    host: MusicTogetherHostUiModel,
    onlineServers: List<String>,
    viewModel: MusicTogetherViewModel,
    onStartSession: () -> Unit,
) {
    SectionCard(
        iconResId = R.drawable.fire,
        titleResId = R.string.together_host_section,
        subtitleResId = R.string.together_display_name,
        accent = MaterialTheme.colorScheme.primary,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.xs),
        ) {
            YumaChip(
                label = stringResource(R.string.together_lan),
                selected = !host.onlineMode,
                onClick = { viewModel.setHostModeOnline(false) },
            )
            YumaChip(
                label = stringResource(R.string.together_online),
                selected = host.onlineMode,
                onClick = { viewModel.setHostModeOnline(true) },
            )
        }
        val rowCount = 6
        var rowIndex = 0
        Column(verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentGap)) {
            SettingsRow(
                iconResId = R.drawable.person,
                titleResId = R.string.together_display_name,
                subtitle = host.displayName,
                shape = segmentedSettingsItemShape(rowIndex, rowCount),
                position = yumaSegmentPosition(rowIndex++, rowCount),
                onClick = viewModel::openDisplayNameDialog,
            )
            if (!host.onlineMode) {
                SettingsRow(
                    iconResId = R.drawable.link,
                    titleResId = R.string.together_port,
                    subtitle = host.port.toString(),
                    shape = segmentedSettingsItemShape(rowIndex, rowCount),
                    position = yumaSegmentPosition(rowIndex++, rowCount),
                    onClick = viewModel::openPortDialog,
                )
            } else {
                SettingsRow(
                    iconResId = R.drawable.link,
                    titleResId = R.string.together_online_servers,
                    subtitle = onlineServers.ifEmpty { null }?.joinToString(", ") ?: stringResource(R.string.together_online_servers_empty),
                    subtitleMaxLines = 2,
                    shape = segmentedSettingsItemShape(rowIndex, rowCount),
                    position = yumaSegmentPosition(rowIndex++, rowCount),
                    onClick = viewModel::openOnlineServersDialog,
                )
            }
            ToggleRow(
                iconResId = R.drawable.playlist_add,
                titleResId = R.string.together_allow_guests_add,
                checked = host.allowGuestsToAddTracks,
                position = yumaSegmentPosition(rowIndex, rowCount),
                index = rowIndex++,
                onCheckedChange = viewModel::setAllowGuestsToAddTracks,
            )
            ToggleRow(
                iconResId = R.drawable.play,
                titleResId = R.string.together_allow_guests_control,
                checked = host.allowGuestsToControlPlayback,
                position = yumaSegmentPosition(rowIndex, rowCount),
                index = rowIndex++,
                onCheckedChange = viewModel::setAllowGuestsToControlPlayback,
            )
            ToggleRow(
                iconResId = R.drawable.speed,
                titleResId = R.string.together_lock_playback_speed_title,
                subtitleResId = R.string.together_lock_playback_speed_subtitle,
                checked = host.lockPlaybackSpeed,
                position = yumaSegmentPosition(rowIndex, rowCount),
                index = rowIndex++,
                onCheckedChange = viewModel::setLockPlaybackSpeed,
            )
            ToggleRow(
                iconResId = R.drawable.lock,
                titleResId = R.string.together_require_approval,
                checked = host.requireHostApprovalToJoin,
                position = yumaSegmentPosition(rowIndex, rowCount),
                index = rowIndex,
                onCheckedChange = viewModel::setRequireHostApprovalToJoin,
            )
        }
        YumaButton(
            variant = YumaButtonVariant.Primary,
            enabled = host.startEnabled,
            onClick = onStartSession,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (host.loading) {
                CircularWavyProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.width(MusicTogetherSpacing.xs))
                Text(text = stringResource(R.string.loading))
            } else {
                Icon(
                    painter = painterResource(R.drawable.fire),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(MusicTogetherSpacing.xs))
                Text(text = stringResource(R.string.start_session))
            }
        }
    }
}

@Composable
private fun JoinControlsCard(
    join: MusicTogetherJoinUiModel,
    onlineServers: List<String>,
    viewModel: MusicTogetherViewModel,
    onJoinSession: () -> Unit,
) {
    SectionCard(
        iconResId = R.drawable.multi_user,
        titleResId = R.string.together_join_section,
        subtitleResId = R.string.join_session,
        accent = MaterialTheme.colorScheme.tertiary,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .alpha(if (join.disabled) 0.5f else 1f),
            horizontalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.xs),
        ) {
            YumaChip(
                label = stringResource(R.string.together_join_link),
                selected = !join.onlineMode,
                onClick = { if (!join.disabled) viewModel.setJoinModeOnline(false) },
            )
            YumaChip(
                label = stringResource(R.string.together_join_code),
                selected = join.onlineMode,
                onClick = { if (!join.disabled) viewModel.setJoinModeOnline(true) },
            )
        }
        val rowCount = if (join.onlineMode) 2 else 1
        var rowIndex = 0
        Column(verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentGap)) {
            if (join.onlineMode) {
                SettingsRow(
                    iconResId = R.drawable.link,
                    titleResId = R.string.together_online_servers,
                    subtitle = onlineServers.ifEmpty { null }?.joinToString(", ") ?: stringResource(R.string.together_online_servers_empty),
                    subtitleMaxLines = 2,
                    shape = segmentedSettingsItemShape(rowIndex, rowCount),
                    position = yumaSegmentPosition(rowIndex++, rowCount),
                    onClick = if (!join.disabled) viewModel::openOnlineServersDialog else null,
                )
            }
            SettingsRow(
                iconResId = R.drawable.input,
                titleResId = R.string.join_session,
                subtitle = join.input.trim().ifBlank { stringResource(join.hintResId) },
                subtitleMaxLines = 2,
                shape = segmentedSettingsItemShape(rowIndex, rowCount),
                position = yumaSegmentPosition(rowIndex, rowCount),
                onClick = if (!join.disabled && !join.joining && !join.joined && !join.waitingApproval) viewModel::openJoinDialog else null,
            )
        }
        YumaButton(
            variant = YumaButtonVariant.Secondary,
            enabled = join.canJoin,
            onClick = onJoinSession,
            modifier = Modifier.fillMaxWidth(),
        ) {
            when {
                join.joining -> {
                    CircularWavyProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Spacer(Modifier.width(MusicTogetherSpacing.xs))
                    Text(text = stringResource(R.string.connecting))
                }

                join.waitingApproval -> {
                    CircularWavyProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Spacer(Modifier.width(MusicTogetherSpacing.xs))
                    Text(text = stringResource(R.string.together_waiting_approval))
                }

                join.joined -> {
                    Icon(
                        painter = painterResource(R.drawable.check),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(MusicTogetherSpacing.xs))
                    Text(text = stringResource(R.string.joined))
                }

                else -> {
                    Icon(
                        painter = painterResource(R.drawable.join),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(MusicTogetherSpacing.xs))
                    Text(text = stringResource(R.string.join))
                }
            }
        }
    }
}

@Composable
private fun ParticipantsCard(
    participants: MusicTogetherParticipantUiModels,
    viewModel: MusicTogetherViewModel,
    modifier: Modifier = Modifier,
    fillAvailableHeight: Boolean = false,
) {
    SectionCard(
        iconResId = R.drawable.multi_user,
        titleResId = R.string.together_participants,
        subtitle = stringResource(R.string.together_connected_count, participants.size),
        accent = MaterialTheme.colorScheme.secondary,
        modifier = modifier,
    ) {
        if (participants.isEmpty) {
            EmptyPanel(
                iconResId = R.drawable.person,
                titleResId = R.string.together_participants_empty,
                bodyResId = R.string.together_participants_empty_body,
            )
        } else {
            LazyColumn(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (fillAvailableHeight) {
                                Modifier.weight(1f)
                            } else {
                                Modifier.heightIn(max = 280.dp)
                            },
                        ),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentGap),
            ) {
                items(
                    count = participants.size,
                    key = { index -> participants[index].id },
                    contentType = { "participant" },
                ) { index ->
                    ParticipantRow(
                        participant = participants[index],
                        viewModel = viewModel,
                        shape = segmentedSettingsItemShape(index, participants.size),
                        position = yumaSegmentPosition(index, participants.size),
                    )
                }
            }
        }
    }
}

@Composable
private fun ParticipantRow(
    participant: MusicTogetherParticipantUiModel,
    viewModel: MusicTogetherViewModel,
    shape: Shape,
    position: YumaSegmentPosition,
) {
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    ListItem(
        modifier =
            Modifier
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
                .clip(shape),
        headlineContent = {
            Text(
                text = participant.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.SemiBold,
            )
        },
        supportingContent = {
            Text(
                text =
                    stringResource(
                        when {
                            participant.host -> R.string.together_role_host
                            participant.pending -> R.string.together_pending_approval
                            else -> R.string.together_role_guest
                        },
                    ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = {
            AccentIcon(
                iconResId = if (participant.host) R.drawable.fire else R.drawable.person,
                accent = if (participant.host) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                size = 40.dp,
            )
        },
        trailingContent = {
            Row(horizontalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.xxs)) {
                if (participant.showApproveActions) {
                    IconButton(onClick = { viewModel.approveParticipant(participant.id) }) {
                        Icon(
                            painter = painterResource(R.drawable.check),
                            contentDescription = stringResource(R.string.together_approve),
                        )
                    }
                    IconButton(onClick = { viewModel.rejectParticipant(participant.id) }) {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = stringResource(R.string.together_reject),
                        )
                    }
                }
                if (participant.showTransferHostAction) {
                    IconButton(onClick = { viewModel.requestTransferHost(participant.id) }) {
                        Icon(
                            painter = painterResource(R.drawable.sync),
                            contentDescription = stringResource(R.string.together_transfer_host),
                        )
                    }
                }
                if (participant.showModerationActions) {
                    IconButton(onClick = { viewModel.requestKickParticipant(participant.id) }) {
                        Icon(
                            painter = painterResource(R.drawable.kick),
                            contentDescription = stringResource(R.string.together_kick),
                        )
                    }
                    IconButton(onClick = { viewModel.requestBanParticipant(participant.id) }) {
                        Icon(
                            painter = painterResource(R.drawable.block),
                            contentDescription = stringResource(R.string.together_ban),
                        )
                    }
                }
            }
        },
        colors =
            ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun ActivityLogCard(
    activityLog: MusicTogetherActivityLogUiModels,
    modifier: Modifier = Modifier,
    fillAvailableHeight: Boolean = false,
) {
    SectionCard(
        iconResId = R.drawable.history,
        titleResId = R.string.together_activity_log,
        subtitleResId = R.string.together_activity_log_subtitle,
        accent = MaterialTheme.colorScheme.tertiary,
        modifier = modifier,
    ) {
        if (activityLog.isEmpty) {
            EmptyPanel(
                iconResId = R.drawable.history,
                titleResId = R.string.together_activity_log_empty,
                bodyResId = R.string.together_activity_log_empty_body,
            )
        } else {
            LazyColumn(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (fillAvailableHeight) {
                                Modifier.weight(1f)
                            } else {
                                Modifier.heightIn(max = 360.dp)
                            },
                        ),
                verticalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.xs),
            ) {
                items(
                    count = activityLog.size,
                    key = { index -> activityLog[index].id },
                    contentType = { "activity_log_item" },
                ) { index ->
                    ActivityLogRow(item = activityLog[index])
                }
            }
        }
    }
}

@Composable
private fun ActivityLogRow(item: MusicTogetherActivityLogItemUiModel) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.sm),
        verticalAlignment = Alignment.Top,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(item.iconResId),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = activityMessage(item),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = item.timestamp,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun activityMessage(item: MusicTogetherActivityLogItemUiModel): String =
    when (item.args.size) {
        0 -> stringResource(item.messageResId)
        1 -> stringResource(item.messageResId, item.args[0])
        2 -> stringResource(item.messageResId, item.args[0], item.args[1])
        else -> stringResource(item.messageResId)
    }

@Composable
private fun SectionCard(
    @androidx.annotation.DrawableRes iconResId: Int,
    @StringRes titleResId: Int,
    accent: Color,
    modifier: Modifier = Modifier,
    @StringRes subtitleResId: Int? = null,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val animationsDisabled = LocalAnimationsDisabled.current
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val cardShape = segmentedSettingsItemShape(0, 1)
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(end = shadowPad, bottom = shadowPad)
                .yumaHardShadow(
                    shape = cardShape,
                    enabled = tokens.hardShadowEnabled,
                    offsetX = 2.dp,
                    offsetY = 2.dp,
                )
                .yumaGlassCard(shape = cardShape)
                .clip(cardShape)
                .animateContentSize(
                    animationSpec = if (animationsDisabled) snap() else spring(stiffness = Spring.StiffnessMediumLow),
                ),
    ) {
        Column(
            modifier = Modifier.padding(MusicTogetherSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.sm),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.sm),
            ) {
                AccentIcon(iconResId = iconResId, accent = accent)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(titleResId),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val subtitleText =
                        when {
                            subtitle != null -> subtitle
                            subtitleResId != null -> stringResource(subtitleResId)
                            else -> null
                        }
                    if (subtitleText != null) {
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            content()
        }
    }
}

@Composable
private fun SettingsRow(
    @androidx.annotation.DrawableRes iconResId: Int,
    @StringRes titleResId: Int,
    subtitle: String,
    shape: Shape,
    position: YumaSegmentPosition,
    subtitleMaxLines: Int = 1,
    onClick: (() -> Unit)? = null,
) {
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    ListItem(
        headlineContent = {
            Text(
                text = stringResource(titleResId),
                fontWeight = FontWeight.SemiBold,
            )
        },
        supportingContent = {
            Text(
                text = subtitle,
                maxLines = subtitleMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = {
            AccentIcon(iconResId = iconResId, accent = MaterialTheme.colorScheme.primary, size = 40.dp)
        },
        trailingContent = {
            if (onClick != null) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_right),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(end = shadowPad, bottom = shadowPad)
                .then(if (onClick != null) Modifier.yumaClickable(onClick = onClick) else Modifier)
                .yumaHardShadow(
                    shape = shape,
                    enabled = tokens.hardShadowEnabled,
                    offsetX = 2.dp,
                    offsetY = 2.dp,
                    segmentPosition = position,
                )
                .yumaGlassCard(shape = shape, position = position)
                .clip(shape),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun ToggleRow(
    @androidx.annotation.DrawableRes iconResId: Int,
    @StringRes titleResId: Int,
    checked: Boolean,
    position: YumaSegmentPosition,
    index: Int,
    onCheckedChange: (Boolean) -> Unit,
    @StringRes subtitleResId: Int? = null,
) {
    val groupPosition =
        when (position) {
            YumaSegmentPosition.Single -> PreferenceGroupPosition.Single
            YumaSegmentPosition.First -> PreferenceGroupPosition.First
            YumaSegmentPosition.Middle -> PreferenceGroupPosition.Middle
            YumaSegmentPosition.Last -> PreferenceGroupPosition.Last
        }
    CompositionLocalProvider(
        LocalPreferenceInGroup provides true,
        LocalPreferenceGroupPosition provides groupPosition,
        LocalPreferenceItemIndex provides index,
    ) {
        SwitchPreference(
            title = { Text(text = stringResource(titleResId)) },
            description = subtitleResId?.let { stringResource(it) },
            icon = {
                Icon(
                    painter = painterResource(iconResId),
                    contentDescription = null,
                )
            },
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun AccentIcon(
    @androidx.annotation.DrawableRes iconResId: Int,
    accent: Color,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 44.dp,
) {
    Box(
        modifier =
            modifier
                .size(size)
                .clip(RoundedCornerShape(size / 3))
                .background(accent.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconResId),
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(size * 0.52f),
        )
    }
}

@Composable
private fun InfoPill(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = MusicTogetherSpacing.sm, vertical = MusicTogetherSpacing.xs),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EmptyPanel(
    @androidx.annotation.DrawableRes iconResId: Int,
    @StringRes titleResId: Int,
    @StringRes bodyResId: Int,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(MusicTogetherSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccentIcon(iconResId = iconResId, accent = MaterialTheme.colorScheme.onSurfaceVariant, size = 40.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(titleResId),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(bodyResId),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LoadingContent(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        CircularWavyProgressIndicator(modifier = Modifier.size(40.dp))
    }
}

@Composable
private fun EmptyContent(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        EmptyPanel(
            iconResId = R.drawable.multi_user,
            titleResId = R.string.together_idle,
            bodyResId = R.string.together_activity_log_empty_body,
        )
    }
}

@Composable
private fun ErrorContent(
    @StringRes messageResId: Int,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        EmptyPanel(
            iconResId = R.drawable.error,
            titleResId = R.string.together_error_state,
            bodyResId = messageResId,
        )
    }
}

@Composable
private fun WelcomeDialog(
    dontShowAgain: Boolean,
    onDontShowAgainChange: (Boolean) -> Unit,
    onGotIt: () -> Unit,
    onDismiss: () -> Unit,
) {
    YumaAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.sm),
            ) {
                AccentIcon(iconResId = R.drawable.fire, accent = MaterialTheme.colorScheme.primary, size = 40.dp)
                Text(
                    text = stringResource(R.string.together_welcome_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.sm)) {
                Text(
                    text = stringResource(R.string.together_welcome_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier.padding(MusicTogetherSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.sm),
                    ) {
                        InstructionRow(
                            iconResId = R.drawable.fire,
                            titleResId = R.string.together_welcome_host_title,
                            bodyResId = R.string.together_welcome_host_body,
                            accent = MaterialTheme.colorScheme.primary,
                        )
                        InstructionRow(
                            iconResId = R.drawable.link,
                            titleResId = R.string.together_welcome_join_title,
                            bodyResId = R.string.together_welcome_join_body,
                            accent = MaterialTheme.colorScheme.tertiary,
                        )
                        InstructionRow(
                            iconResId = R.drawable.lock,
                            titleResId = R.string.together_welcome_permissions_title,
                            bodyResId = R.string.together_welcome_permissions_body,
                            accent = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .toggleable(
                                value = dontShowAgain,
                                role = Role.Checkbox,
                                onValueChange = onDontShowAgainChange,
                            ).padding(vertical = MusicTogetherSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.xs),
                ) {
                    YumaCheckbox(
                        checked = dontShowAgain,
                        onCheckedChange = null,
                    )
                    Text(
                        text = stringResource(R.string.together_dont_show_again),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            YumaButton(
                onClick = onGotIt,
                variant = YumaButtonVariant.Primary,
            ) {
                Icon(
                    painter = painterResource(R.drawable.check),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(MusicTogetherSpacing.xs))
                Text(text = stringResource(R.string.got_it))
            }
        },
    )
}

@Composable
private fun InstructionRow(
    @androidx.annotation.DrawableRes iconResId: Int,
    @StringRes titleResId: Int,
    @StringRes bodyResId: Int,
    accent: Color,
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.sm),
    ) {
        AccentIcon(iconResId = iconResId, accent = accent, size = 38.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.xxs)) {
            Text(
                text = stringResource(titleResId),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(bodyResId),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OnlineServersDialog(
    value: String,
    error: String?,
    onValueChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    YumaAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.together_online_servers)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MusicTogetherSpacing.xs)) {
                Text(
                    text = stringResource(R.string.together_online_servers_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                YumaTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 6,
                    placeholder = { Text(text = "https://together.example.com") },
                    isError = error != null,
                    supportingText =
                        error?.let { message ->
                            {
                                Text(
                                    text = message,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        },
                )
            }
        },
        confirmButton = {
            YumaButton(
                onClick = onConfirm,
                variant = YumaButtonVariant.Primary,
            ) {
                Text(text = stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
private fun ConfirmParticipantDialog(
    @StringRes titleResId: Int,
    @StringRes bodyResId: Int,
    participantName: String,
    @StringRes confirmResId: Int,
    destructive: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    YumaAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(titleResId)) },
        text = {
            Text(
                text = stringResource(bodyResId, participantName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            YumaButton(
                onClick = onConfirm,
                variant = if (destructive) YumaButtonVariant.Destructive else YumaButtonVariant.Primary,
            ) {
                Text(text = stringResource(confirmResId))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(text = stringResource(R.string.dismiss))
            }
        },
    )
}

private object MusicTogetherSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 16.dp
    val md = 24.dp
    val lg = 32.dp
}
