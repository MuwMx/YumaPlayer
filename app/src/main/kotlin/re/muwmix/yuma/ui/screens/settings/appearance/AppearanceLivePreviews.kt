/* YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License */

package re.muwmix.yuma.ui.screens.settings

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import re.muwmix.yuma.AnimationLevel
import re.muwmix.yuma.LocalAnimationLevel
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.HomeBackgroundStyle
import re.muwmix.yuma.constants.PlayerBackgroundStyle
import re.muwmix.yuma.constants.PlayerDesignStyle
import re.muwmix.yuma.constants.SliderStyle
import re.muwmix.yuma.ui.component.MarqueeText
import re.muwmix.yuma.ui.component.PreferenceEntry
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors

private const val REDUCED_ANIMATION_MS = 120
private const val MAX_COVER_CORNER_DP = 24f

@Composable
private fun rememberPreviewDpSpec(animationLevel: AnimationLevel): FiniteAnimationSpec<Dp> =
    remember(animationLevel) {
        when (animationLevel) {
            AnimationLevel.FULL ->
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                )

            AnimationLevel.REDUCED -> tween(durationMillis = REDUCED_ANIMATION_MS)
            AnimationLevel.OFF -> snap()
        }
    }

@Composable
private fun rememberPreviewFloatSpec(animationLevel: AnimationLevel): FiniteAnimationSpec<Float> =
    remember(animationLevel) {
        when (animationLevel) {
            AnimationLevel.FULL ->
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                )

            AnimationLevel.REDUCED -> tween(durationMillis = REDUCED_ANIMATION_MS)
            AnimationLevel.OFF -> snap()
        }
    }

