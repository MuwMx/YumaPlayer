/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0.buttons

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.YumaRollingText
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalArchiveTuneFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaPixelSurface

@Composable
fun PlayerToolbar(
    onCollapseClick: () -> Unit,
    onMoreClick: () -> Unit,
    onTimerBadgeClick: () -> Unit,
    modifier: Modifier = Modifier,
    state: PlayerUiState,
    onBackgroundStyleChanged: (Boolean) -> Unit,
    hasUpdate: Boolean = false,
    enabled: Boolean = true,
    colorScheme: ColorScheme = MaterialTheme.colorScheme,
    onAction: (PlayerAction) -> Unit = {},
    onMoreButtonBoundsChanged: (Rect) -> Unit = {},
) {
    val haptics = rememberYumaHaptics()
    val tokens = LocalYumaDesignTokens.current
    val pixelBorderColor = colorScheme.outlineVariant.copy(alpha = tokens.surfaceBorderAlpha)
    val buttonPixelRadius = tokens.cornerRadiusDp.coerceAtMost(8f)

    val isImmersiveOrBlur = (state.isImmersiveEnabled || state.isBlurBackgroundEnabled) && !state.isLyricsVisible
    val buttonBackground = if (isImmersiveOrBlur) Color.Black.copy(alpha = 0.2f) else Color.Transparent
    val buttonBorderColor = if (isImmersiveOrBlur) Color.White.copy(alpha = 0.08f) else Color.Transparent

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
    ) {
        if (!state.isImmersiveEnabled) {
            val subtitle = state.queueTitle?.takeIf { it.isNotBlank() } ?: state.album?.takeIf { it.isNotBlank() }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center)
                    .padding(horizontal = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = stringResource(R.string.now_playing),
                    color = Color.White,
                    fontSize = if (subtitle != null) 12.sp else 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = LocalAccentFontFamily.current,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer { alpha = 0.6f }
                )
                if (subtitle != null) {
                    val originRoute = state.queueOriginRoute?.takeIf { it.isNotBlank() }
                    Text(
                        text = subtitle,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = LocalArchiveTuneFontFamily.current,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .graphicsLayer { alpha = 0.9f }
                            .then(
                                if (enabled && originRoute != null) {
                                    Modifier.clickable {
                                        haptics.click()
                                        onAction(PlayerAction.OpenQueueOrigin(originRoute))
                                    }
                                } else {
                                    Modifier
                                }
                            )
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 0.dp, top = 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                SleepTimerTopBadge(
                    state = state,
                    onClick = onTimerBadgeClick,
                    enabled = enabled,
                    colorScheme = colorScheme
                )
                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .onGloballyPositioned {
                            if (it.isAttached) onMoreButtonBoundsChanged(it.boundsInRoot())
                        }
                        .yumaClickable(enabled = enabled, pressedScale = 0.92f) {
                            onMoreClick()
                        }
                        .then(
                            if (tokens.pixelCornersEnabled) {
                                Modifier.yumaPixelSurface(
                                    backgroundColor = colorScheme.surfaceContainerHigh,
                                    borderColor = pixelBorderColor,
                                    borderWidth = tokens.borderWidthDp.dp,
                                    cornerRadiusDp = buttonPixelRadius,
                                    tokens = tokens,
                                )
                            } else {
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(buttonBackground)
                                    .border(1.dp, buttonBorderColor, RoundedCornerShape(50))
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(modifier = Modifier.size(24.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_more),
                            contentDescription = stringResource(R.string.more_options),
                            colorFilter = if (tokens.pixelCornersEnabled) ColorFilter.tint(colorScheme.onSurface) else null,
                            modifier = Modifier
                                .size(20.dp)
                                .align(Alignment.Center)
                        )
                        if (hasUpdate) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .align(Alignment.TopEnd)
                                    .background(
                                        colorScheme.error,
                                        if (tokens.pixelCornersEnabled) RoundedCornerShape(0.dp) else RoundedCornerShape(50),
                                    )
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 0.dp, top = 0.dp)
                    .size(40.dp)
                    .yumaClickable(enabled = enabled, pressedScale = 0.92f) {
                        onCollapseClick()
                    }
                    .then(
                        if (tokens.pixelCornersEnabled) {
                            Modifier.yumaPixelSurface(
                                backgroundColor = colorScheme.surfaceContainerHigh,
                                borderColor = pixelBorderColor,
                                borderWidth = tokens.borderWidthDp.dp,
                                cornerRadiusDp = buttonPixelRadius,
                                tokens = tokens,
                            )
                        } else {
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(buttonBackground)
                                .border(1.dp, buttonBorderColor, RoundedCornerShape(50))
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_collapse),
                    contentDescription = stringResource(R.string.collapse_player),
                    colorFilter = if (tokens.pixelCornersEnabled) ColorFilter.tint(colorScheme.onSurface) else null,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun SleepTimerTopBadge(
    state: PlayerUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colorScheme: ColorScheme = MaterialTheme.colorScheme
) {
    val totalSecs = state.sleepTimerRemainingSeconds
    if (totalSecs == null || totalSecs <= 0) return

    val text = remember(totalSecs) {
        val m = totalSecs / 60
        val s = totalSecs % 60
        "%02d:%02d".format(m, s)
    }

    val tokens = LocalYumaDesignTokens.current
    val badgeColor by animateColorAsState(
        targetValue = Color(state.vibrantColor),
        animationSpec = tween(500),
        label = "SleepTimerAccent",
    )
    val solidAccent = badgeColor.copy(alpha = 1f)
    val pixelOnAccent = if (solidAccent.luminance() > 0.5f) Color.Black else Color.White
    val pixelBorderColor = lerp(solidAccent, pixelOnAccent, 0.2f)
        .copy(alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f))

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .yumaClickable(enabled = enabled, pressedScale = 0.90f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .then(
                    if (tokens.pixelCornersEnabled) {
                        Modifier.yumaPixelSurface(
                            backgroundColor = solidAccent,
                            borderColor = pixelBorderColor,
                            borderWidth = tokens.borderWidthDp.dp,
                            cornerRadiusDp = tokens.cornerRadiusDp.coerceAtMost(6f),
                            tokens = tokens,
                        )
                    } else {
                        Modifier
                            .clip(CircleShape)
                            .background(badgeColor.copy(alpha = 0.15f))
                            .border(1.dp, badgeColor.copy(alpha = 0.3f), CircleShape)
                    }
                )
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_sleep_timer),
                contentDescription = null,
                tint = if (tokens.pixelCornersEnabled) pixelOnAccent else badgeColor,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            YumaRollingText(
                text = text,
                color = if (tokens.pixelCornersEnabled) pixelOnAccent else colorScheme.onSurface.copy(alpha = 0.9f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = LocalAccentFontFamily.current,
            )
        }
    }
}