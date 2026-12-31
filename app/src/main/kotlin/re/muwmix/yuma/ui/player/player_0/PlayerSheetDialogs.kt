/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import android.content.Intent
import android.widget.Toast
import androidx.compose.material3.SnackbarDuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import re.muwmix.yuma.ui.main.LocalDatabase
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.ui.main.LocalSnackbarHostState
import re.muwmix.yuma.ui.scaffold.YumaSnackbarVisuals
import re.muwmix.yuma.MainActivity
import re.muwmix.yuma.R
import re.muwmix.yuma.extensions.metadata
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.ui.menu.AddToPlaylistDialog
import re.muwmix.yuma.ui.menu.TempoPitchDialog
import re.muwmix.yuma.ui.player.PlaybackErrorDialog
import re.muwmix.yuma.ui.player.PlaybackErrorKind
import re.muwmix.yuma.ui.player.lyrics_0.LyricsOptionsMenu
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.player.player_0.sett.FullPlayerOptionsMenu
import re.muwmix.yuma.ui.player.player_0.sett.PlayerMenuScreen
import re.muwmix.yuma.ui.player.queue_0.QueueOptionsMenu
import re.muwmix.yuma.ui.player.toPlaybackErrorInfo
import re.muwmix.yuma.ui.screens.login.buildLoginRoute
import re.muwmix.yuma.together.TogetherPlaybackSpeedLockState
import re.muwmix.yuma.together.TogetherSessionState
import re.muwmix.yuma.together.resolveTogetherPlaybackSpeedLock
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.state.QueueUiState
import re.muwmix.yuma.ui.state.UpdateState

