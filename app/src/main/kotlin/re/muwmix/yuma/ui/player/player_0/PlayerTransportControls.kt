/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.AnimationLevel
import re.muwmix.yuma.LocalAnimationLevel
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface

private val ContainerHorizontalPad = 0.dp

private val CapsuleHeight           = 88.dp
private val CapsuleMarginHoriz      = 8.dp
private val CapsulePadHorizontal    = 12.dp
private val CapsuleBorderWidth      = 0.5.dp

private val OuterButtonSize         = 48.dp
private val OuterIconSize           = 26.dp


private val SkipButtonSize          = 54.dp
private val SkipIconSize            = 52.dp

private val CenterButtonSize        = 72.dp
private val CenterIconSize          = 62.dp

@Composable
fun PlayerTransportControls(
    state: PlayerUiState,
    isPlaying: Boolean,
    vibrantColor: Color,
    slideOffset: () -> Float,
    onAction: (PlayerAction) -> Unit,
    modifier: Modifier = Modifier,
    isLarge: Boolean = true,
    enabled: Boolean = true,
) {
    val tokens = LocalYumaDesignTokens.current
    val colorScheme = MaterialTheme.colorScheme
    val isPixel = tokens.pixelCornersEnabled
    val islandShape = rememberYumaCardShape(tokens = tokens)
    val buttonPixelRadius = tokens.cornerRadiusDp.coerceAtMost(8f)
    val buttonPixelShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = buttonPixelRadius)
    val borderColor = colorScheme.outlineVariant.copy(alpha = tokens.surfaceBorderAlpha)

    val animatedAccentColor by animateColorAsState(
        targetValue = vibrantColor,
        animationSpec = tween(500),
        label = "AccentPaletteColor"
    )
    val pixelAccent = animatedAccentColor.copy(alpha = 1f)
    val pixelOnAccent = if (pixelAccent.luminance() > 0.5f) Color.Black else Color.White
    val pixelIslandBg = lerp(colorScheme.surfaceContainerHigh, pixelAccent, 0.22f).copy(alpha = 1f)
    val pixelIslandBorder = lerp(borderColor, pixelAccent, 0.35f).copy(alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f))
    val pixelCenterBorder = lerp(
        pixelAccent,
        pixelOnAccent,
        0.2f * tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
    ).copy(alpha = 1f)

    val playPauseIcon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
    val playPausePixelIcon = if (isPlaying) R.drawable.ic_pause_pixel else R.drawable.ic_play_pixel
    val centerContentColor = if (isPixel) pixelOnAccent else Color(0xFF121212)
    val sideIconColor = if (isPixel) colorScheme.onSurface else Color.White

    val isShuffleActive = state.shuffleState != "off"
    val shuffleColor = if (isPixel) {
        if (isShuffleActive) pixelAccent else colorScheme.onSurfaceVariant
    } else if (isShuffleActive) {
        animatedAccentColor
    } else {
        Color.White.copy(alpha = 0.5f)
    }
    val shuffleIcon = if (isPixel) {
        R.drawable.ic_shuffle_pixel
    } else {
        when (state.shuffleState) {
            "smart" -> R.drawable.ic_shuffle_mix
            else -> R.drawable.ic_shuffle
        }
    }

    val isRepeatActive = state.repeatState != "off"
    val repeatColor = if (isPixel) {
        if (isRepeatActive) pixelAccent else colorScheme.onSurfaceVariant
    } else if (isRepeatActive) {
        animatedAccentColor
    } else {
        Color.White.copy(alpha = 0.5f)
    }
    val repeatIcon = if (isPixel) {
        if (state.repeatState == "one") R.drawable.ic_repeat_one_pixel else R.drawable.ic_repeat_pixel
    } else {
        when (state.repeatState) {
            "one" -> R.drawable.ic_repeat_one
            "all", "on" -> R.drawable.ic_repeat_on
            else -> R.drawable.ic_repeat
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ContainerHorizontalPad)
            .graphicsLayer {
                val offset = slideOffset()
                translationY = 80f * (1f - offset)
                alpha = if (offset > 0.3f) ((offset - 0.3f) / 0.7f) else 0f
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Shuffle
            Box(
                modifier = Modifier
                    .yumaClickable(enabled = enabled, pressedScale = 0.90f) {
                        onAction(PlayerAction.Shuffle)
                    }
                    .size(OuterButtonSize)
                    .clip(if (isPixel) buttonPixelShape else CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = shuffleIcon),
                    contentDescription = stringResource(R.string.shuffle),
                    modifier = Modifier.size(OuterIconSize),
                    colorFilter = ColorFilter.tint(shuffleColor),
                )
            }

            Spacer(modifier = Modifier.width(CapsuleMarginHoriz))

            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(CapsuleHeight)
                    .then(
                        if (isPixel) {
                            Modifier
                                .yumaHardShadow(
                                    shape = islandShape,
                                    enabled = tokens.hardShadowEnabled,
                                )
                                .yumaPixelSurface(
                                    backgroundColor = pixelIslandBg,
                                    borderColor = pixelIslandBorder,
                                    borderWidth = tokens.borderWidthDp.dp,
                                    cornerRadiusDp = tokens.cornerRadiusDp,
                                    tokens = tokens,
                                )
                        } else {
                            Modifier
                                .clip(CircleShape)
                                .background(animatedAccentColor.copy(alpha = 0.12f))
                                .border(
                                    BorderStroke(
                                        CapsuleBorderWidth,
                                        Brush.verticalGradient(
                                            listOf(
                                                animatedAccentColor.copy(alpha = 0.18f),
                                                animatedAccentColor.copy(alpha = 0.08f),
                                            ),
                                        ),
                                    ),
                                    CircleShape,
                                )
                        }
                    )
                    .padding(horizontal = CapsulePadHorizontal),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Previous
                Box(
                    modifier = Modifier
                        .yumaClickable(enabled = enabled, pressedScale = 0.90f) {
                            onAction(PlayerAction.Previous())
                        }
                        .size(SkipButtonSize)
                        .clip(if (isPixel) buttonPixelShape else CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = if (isPixel) {
                            painterResource(id = R.drawable.ic_skip_previous_pixel)
                        } else {
                            rememberVectorPainter(Icons.Rounded.SkipPrevious)
                        },
                        contentDescription = stringResource(R.string.previous_track),
                        modifier = Modifier.size(SkipIconSize),
                        colorFilter = ColorFilter.tint(sideIconColor),
                    )
                }

                // Play / Pause
                Box(
                    modifier = Modifier
                        .yumaClickable(enabled = enabled, pressedScale = 0.92f) {
                            if (!state.isLoading) {
                                onAction(PlayerAction.PlayPause)
                            }
                        }
                        .size(CenterButtonSize)
                        .then(
                            if (isPixel) {
                                Modifier.yumaPixelSurface(
                                    backgroundColor = pixelAccent,
                                    borderColor = pixelCenterBorder,
                                    borderWidth = tokens.borderWidthDp.dp,
                                    cornerRadiusDp = buttonPixelRadius,
                                    tokens = tokens,
                                )
                            } else {
                                Modifier
                                    .clip(CircleShape)
                                    .drawBehind {
                                        drawCircle(animatedAccentColor)
                                    }
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.isLoading) {
                        CircularWavyProgressIndicator(
                            modifier = Modifier.size(CenterIconSize - 12.dp),
                            color = centerContentColor,
                        )
                    } else {
                        val animationLevel = LocalAnimationLevel.current
                        if (animationLevel == AnimationLevel.OFF) {
                            Image(
                                painter = if (isPixel) {
                                    painterResource(id = playPausePixelIcon)
                                } else {
                                    rememberVectorPainter(playPauseIcon)
                                },
                                contentDescription = stringResource(R.string.play_pause),
                                modifier = Modifier.size(CenterIconSize),
                                colorFilter = ColorFilter.tint(centerContentColor),
                            )
                        } else {
                            AnimatedContent(
                                targetState = isPlaying,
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
                                label = "TransportPlayPause",
                            ) { playing ->
                                val iconRotation by transition.animateFloat(
                                    transitionSpec = { tween(180) },
                                    label = "TransportPlayPauseRotation",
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
                                    painter = if (isPixel) {
                                        painterResource(
                                            id = if (playing) R.drawable.ic_pause_pixel else R.drawable.ic_play_pixel,
                                        )
                                    } else {
                                        rememberVectorPainter(
                                            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        )
                                    },
                                    contentDescription = stringResource(R.string.play_pause),
                                    modifier = Modifier
                                        .size(CenterIconSize)
                                        .graphicsLayer { rotationZ = iconRotation },
                                    colorFilter = ColorFilter.tint(centerContentColor),
                                )
                            }
                        }
                    }
                }

                // Next
                Box(
                    modifier = Modifier
                        .yumaClickable(enabled = enabled, pressedScale = 0.90f) {
                            onAction(PlayerAction.Next)
                        }
                        .size(SkipButtonSize)
                        .clip(if (isPixel) buttonPixelShape else CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = if (isPixel) {
                            painterResource(id = R.drawable.ic_skip_next_pixel)
                        } else {
                            rememberVectorPainter(Icons.Rounded.SkipNext)
                        },
                        contentDescription = stringResource(R.string.next_track),
                        modifier = Modifier.size(SkipIconSize),
                        colorFilter = ColorFilter.tint(sideIconColor),
                    )
                }
            }

            Spacer(modifier = Modifier.width(CapsuleMarginHoriz))

            // Repeat
            Box(
                modifier = Modifier
                    .yumaClickable(enabled = enabled, pressedScale = 0.90f) {
                        onAction(PlayerAction.Repeat)
                    }
                    .size(OuterButtonSize)
                    .clip(if (isPixel) buttonPixelShape else CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = repeatIcon),
                    contentDescription = stringResource(R.string.repeat),
                    modifier = Modifier.size(OuterIconSize),
                    colorFilter = ColorFilter.tint(repeatColor),
                )
            }
        }
    }
}


@Preview(showBackground = true, backgroundColor = 0xFF121212)
@Composable
private fun PlayerTransportControlsPreview() {
    PlayerTransportControls(
        state = PlayerUiState(),
        isPlaying = true,
        vibrantColor = Color(0xFFFFEB3B),
        slideOffset = { 1f },
        onAction = {}
    )
}

