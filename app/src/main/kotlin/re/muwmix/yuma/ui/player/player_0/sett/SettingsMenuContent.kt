/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0.sett

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import re.muwmix.yuma.R
import re.muwmix.yuma.audiodsp.EqMode
import re.muwmix.yuma.audiodsp.VarispeedEffectsState
import re.muwmix.yuma.constants.SpeedDialSongIdsKey
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.ui.main.LocalSnackbarHostState
import re.muwmix.yuma.ui.menu.rememberCastPlayerMenuAction
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.state.UpdateState
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.utils.isArtistInMarkedList
import re.muwmix.yuma.ui.utils.showDislikeUndoSnackbar
import re.muwmix.yuma.utils.SpeedDialPin
import re.muwmix.yuma.utils.SpeedDialPinType
import re.muwmix.yuma.utils.parseSpeedDialPins
import re.muwmix.yuma.utils.rememberPreference
import re.muwmix.yuma.utils.serializeSpeedDialPins
import re.muwmix.yuma.utils.toggleSpeedDialPin
import re.muwmix.yuma.viewmodels.AudioLabViewModel

@Composable
fun SettingsMenuContent(
    state: PlayerUiState,
    updateState: UpdateState,
    onNavigateToAbout: () -> Unit,
    onNavigateToCustomization: () -> Unit,
    onNavigateToSleepTimer: () -> Unit,
    onNavigateToDetails: () -> Unit,
    onNavigateToDownload: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenPlaybackSpeed: () -> Unit,
    onOpenAddToPlaylist: () -> Unit,
    onDismissRequest: () -> Unit,
    hasArtistId: Boolean,
    hasAlbumId: Boolean,
    onAction: (PlayerAction) -> Unit,
    onVisualsTileBoundsChanged: (Rect) -> Unit = {}
) {
    val uriHandler = LocalUriHandler.current

    val (speedDialSongIds, onSpeedDialSongIdsChange) = rememberPreference(SpeedDialSongIdsKey, "")
    val speedDialPins = remember(speedDialSongIds) { parseSpeedDialPins(speedDialSongIds) }
    val songId = state.trackUrl
    val songPin = remember(songId) { SpeedDialPin(type = SpeedDialPinType.SONG, id = songId) }
    val isPinned = remember(speedDialPins, songPin) {
        speedDialPins.any { it.type == songPin.type && it.id == songPin.id }
    }
    val playerConnection = LocalPlayerConnection.current
    val snackbarHostState = LocalSnackbarHostState.current
    val fallbackScope = rememberCoroutineScope()
    val snackbarScope = playerConnection?.scope ?: fallbackScope
    val dislikedIds by (playerConnection?.dislikedIds ?: remember { MutableStateFlow<Set<String>>(emptySet()) }).collectAsStateWithLifecycle()
    val isDisliked = songId.isNotEmpty() && songId in dislikedIds
    val hasDislikeRow = songId.isNotEmpty() && playerConnection != null
    val dislikedTrackText = stringResource(R.string.disliked_track)
    val undoText = stringResource(R.string.undo)
    val mediaMetadata by (playerConnection?.mediaMetadata ?: remember { MutableStateFlow(null) }).collectAsStateWithLifecycle()
    val varispeedEffect by VarispeedEffectsState.state.collectAsStateWithLifecycle()
    val audioLabViewModel: AudioLabViewModel = hiltViewModel()
    val audioLabState by audioLabViewModel.state.collectAsStateWithLifecycle()
    val audioLabBypassed by audioLabViewModel.bypassed.collectAsStateWithLifecycle()
    val markedAiArtists by (playerConnection?.markedAiArtists ?: remember { MutableStateFlow(emptyList()) }).collectAsStateWithLifecycle()
    val primaryArtist = remember(mediaMetadata, state.artist, songId) {
        val fromMeta = mediaMetadata?.artists?.firstOrNull { it.name.isNotBlank() }
        if (fromMeta != null) {
            fromMeta.id to fromMeta.name
        } else {
            val fallback = state.artist.trim()
            if (songId.isNotEmpty() && fallback.isNotEmpty() && fallback != "Playback...") {
                null to fallback
            } else {
                null
            }
        }
    }
    val isMarkedAi = primaryArtist != null && isArtistInMarkedList(markedAiArtists, primaryArtist.first, primaryArtist.second)
    val markedArtistText = primaryArtist?.let { stringResource(R.string.ai_content_filter_artist_marked, it.second) }.orEmpty()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceM),
    ) {
        val colors = LocalYumaColors.current
        val sleepTimerText by remember(state.sleepTimerRemainingSeconds) {
            derivedStateOf {
                val totalSecs = state.sleepTimerRemainingSeconds
                if (totalSecs != null && totalSecs > 0) {
                    val m = totalSecs / 60
                    val s = totalSecs % 60
                    "%02d:%02d".format(m, s)
                } else null
            }
        }
        val vibrantColor = Color(state.vibrantColor)
        val isSleepTimerActive = sleepTimerText != null
        val isVarispeedActive = abs(varispeedEffect.speed - 1f) >= 0.005f || varispeedEffect.reverb > 0f
        val isEqActive = audioLabViewModel.isAnyDspActive(audioLabState, audioLabBypassed)
        val eqStatusText = when {
            isEqActive && audioLabState.eq.enabled -> stringResource(
                if (audioLabState.eq.mode == EqMode.GRAPHIC) {
                    R.string.audio_lab_eq_mode_graphic
                } else {
                    R.string.audio_lab_eq_mode_parametric
                },
            )
            isEqActive -> stringResource(R.string.audio_lab_eq_status_dsp_active)
            else -> stringResource(R.string.disabled)
        }
        val speedStatusText = remember(varispeedEffect.speed) {
            if (abs(varispeedEffect.speed - 1f) < 0.005f) {
                "1x"
            } else {
                String.format(Locale.US, "%.2fx", varispeedEffect.speed)
            }
        }

        if (updateState is UpdateState.SoftUpdate) {
            val tokens = LocalYumaDesignTokens.current
            val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
            val updateShape = RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = shadowPad, bottom = shadowPad)
                    .yumaClickable(pressedScale = 0.96f) {
                        uriHandler.openUri(updateState.updateUrl)
                    }
                    .yumaHardShadow(
                        shape = updateShape,
                        enabled = tokens.hardShadowEnabled,
                        offsetX = 2.dp,
                        offsetY = 2.dp,
                    )
                    .yumaGlassCard(
                        shape = updateShape,
                        backgroundColor = Color(0xFFB33A3A).copy(alpha = 0.8f),
                        borderColor = Color.White.copy(alpha = 0.2f),
                        strokeWidth = SettingsDimensions.GlassBorderThickness
                    )
                    .padding(SettingsDimensions.SpaceL)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(id = R.drawable.download),
                        contentDescription = stringResource(R.string.update_button),
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        val formattedVer = if (updateState.versionName.startsWith("v", ignoreCase = true)) updateState.versionName else "v${updateState.versionName}"
                        Text(text = stringResource(R.string.update_available_format, formattedVer), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(text = stringResource(R.string.update_download_telegram), color = Color.White.copy(alpha = SettingsDimensions.YumaRowSubtitleAlpha), fontSize = 12.sp)
                    }
                }
            }
        }

        // Top: 2x2 mini-Bento grid (Sleep, Equalizer, Speed, Visuals)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
            ) {
                MiniBentoTile(
                    iconResId = R.drawable.ic_sleep_timer,
                    title = stringResource(R.string.sleep_timer_title),
                    statusLabel = sleepTimerText ?: stringResource(R.string.disabled),
                    onClick = onNavigateToSleepTimer,
                    isActive = isSleepTimerActive,
                    activeColor = vibrantColor,
                    modifier = Modifier.weight(1f),
                )
                MiniBentoTile(
                    iconResId = R.drawable.equalizer,
                    title = stringResource(R.string.equalizer),
                    statusLabel = eqStatusText,
                    onClick = onOpenEqualizer,
                    isActive = isEqActive,
                    activeColor = vibrantColor,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
            ) {
                MiniBentoTile(
                    iconResId = R.drawable.speed,
                    title = stringResource(R.string.playback_speed_label),
                    statusLabel = speedStatusText,
                    onClick = onOpenPlaybackSpeed,
                    isActive = isVarispeedActive,
                    activeColor = vibrantColor,
                    modifier = Modifier.weight(1f),
                )
                MiniBentoTile(
                    iconResId = R.drawable.ic_palette,
                    title = stringResource(R.string.interface_and_visuals),
                    statusLabel = stringResource(R.string.interface_and_visuals_desc),
                    onClick = onNavigateToCustomization,
                    modifier = Modifier
                        .weight(1f)
                        .onGloballyPositioned {
                            if (it.isAttached) onVisualsTileBoundsChanged(it.boundsInWindow())
                        },
                )
            }
        }

        // Immediately below: compact horizontal row of 4 quick-action buttons (Share, Dislike, Download, Pin)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
        ) {
            MenuQuickActionButton(
                text = stringResource(R.string.share),
                icon = {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_share),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                onClick = { onAction(PlayerAction.Share) },
                modifier = Modifier.weight(1f),
            )

            if (hasDislikeRow) {
                MenuQuickActionButton(
                    text = stringResource(if (isDisliked) R.string.remove_dislike else R.string.dislike),
                    icon = {
                        Icon(
                            imageVector = if (isDisliked) Icons.Rounded.ThumbDown else Icons.Outlined.ThumbDown,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    isActive = isDisliked,
                    activeColor = vibrantColor,
                    onClick = {
                        val targetDisliked = !isDisliked
                        playerConnection.setDislike(songId, targetDisliked)
                        onDismissRequest()
                        if (targetDisliked) {
                            showDislikeUndoSnackbar(
                                scope = snackbarScope,
                                snackbarHostState = snackbarHostState,
                                message = dislikedTrackText,
                                undoLabel = undoText,
                                onUndo = { playerConnection.setDislike(songId, false) },
                            )
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            MenuQuickActionButton(
                text = stringResource(R.string.download),
                icon = {
                    Icon(
                        painter = painterResource(id = R.drawable.download),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                onClick = onNavigateToDownload,
                modifier = Modifier.weight(1f),
            )

            MenuQuickActionButton(
                text = stringResource(if (isPinned) R.string.unpin_track else R.string.pin_track),
                icon = {
                    Icon(
                        painter = painterResource(id = if (isPinned) R.drawable.bookmark_filled else R.drawable.bookmark),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                isActive = isPinned,
                activeColor = vibrantColor,
                onClick = {
                    val updated = toggleSpeedDialPin(speedDialPins, songPin)
                    onSpeedDialSongIdsChange(serializeSpeedDialPins(updated))
                },
                modifier = Modifier.weight(1f),
            )
        }

        // Below that: segmented navigation list
        val castAction = rememberCastPlayerMenuAction()
        val navItemCount =
            3 +
                (if (hasArtistId) 1 else 0) +
                (if (hasAlbumId) 1 else 0) +
                (if (playerConnection != null && primaryArtist != null) 1 else 0) +
                (if (castAction != null) 1 else 0)
        var navIndex = 0

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentedItemGap),
        ) {
            SegmentedGlassMenuRow(
                title = stringResource(R.string.start_radio_title),
                iconResId = R.drawable.radio,
                onClick = { onAction(PlayerAction.StartRadio) },
                index = navIndex++,
                count = navItemCount,
            )
            SegmentedGlassMenuRow(
                title = stringResource(R.string.add_to_playlist_title),
                iconResId = R.drawable.playlist_add,
                onClick = onOpenAddToPlaylist,
                showArrow = true,
                index = navIndex++,
                count = navItemCount,
            )

            if (hasArtistId) {
                SegmentedGlassMenuRow(
                    title = stringResource(R.string.view_artist),
                    subtitle = state.artist,
                    iconResId = R.drawable.artist,
                    onClick = {
                        onDismissRequest()
                        onAction(PlayerAction.OpenArtist)
                    },
                    showArrow = true,
                    index = navIndex++,
                    count = navItemCount,
                )
            }

            if (hasAlbumId) {
                SegmentedGlassMenuRow(
                    title = stringResource(R.string.view_album),
                    subtitle = state.album.orEmpty(),
                    iconResId = R.drawable.album,
                    onClick = {
                        onDismissRequest()
                        onAction(PlayerAction.OpenAlbum)
                    },
                    showArrow = true,
                    index = navIndex++,
                    count = navItemCount,
                )
            }

            SegmentedGlassMenuRow(
                title = stringResource(R.string.track_details),
                iconResId = R.drawable.ic_about,
                onClick = onNavigateToDetails,
                showArrow = true,
                index = navIndex++,
                count = navItemCount,
            )

            if (playerConnection != null && primaryArtist != null) {
                SegmentedGlassMenuRow(
                    title = stringResource(if (isMarkedAi) R.string.ai_content_filter_unmark_artist else R.string.ai_content_filter_mark_artist),
                    subtitle = primaryArtist.second,
                    iconResId = if (isMarkedAi) R.drawable.block else R.drawable.auto_awesome,
                    isActive = isMarkedAi,
                    activeIconTint = vibrantColor,
                    onClick = {
                        val targetMarked = !isMarkedAi
                        if (targetMarked) {
                            playerConnection.markArtistAsAi(primaryArtist.first, primaryArtist.second)
                        } else {
                            playerConnection.unmarkArtistAsAi(primaryArtist.first, primaryArtist.second)
                        }
                        onDismissRequest()
                        if (targetMarked) {
                            showDislikeUndoSnackbar(
                                scope = snackbarScope,
                                snackbarHostState = snackbarHostState,
                                message = markedArtistText,
                                undoLabel = undoText,
                                onUndo = {
                                    playerConnection.unmarkArtistAsAi(primaryArtist.first, primaryArtist.second)
                                },
                            )
                        }
                    },
                    index = navIndex++,
                    count = navItemCount,
                )
            }

            if (castAction != null) {
                SegmentedGlassMenuRow(
                    title = castAction.text,
                    leadingContent = castAction.icon,
                    onClick = castAction.onClick,
                    showArrow = true,
                    index = navIndex,
                    count = navItemCount,
                )
            }
        }
    }
}