@Composable
internal fun PlayerSheetDialogs(
    state: PlayerUiState,
    queueState: QueueUiState,
    updateState: UpdateState,
    onAction: (PlayerAction) -> Unit,
    onBackgroundStyleChanged: (Boolean) -> Unit,
    onImmersiveChanged: (Boolean) -> Unit,
    isLyricsMenuVisible: Boolean,
    onDismissLyricsMenu: () -> Unit,
    isQueueMenuVisible: Boolean,
    onDismissQueueMenu: () -> Unit,
    showSettingsMenu: Boolean,
    menuInitialScreen: PlayerMenuScreen,
    onDismissSettingsMenu: () -> Unit,
    tutorialActive: Boolean = false,
    onTutorialFinish: () -> Unit = {},
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    val mediaMetadata by playerConnection?.mediaMetadata?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf<MediaMetadata?>(null) }
    val hasArtistId = mediaMetadata?.artists?.firstOrNull()?.id?.isNotBlank() == true
    val hasAlbumId = mediaMetadata?.album?.id?.isNotBlank() == true
    val snackbarHostState = LocalSnackbarHostState.current
    val togetherSessionStateFlow = remember(playerConnection) { playerConnection?.togetherSessionState }
    val togetherSessionState by togetherSessionStateFlow?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf<TogetherSessionState>(TogetherSessionState.Idle) }
    val speedLockState = remember(togetherSessionState) {
        resolveTogetherPlaybackSpeedLock(togetherSessionState)
    }
    val speedLockedHostMessage = stringResource(R.string.together_speed_pitch_locked_host)
    val speedLockedGuestMessage = stringResource(R.string.together_speed_pitch_locked_guest)

    var showPitchTempoDialog by remember { mutableStateOf(false) }
    var pendingSpeedLockNotice by remember { mutableStateOf(false) }
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }
    var showQueueAddToPlaylistDialog by remember { mutableStateOf(false) }

    LaunchedEffect(showPitchTempoDialog) {
        if (!showPitchTempoDialog && pendingSpeedLockNotice) {
            pendingSpeedLockNotice = false
            val message =
                when (speedLockState) {
                    TogetherPlaybackSpeedLockState.LockedAsHost -> speedLockedHostMessage
                    TogetherPlaybackSpeedLockState.LockedAsGuest -> speedLockedGuestMessage
                    TogetherPlaybackSpeedLockState.Unlocked -> null
                }
            if (message != null && snackbarHostState != null) {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(
                    YumaSnackbarVisuals(
                        message = message,
                        duration = SnackbarDuration.Short,
                        iconRes = R.drawable.lock,
                    ),
                )
            }
        }
    }

    val playbackError = state.playbackError
    if (playbackError != null) {
        val errorInfo = remember(playbackError) { playbackError.toPlaybackErrorInfo() }
        if (re.muwmix.yuma.BuildConfig.DEBUG &&
            (errorInfo.kind == PlaybackErrorKind.ConfirmationRequired || errorInfo.kind == PlaybackErrorKind.LoginRefreshRequired)
        ) {
            re.muwmix.yuma.playback.PlaybackTiming.log(
                "LOGIN_REQUIRED_DIALOG_COMPOSED",
                mediaId = state.trackUrl,
                extra = "kind=${errorInfo.kind}",
            )
        }
        PlaybackErrorDialog(
            error = playbackError,
            onDismiss = {
                playerConnection?.dismissPlaybackError()
            },
            onRetry = {
                playerConnection?.dismissPlaybackError()
                playerConnection?.player?.prepare()
                playerConnection?.player?.play()
            },
            onLogin = {
                playerConnection?.dismissPlaybackError()
                val intent = Intent(context, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    putExtra("navigate_to", buildLoginRoute(errorInfo.loginRecoveryUrl))
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                runCatching { context.startActivity(intent) }
            },
        )
    }

    LyricsOptionsMenu(
        isVisible = isLyricsMenuVisible,
        onDismiss = onDismissLyricsMenu,
        onAction = onAction,
        state = state
    )

    QueueOptionsMenu(
        isVisible = isQueueMenuVisible,
        onDismiss = onDismissQueueMenu,
        onAction = onAction,
        onSaveAsPlaylist = {
            onDismissQueueMenu()
            showQueueAddToPlaylistDialog = true
        },
        state = state
    )

    FullPlayerOptionsMenu(
        expanded = showSettingsMenu,
        initialScreen = menuInitialScreen,
        onDismissRequest = onDismissSettingsMenu,
        state = state,
        updateState = updateState,
        onBackgroundStyleChanged = onBackgroundStyleChanged,
        onImmersiveChanged = onImmersiveChanged,
        onOpenEqualizer = {
            onDismissSettingsMenu()
            onAction(PlayerAction.OpenEqualizer)
        },
        onOpenPlaybackSpeed = {
            onDismissSettingsMenu()
            showPitchTempoDialog = true
        },
        onOpenAddToPlaylist = {
            onDismissSettingsMenu()
            showAddToPlaylistDialog = true
        },
        hasArtistId = hasArtistId,
        hasAlbumId = hasAlbumId,
        onAction = onAction,
        tutorialActive = tutorialActive,
        onTutorialFinish = onTutorialFinish
    )

    if (showPitchTempoDialog) {
        TempoPitchDialog(
            onDismiss = { showPitchTempoDialog = false },
            lockState = speedLockState,
            onLockedInteraction = { pendingSpeedLockNotice = true },
        )
    }

    if (showAddToPlaylistDialog && state.trackUrl.isNotBlank()) {
        AddToPlaylistDialog(
            isVisible = showAddToPlaylistDialog,
            onGetSong = { listOf(state.trackUrl) },
            onDismiss = { showAddToPlaylistDialog = false }
        )
    }

    if (showQueueAddToPlaylistDialog && queueState.queueWindows.isNotEmpty()) {
        val database = LocalDatabase.current
        AddToPlaylistDialog(
            isVisible = showQueueAddToPlaylistDialog,
            onGetSong = {
                val songIds = database.withTransaction {
                    queueState.queueWindows.mapNotNull { window ->
                        window.mediaItem.metadata?.also { insert(it) }?.id
                    }
                }
                songIds
            },
            onDismiss = { showQueueAddToPlaylistDialog = false },
            onAddComplete = { _, playlistNames ->
                val message = when {
                    playlistNames.size == 1 -> context.getString(R.string.added_to_playlist, playlistNames.first())
                    else -> context.getString(R.string.added_to_n_playlists, playlistNames.size)
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        )
    }
}
