/* YumaPlayer (2026) | Original work by MuwMix | GPL-3.0 License */

package moe.rukamori.archivetune.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import moe.rukamori.archivetune.ui.haptics.LocalYumaHaptics
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.LocalDisableAnimations
import moe.rukamori.archivetune.ui.theme.TestThemeWrapper
import moe.rukamori.archivetune.ui.theme.ThemePreviews
import moe.rukamori.archivetune.ui.theme.YumaMotion

private const val TrailDamping = 0.48f
private const val TrailStiffness = 175f

@Composable
fun YumaGooSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    checkedTrackColor: Color = MaterialTheme.colorScheme.primary,
    checkedThumbColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    val haptics = LocalYumaHaptics.current
    val disableAnimations = LocalDisableAnimations.current
    val targetFraction = if (checked) 1f else 0f

    val leadFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = YumaMotion.snappySpec(),
        label = "GooSwitchLead",
    )
    val trailFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (disableAnimations) {
            snap()
        } else {
            spring(dampingRatio = TrailDamping, stiffness = TrailStiffness)
        },
        label = "GooSwitchTrail",
    )

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (enabled && onCheckedChange != null && isPressed) SettingsDimensions.SwitchPressScale else 1f,
        animationSpec = YumaMotion.snappySpec(),
        label = "GooSwitchPressScale",
    )

    val uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = SettingsDimensions.SwitchUncheckedTrackAlpha)
    val checkedTintedTrackColor = checkedTrackColor.copy(alpha = SettingsDimensions.SwitchCheckedTrackAlpha)
    val outlineVariantColor = MaterialTheme.colorScheme.outlineVariant
    val checkedBorderColor = checkedTrackColor.copy(alpha = SettingsDimensions.SwitchCheckedBorderAlpha)
    val uncheckedDotColor = Color.Black.copy(alpha = SettingsDimensions.SwitchUncheckedDotAlpha)
    @Suppress("UNUSED_VARIABLE")
    val unusedThumbColor = checkedThumbColor

    val interactiveModifier = if (onCheckedChange != null) {
        Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            interactionSource = interactionSource,
            indication = null,
            onValueChange = { next ->
                if (next) haptics.toggleOn() else haptics.toggleOff()
                onCheckedChange(next)
            },
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(interactiveModifier)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .size(width = SettingsDimensions.SwitchWidth, height = SettingsDimensions.SwitchHeight)
            .drawWithCache {
                val cornerRadiusPx = size.height / 2f
                val cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
                val borderWidthPx = SettingsDimensions.SwitchBorderWidth.toPx()
                val thumbInsetPx = SettingsDimensions.SwitchThumbInset.toPx()
                val thumbRadius = (size.height - thumbInsetPx * 2f) / 2f
                val ledDotRadius = SettingsDimensions.SwitchLedDotDiameter.toPx() / 2f
                val minX = size.height / 2f
                val maxX = size.width - size.height / 2f
                val centerY = size.height / 2f
                val travelDistance = (maxX - minX).coerceAtLeast(1f)

                val gooPath = Path()
                val borderStroke = Stroke(width = borderWidthPx)
                val thumbGlowBrush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.35f),
                        Color.Transparent,
                    ),
                    center = Offset.Zero,
                    radius = thumbRadius,
                )

                onDrawBehind {
                    val alphaMultiplier = if (enabled) 1f else SettingsDimensions.SwitchDisabledAlpha
                    val colorProgress = leadFraction.coerceIn(0f, 1f)

                    val trackColor = lerp(uncheckedTrackColor, checkedTintedTrackColor, colorProgress)
                        .let { it.copy(alpha = it.alpha * alphaMultiplier) }
                    drawRoundRect(
                        color = trackColor,
                        cornerRadius = cornerRadius,
                    )

                    val borderColor = lerp(outlineVariantColor, checkedBorderColor, colorProgress)
                        .let { it.copy(alpha = it.alpha * alphaMultiplier) }
                    drawRoundRect(
                        color = borderColor,
                        cornerRadius = cornerRadius,
                        style = borderStroke,
                    )

                    val leadX = lerp(minX, maxX, leadFraction)
                    val trailX = lerp(minX, maxX, trailFraction)
                    val distance = abs(leadX - trailX)
                    val stretchRatio = (distance / travelDistance).coerceIn(0f, 1f)

                    val leadRadius = thumbRadius
                    val trailRadius = thumbRadius * (1f - 0.12f * stretchRatio)
                    val thumbColor = lerp(Color.White, checkedTrackColor, colorProgress)
                        .let { it.copy(alpha = it.alpha * alphaMultiplier) }

                    if (distance >= 0.5f) {
                        val leftX = min(leadX, trailX)
                        val rightX = max(leadX, trailX)
                        val leftRadius = if (leadX <= trailX) leadRadius else trailRadius
                        val rightRadius = if (leadX <= trailX) trailRadius else leadRadius
                        val midX = (leftX + rightX) / 2f
                        val pinch = thumbRadius * 0.30f * (distance / (thumbRadius * 2.4f)).coerceIn(0f, 1f)

                        gooPath.reset()
                        gooPath.moveTo(leftX, centerY - leftRadius)
                        gooPath.quadraticTo(
                            midX,
                            centerY - min(leftRadius, rightRadius) + pinch,
                            rightX,
                            centerY - rightRadius,
                        )
                        gooPath.lineTo(rightX, centerY + rightRadius)
                        gooPath.quadraticTo(
                            midX,
                            centerY + min(leftRadius, rightRadius) - pinch,
                            leftX,
                            centerY + leftRadius,
                        )
                        gooPath.close()
                        drawPath(path = gooPath, color = thumbColor)
                    }

                    drawCircle(
                        color = thumbColor,
                        radius = trailRadius,
                        center = Offset(trailX, centerY),
                    )
                    drawCircle(
                        color = thumbColor,
                        radius = leadRadius,
                        center = Offset(leadX, centerY),
                    )

                    if (colorProgress > 0.01f) {
                        translate(left = leadX, top = centerY) {
                            drawCircle(
                                brush = thumbGlowBrush,
                                radius = thumbRadius,
                                center = Offset.Zero,
                                alpha = colorProgress * alphaMultiplier,
                            )
                        }
                    }

                    val dotColor = lerp(uncheckedDotColor, Color.White, colorProgress)
                        .let { it.copy(alpha = it.alpha * alphaMultiplier) }
                    drawCircle(
                        color = dotColor,
                        radius = ledDotRadius,
                        center = Offset(leadX, centerY),
                    )
                }
            },
    )
}

@ThemePreviews
@Composable
private fun YumaGooSwitchPreview() {
    TestThemeWrapper {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            YumaGooSwitch(checked = false, onCheckedChange = {})
            YumaGooSwitch(checked = true, onCheckedChange = {})
            YumaGooSwitch(checked = true, onCheckedChange = {}, enabled = false)
        }
    }
}
