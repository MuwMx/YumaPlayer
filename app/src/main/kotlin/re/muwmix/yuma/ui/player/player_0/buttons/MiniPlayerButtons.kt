/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0.buttons

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.AnimationLevel
import re.muwmix.yuma.LocalAnimationLevel
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaPixelOnColor
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaPixelSurface

// ─── Design tokens (tweak everything from here) ──────────────────────────────
private val SideBoxNormal   = 36.dp
private val SideBoxLarge    = 56.dp
private val SideIconNormal  = 24.dp
private val SideIconLarge   = 32.dp
private val CenterBoxNormal = 40.dp
private val CenterBoxLarge  = 72.dp
private val CenterIconNormal = 30.dp
private val CenterIconLarge  = 40.dp
private val PlayOffsetLarge  = 2.dp

private val SideBgAlpha    = 0.08f
private val SideBorderAlpha = 0.15f
private val CenterBgAlpha  = 0.12f
private val CenterBorderAlpha = 0.25f
private val ButtonSpacing  = 8.dp

private val PressedScale   = 0.88f   // heavier shrink for small buttons
private val PressedAlpha   = 0.65f
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun MiniPlayerButtons(
    state: PlayerUiState,
    onAction: (PlayerAction) -> Unit,
    modifier: Modifier = Modifier,
    isLarge: Boolean = false,
) {
    val tokens = LocalYumaDesignTokens.current
    val isPixelMode = tokens.pixelCornersEnabled
    val sideBoxSize   : Dp = if (isLarge) SideBoxLarge   else SideBoxNormal
    val sideIconSize  : Dp = if (isLarge) SideIconLarge  else SideIconNormal
    val centerBoxSize : Dp = if (isLarge) CenterBoxLarge else CenterBoxNormal
    val centerIconSize: Dp = if (isLarge) CenterIconLarge else CenterIconNormal
    val playOffset    : Dp = if (!state.isPlaying && isLarge) PlayOffsetLarge else 0.dp

    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.surface.luminance() < 0.5f
    val borderAlpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f)
    val pixelSideBg = colorScheme.surfaceContainerHigh
    val pixelCenterBg = colorScheme.primary
    val pixelCenterOnColor = rememberYumaPixelOnColor(pixelCenterBg)
    val pixelSideBorderColor = lerp(
        pixelSideBg,
        colorScheme.outlineVariant,
        borderAlpha,
    ).copy(alpha = 1f)
    val pixelCenterBorderColor = lerp(
        pixelCenterBg,
        pixelCenterOnColor,
        0.2f * borderAlpha,
    ).copy(alpha = 1f)
    val pixelTopHighlight = Color.White.copy(alpha = if (isDark) 0.10f else 0.22f)
    val pixelRadiusDp = (tokens.cornerRadiusDp * 0.65f).coerceAtMost(10f)
    val sideIconTint = if (isPixelMode) colorScheme.onSurface else Color.White
    val centerIconTint = if (isPixelMode) pixelCenterOnColor else Color.White

    val sideButtonStyle: Modifier = if (isPixelMode) {
        Modifier.yumaPixelSurface(
            backgroundColor = pixelSideBg,
            borderColor = pixelSideBorderColor,
            borderWidth = tokens.borderWidthDp.dp,
            cornerRadiusDp = pixelRadiusDp,
            topHighlightColor = pixelTopHighlight,
            tokens = tokens,
        )
    } else {
        Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = SideBgAlpha), CircleShape)
            .border(1.dp, Color.White.copy(alpha = SideBorderAlpha), CircleShape)
    }

    val centerButtonStyle: Modifier = if (isPixelMode) {
        Modifier.yumaPixelSurface(
            backgroundColor = pixelCenterBg,
            borderColor = pixelCenterBorderColor,
            borderWidth = tokens.borderWidthDp.dp,
            cornerRadiusDp = pixelRadiusDp,
            topHighlightColor = pixelTopHighlight,
            tokens = tokens,
        )
    } else {
        Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = CenterBgAlpha), CircleShape)
            .border(1.dp, Color.White.copy(alpha = CenterBorderAlpha), CircleShape)
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ButtonSpacing),
    ) {
        // ── Previous ─────────────────────────────────────────────────────────
        Box(
            modifier = Modifier
                .size(sideBoxSize)
                .yumaClickable(pressedScale = PressedScale) {
                    onAction(PlayerAction.Previous())
                }
                .then(sideButtonStyle),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = rememberVectorPainter(Icons.Rounded.SkipPrevious),
                contentDescription = stringResource(R.string.prev),
                modifier = Modifier.size(sideIconSize),
                colorFilter = ColorFilter.tint(sideIconTint),
            )
        }

        // ── Play / Pause ──────────────────────────────────────────────────────
        Box(
            modifier = Modifier
                .size(centerBoxSize)
                .yumaClickable(pressedScale = PressedScale) {
                    onAction(PlayerAction.PlayPause)
                }
                .then(centerButtonStyle),
            contentAlignment = Alignment.Center,
        ) {
            val animationLevel = LocalAnimationLevel.current
            if (animationLevel == AnimationLevel.OFF) {
                val playPauseIcon = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
                Image(
                    painter = rememberVectorPainter(playPauseIcon),
                    contentDescription = stringResource(R.string.play_pause),
                    modifier = Modifier
                        .size(centerIconSize)
                        .offset(x = playOffset),
                    colorFilter = ColorFilter.tint(centerIconTint),
                )
            } else {
                AnimatedContent(
                    targetState = state.isPlaying,
                    transitionSpec = {
                        if (animationLevel == AnimationLevel.REDUCED) {
                            fadeIn(tween(120)) togetherWith fadeOut(tween(100))
                        } else {
                            (fadeIn(tween(180)) + scaleIn(
                                initialScale = 0.72f,
                                animationSpec = spring(
                                    dampingRatio = 0.7f,
                                    stiffness = 400f,
                                ),
                            )) togetherWith (fadeOut(tween(120)) + scaleOut(targetScale = 0.72f))
                        }
                    },
                    label = "MiniPlayPause",
                ) { playing ->
                    val icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
                    val offset = if (!playing && isLarge) PlayOffsetLarge else 0.dp
                    val iconRotation by transition.animateFloat(
                        transitionSpec = { tween(180) },
                        label = "MiniPlayPauseRotation",
                    ) { enterExitState ->
                        if (animationLevel == AnimationLevel.REDUCED || enterExitState == EnterExitState.Visible) {
                            0f
                        } else if (playing) {
                            -18f
                        } else {
                            18f
                        }
                    }
                    Image(
                        painter = rememberVectorPainter(icon),
                        contentDescription = stringResource(R.string.play_pause),
                        modifier = Modifier
                            .size(centerIconSize)
                            .offset(x = offset)
                            .graphicsLayer { rotationZ = iconRotation },
                        colorFilter = ColorFilter.tint(centerIconTint),
                    )
                }
            }
        }

        // ── Next ──────────────────────────────────────────────────────────────
        Box(
            modifier = Modifier
                .size(sideBoxSize)
                .yumaClickable(pressedScale = PressedScale) {
                    onAction(PlayerAction.Next)
                }
                .then(sideButtonStyle),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = rememberVectorPainter(Icons.Rounded.SkipNext),
                contentDescription = stringResource(R.string.next),
                modifier = Modifier.size(sideIconSize),
                colorFilter = ColorFilter.tint(sideIconTint),
            )
        }
    }
}
