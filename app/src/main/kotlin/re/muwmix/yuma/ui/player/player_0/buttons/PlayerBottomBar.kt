/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0.buttons

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.AutoPlayVideoModeKey
import re.muwmix.yuma.constants.YouTubeVideoEnabledKey
import re.muwmix.yuma.playback.video.YouTubeVideoModeState
import re.muwmix.yuma.ui.main.LocalSnackbarHostState
import re.muwmix.yuma.ui.player.player_0.LocalCanvasPlaybackController
import re.muwmix.yuma.ui.player.video.LocalResolvedTrackVideo
import re.muwmix.yuma.ui.scaffold.YumaSnackbarVisuals
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import re.muwmix.yuma.utils.rememberPreference

private val ButtonClickAreaSize = 48.dp
private val BottomBarIconSize = 28.dp
private val ChipShape = RoundedCornerShape(50)

@Composable
fun PlayerBottomBar(
    state: PlayerUiState,
    onAction: (PlayerAction) -> Unit,
    onOpenQueue: () -> Unit = {},
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colorScheme: ColorScheme = MaterialTheme.colorScheme
) {
    val inactiveButtonColor = Color.White.copy(alpha = 0.75f)
    val activeColor = Color.White

    val isLyricsActive = state.isLyricsVisible
    val lyricsColor = if (isLyricsActive) activeColor else inactiveButtonColor
    val queueColor = inactiveButtonColor

    val (youtubeVideoEnabled) = rememberPreference(YouTubeVideoEnabledKey, defaultValue = true)
    val (autoPlayVideoMode) = rememberPreference(
        AutoPlayVideoModeKey,
        defaultValue = true,
    )
    val resolvedVideo = LocalResolvedTrackVideo.current
    val isCanvasReady = LocalCanvasPlaybackController.current?.isVideoReady == true
    val isTrackVideoEnabled = youtubeVideoEnabled &&
        YouTubeVideoModeState.isVideoEnabledForTrack(state.trackUrl, autoPlayVideoMode)
    val isVideoModeActive = isTrackVideoEnabled && resolvedVideo?.hasCandidate == true
    val hasVideoAvailable = resolvedVideo?.hasCandidate == true ||
        YouTubeVideoModeState.isOmvAvailable(state.trackUrl)
    val snackbarHostState = LocalSnackbarHostState.current
    val scope = rememberCoroutineScope()
    val noVideoMessage = stringResource(R.string.video_mode_no_video)

    val modeLabelRes = when {
        isVideoModeActive -> R.string.video_mode
        isCanvasReady -> R.string.player_mode_canvas
        else -> R.string.player_mode_cover
    }
    val animatedAccentColor by animateColorAsState(
        targetValue = Color(state.vibrantColor),
        animationSpec = tween(500),
        label = "BottomBarAccentColor",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AiryIconButton(
            iconRes = R.drawable.lyrics,
            tint = lyricsColor,
            size = BottomBarIconSize,
            enabled = enabled
        ) {
            onAction(PlayerAction.Lyrics)
        }
        if (youtubeVideoEnabled || isCanvasReady) {
            PlayerModeChip(
                label = stringResource(modeLabelRes),
                isVideoModeOn = isVideoModeActive,
                accentColor = animatedAccentColor,
                enabled = enabled && youtubeVideoEnabled,
                onClick = {
                    if (!isVideoModeActive && !hasVideoAvailable) {
                        scope.launch {
                            snackbarHostState?.currentSnackbarData?.dismiss()
                            snackbarHostState?.showSnackbar(
                                YumaSnackbarVisuals(
                                    message = noVideoMessage,
                                    duration = SnackbarDuration.Short,
                                    iconRes = R.drawable.close,
                                ),
                            )
                        }
                    } else {
                        YouTubeVideoModeState.toggleTrackVideo(state.trackUrl, autoPlayVideoMode)
                    }
                },
            )
        }
        AiryIconButton(
            iconRes = R.drawable.queue_music,
            tint = queueColor,
            size = BottomBarIconSize,
            enabled = enabled
        ) {
            onOpenQueue()
        }
    }
}

@Composable
private fun PlayerModeChip(
    label: String,
    isVideoModeOn: Boolean,
    accentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val tokens = LocalYumaDesignTokens.current
    val colorScheme = MaterialTheme.colorScheme
    val solidAccent = accentColor.copy(alpha = 1f)
    val surfaceColor = if (isVideoModeOn) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.Black.copy(alpha = 0.24f)
    }
    val pixelBg = if (isVideoModeOn) {
        solidAccent
    } else {
        lerp(colorScheme.surfaceContainerHigh, solidAccent, 0.18f).copy(alpha = 1f)
    }
    val pixelBorderColor = lerp(
        colorScheme.outlineVariant,
        solidAccent,
        if (isVideoModeOn) 0.5f else 0.25f,
    ).copy(alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f))
    val labelColor = if (tokens.pixelCornersEnabled) {
        if (isVideoModeOn) {
            if (solidAccent.luminance() > 0.5f) Color.Black else Color.White
        } else {
            colorScheme.onSurface
        }
    } else {
        Color.White.copy(alpha = if (isVideoModeOn) 0.95f else 0.78f)
    }

    Box(
        modifier = Modifier
            .height(32.dp)
            .yumaClickable(enabled = enabled, pressedScale = 0.94f, onClick = onClick)
            .then(
                if (tokens.pixelCornersEnabled) {
                    Modifier.yumaPixelSurface(
                        backgroundColor = pixelBg,
                        borderColor = pixelBorderColor,
                        borderWidth = tokens.borderWidthDp.dp,
                        cornerRadiusDp = tokens.cornerRadiusDp.coerceAtMost(8f),
                        tokens = tokens,
                    )
                } else {
                    Modifier
                        .clip(ChipShape)
                        .background(surfaceColor)
                        .border(1.dp, Color.White.copy(alpha = 0.14f), ChipShape)
                }
            )
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = label,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "PlayerModeChipLabel",
        ) { text ->
            Text(
                text = text,
                color = labelColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AiryIconButton(
    iconRes: Int,
    tint: Color,
    size: androidx.compose.ui.unit.Dp,
    isActive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .size(ButtonClickAreaSize)
            .yumaClickable(enabled = enabled, pressedScale = 0.85f, onClick = onClick)
            .clip(CircleShape),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
    }
}