@Composable
internal fun AppearanceLivePreviewStrip(
    thumbnailCornerRadius: Float,
    playerBackgroundStyle: PlayerBackgroundStyle,
    playerDesignStyle: PlayerDesignStyle,
    blurRadius: Float,
    disableBlur: Boolean,
    homeBackgroundStyle: HomeBackgroundStyle,
    sliderStyle: SliderStyle,
    dotMatrixAccents: Boolean,
    onNavigateGraphics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val yumaColors = LocalYumaColors.current
    val colorScheme = MaterialTheme.colorScheme
    val itemShape = RoundedCornerShape(SettingsDimensions.RadiusM)

    val blurLabel =
        if (disableBlur) {
            stringResource(R.string.home_background_none)
        } else {
            "${stringResource(R.string.player_background_blur)} · ${blurRadius.roundToInt()}dp"
        }

    PreferenceEntry(
        modifier = modifier,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(itemShape)
                        .background(colorScheme.surfaceContainerHighest.copy(alpha = 0.55f), itemShape)
                        .border(0.75.dp, yumaColors.glassBorder.copy(alpha = 0.65f), itemShape)
                        .padding(horizontal = SettingsDimensions.SpaceS, vertical = SettingsDimensions.SpaceS),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverCornerRadiusMiniPreview(
                        cornerRadiusDp = thumbnailCornerRadius,
                        modifier = Modifier.size(34.dp),
                    )
                    Spacer(Modifier.width(SettingsDimensions.SpaceS))
                    Column(modifier = Modifier.weight(1f)) {
                        MarqueeText(
                            text = stringResource(R.string.corner_radius, thumbnailCornerRadius.roundToInt()),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = yumaColors.textPrimary,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${thumbnailCornerRadius.roundToInt()} dp",
                            style = MaterialTheme.typography.labelSmall,
                            color = yumaColors.textSecondary,
                            maxLines = 1,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .weight(1.2f)
                        .clip(itemShape)
                        .background(colorScheme.surfaceContainerHighest.copy(alpha = 0.55f), itemShape)
                        .border(0.75.dp, yumaColors.glassBorder.copy(alpha = 0.65f), itemShape)
                        .padding(horizontal = SettingsDimensions.SpaceS, vertical = SettingsDimensions.SpaceS),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayerStyleBlurMiniPreview(
                        thumbnailCornerRadius = thumbnailCornerRadius,
                        playerBackgroundStyle = playerBackgroundStyle,
                        playerDesignStyle = playerDesignStyle,
                        blurRadius = blurRadius,
                        disableBlur = disableBlur,
                        homeBackgroundStyle = homeBackgroundStyle,
                        sliderStyle = sliderStyle,
                        dotMatrixAccents = dotMatrixAccents,
                        modifier = Modifier.size(width = 56.dp, height = 34.dp),
                    )
                    Spacer(Modifier.width(SettingsDimensions.SpaceS))
                    Column(modifier = Modifier.weight(1f)) {
                        MarqueeText(
                            text = stringResource(R.string.player_background_style),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = yumaColors.textPrimary,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(2.dp))
                        MarqueeText(
                            text = blurLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = yumaColors.textSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        },
        onClick = onNavigateGraphics,
    )
}

@Composable
internal fun CoverCornerRadiusMiniPreview(
    cornerRadiusDp: Float,
    modifier: Modifier = Modifier,
) {
    val animationLevel = LocalAnimationLevel.current
    val yumaColors = LocalYumaColors.current
    val colorScheme = MaterialTheme.colorScheme

    val targetCorner = ((cornerRadiusDp.coerceIn(0f, MAX_COVER_CORNER_DP) / MAX_COVER_CORNER_DP) * 14f).dp
    val animatedCorner by animateDpAsState(
        targetValue = targetCorner,
        animationSpec = rememberPreviewDpSpec(animationLevel),
        label = "MiniCoverCornerRadius",
    )
    val previewShape = RoundedCornerShape(animatedCorner)

    Box(
        modifier = modifier
            .clip(previewShape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        colorScheme.primary.copy(alpha = 0.85f),
                        colorScheme.tertiary.copy(alpha = 0.72f),
                    ),
                ),
                shape = previewShape,
            )
            .border(
                width = 0.75.dp,
                color = yumaColors.artworkGlassBorder,
                shape = previewShape,
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val discRadius = size.minDimension * 0.24f
            drawCircle(
                color = colorScheme.onPrimary.copy(alpha = 0.28f),
                radius = discRadius,
                center = Offset(size.width * 0.5f, size.height * 0.5f),
            )
            drawCircle(
                color = colorScheme.primaryContainer.copy(alpha = 0.9f),
                radius = discRadius * 0.38f,
                center = Offset(size.width * 0.5f, size.height * 0.5f),
            )
        }
    }
}

@Composable
internal fun PlayerStyleBlurMiniPreview(
    thumbnailCornerRadius: Float,
    playerBackgroundStyle: PlayerBackgroundStyle,
    playerDesignStyle: PlayerDesignStyle,
    blurRadius: Float,
    disableBlur: Boolean,
    homeBackgroundStyle: HomeBackgroundStyle,
    sliderStyle: SliderStyle,
    dotMatrixAccents: Boolean,
    modifier: Modifier = Modifier,
) {
    val animationLevel = LocalAnimationLevel.current
    val yumaColors = LocalYumaColors.current
    val colorScheme = MaterialTheme.colorScheme
    val cardShape = RoundedCornerShape(SettingsDimensions.RadiusS)

    val normalizedBlur =
        if (disableBlur) {
            0f
        } else {
            ((blurRadius - SettingsDimensions.BlurRadiusMin) /
                (SettingsDimensions.BlurRadiusMax - SettingsDimensions.BlurRadiusMin))
                .coerceIn(0.15f, 1f)
        }

    val animatedBlurStrength by animateFloatAsState(
        targetValue = normalizedBlur,
        animationSpec = rememberPreviewFloatSpec(animationLevel),
        label = "MiniPlayerBlurStrength",
    )

    val coverCornerTarget = ((thumbnailCornerRadius.coerceIn(0f, MAX_COVER_CORNER_DP) / MAX_COVER_CORNER_DP) * 6f).dp
    val animatedCoverCorner by animateDpAsState(
        targetValue = coverCornerTarget,
        animationSpec = rememberPreviewDpSpec(animationLevel),
        label = "MiniPlayerCoverCorner",
    )

    val usesGradient =
        playerBackgroundStyle == PlayerBackgroundStyle.GRADIENT ||
            playerBackgroundStyle == PlayerBackgroundStyle.BLUR_GRADIENT ||
            playerBackgroundStyle == PlayerBackgroundStyle.COLORING
    val usesGlow =
        playerBackgroundStyle == PlayerBackgroundStyle.GLOW ||
            playerBackgroundStyle == PlayerBackgroundStyle.GLOW_ANIMATED ||
            homeBackgroundStyle != HomeBackgroundStyle.OFF

    Box(
        modifier = modifier
            .clip(cardShape)
            .background(yumaColors.cardBackgroundOpaque, cardShape)
            .border(0.75.dp, yumaColors.glassBorder, cardShape),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (usesGradient) {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            colorScheme.primary.copy(alpha = 0.34f),
                            colorScheme.secondaryContainer.copy(alpha = 0.28f),
                        ),
                    ),
                )
            }

            if (animatedBlurStrength > 0.01f || usesGlow) {
                val haloAlpha = (0.14f + 0.28f * animatedBlurStrength).coerceIn(0f, 0.48f)
                val haloRadius = size.maxDimension * (0.42f + 0.38f * animatedBlurStrength)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colorScheme.primary.copy(alpha = haloAlpha),
                            colorScheme.primary.copy(alpha = 0f),
                        ),
                        center = Offset(size.width * 0.28f, size.height * 0.45f),
                        radius = haloRadius,
                    ),
                    radius = haloRadius,
                    center = Offset(size.width * 0.28f, size.height * 0.45f),
                )
            }

            if (dotMatrixAccents) {
                val dotColor = colorScheme.onSurface.copy(alpha = 0.14f)
                val step = 5.dp.toPx()
                var x = size.width * 0.62f
                while (x < size.width - 3.dp.toPx()) {
                    drawCircle(
                        color = dotColor,
                        radius = 0.8.dp.toPx(),
                        center = Offset(x, 5.dp.toPx()),
                    )
                    x += step
                }
            }

            val barTop = size.height - 5.dp.toPx()
            val barStart = 5.dp.toPx()
            val barWidth = size.width - 10.dp.toPx()
            val barHeight = 2.dp.toPx()
            drawRoundRect(
                color = colorScheme.onSurface.copy(alpha = 0.16f),
                topLeft = Offset(barStart, barTop),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f),
            )
            val progressFraction = if (playerDesignStyle.ordinal >= PlayerDesignStyle.V6.ordinal) 0.68f else 0.52f
            drawRoundRect(
                color = colorScheme.primary,
                topLeft = Offset(barStart, barTop),
                size = Size(barWidth * progressFraction, barHeight),
                cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f),
            )
            if (sliderStyle == SliderStyle.Stardust) {
                drawCircle(
                    color = colorScheme.onPrimary,
                    radius = 1.6.dp.toPx(),
                    center = Offset(barStart + barWidth * progressFraction, barTop + barHeight / 2f),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 5.dp, end = 5.dp, top = 5.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(RoundedCornerShape(animatedCoverCorner))
                    .background(
                        colorScheme.primary.copy(alpha = 0.85f),
                        RoundedCornerShape(animatedCoverCorner),
                    ),
            )
            Spacer(Modifier.width(4.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(yumaColors.textPrimary.copy(alpha = 0.72f), CircleShape),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(2.5.dp)
                        .clip(CircleShape)
                        .background(yumaColors.textSecondary.copy(alpha = 0.55f), CircleShape),
                )
            }
        }
    }
}
