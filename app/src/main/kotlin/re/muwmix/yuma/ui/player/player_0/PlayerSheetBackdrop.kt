/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.constants.BlurNavBarKey
import re.muwmix.yuma.constants.DisableBlurKey
import re.muwmix.yuma.ui.component.glass.FrostedChromeGlass
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.glass.drawChromeOutline
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.drawYumaPixelDynamicBorder
import re.muwmix.yuma.ui.theme.drawYumaPixelDynamicFill
import re.muwmix.yuma.utils.rememberPreference

@Composable
internal fun rememberBackgroundGradient(gradientColor: Int): Brush {
    val defaultContainer = MaterialTheme.colorScheme.surfaceContainer
    val color = remember(gradientColor, defaultContainer) {
        if (gradientColor != 0) Color(gradientColor) else defaultContainer
    }

    return remember(color) {
        Brush.verticalGradient(
            colors = listOf(color, color),
        )
    }
}

@Composable
internal fun PlayerSheetGlassUnderlay(
    glassState: GlassState?,
    pureBlack: Boolean = false,
    gradientColor: Int = 0,
    blurNavBar: Boolean? = null,
    expansionFractionProvider: () -> Float = { 0f },
    modifier: Modifier = Modifier,
) {
    val tokens = LocalYumaDesignTokens.current
    if (tokens.pixelCornersEnabled) return

    val (blurNavBarPref) = rememberPreference(BlurNavBarKey, defaultValue = true)
    val (disableBlur) = rememberPreference(DisableBlurKey, defaultValue = false)
    val effectiveBlurNavBar = blurNavBar ?: blurNavBarPref

    if (glassState == null || !effectiveBlurNavBar || disableBlur) return

    val currentProvider by rememberUpdatedState(expansionFractionProvider)
    val isBlurEnabled by remember {
        derivedStateOf { currentProvider() < 0.99f }
    }
    if (!isBlurEnabled) return

    val defaultContainer = MaterialTheme.colorScheme.surfaceContainer
    val tintColor = remember(pureBlack, gradientColor, defaultContainer) {
        if (pureBlack) Color.Black
        else if (gradientColor != 0) Color(gradientColor)
        else defaultContainer
    }
    val foundationColor = if (pureBlack) Color.Black else defaultContainer

    FrostedChromeGlass(
        state = glassState,
        pureBlack = pureBlack,
        tintColor = tintColor,
        tintAlpha = 0.48f,
        foundationColor = foundationColor,
        modifier = modifier,
    )
}

internal fun Modifier.playerSheetBackdrop(
    glassState: GlassState?,
    backgroundBrush: Brush,
    pureBlack: Boolean = false,
    blurNavBar: Boolean? = null,
    expansionFractionProvider: () -> Float = { 0f },
): Modifier = this.composed {
    val tokens = LocalYumaDesignTokens.current
    if (tokens.pixelCornersEnabled) {
        val solidBg = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 1f)
        val collapsedRadiusDp = (tokens.cornerRadiusDp * (20f / 16f)).coerceAtMost(24f)
        val stepDp = tokens.pixelStepDp
        return@composed Modifier.drawWithCache {
            onDrawBehind {
                val fraction = expansionFractionProvider().coerceIn(0f, 1f)
                if (fraction >= 0.99f) {
                    if (pureBlack) {
                        drawRect(color = Color.Black)
                    } else {
                        drawRect(brush = backgroundBrush)
                    }
                } else {
                    val radiusDp = collapsedRadiusDp * (1f - fraction)
                    if (pureBlack) {
                        drawYumaPixelDynamicFill(
                            color = Color.Black,
                            cornerRadiusDp = radiusDp,
                            stepDp = stepDp,
                            layoutDirection = layoutDirection,
                        )
                    } else {
                        // Opaque foundation prevents translucent brushes from leaking content behind the MiniPlayer.
                        drawYumaPixelDynamicFill(
                            color = solidBg,
                            cornerRadiusDp = radiusDp,
                            stepDp = stepDp,
                            layoutDirection = layoutDirection,
                        )
                        drawYumaPixelDynamicFill(
                            brush = backgroundBrush,
                            cornerRadiusDp = radiusDp,
                            stepDp = stepDp,
                            layoutDirection = layoutDirection,
                        )
                    }
                }
            }
        }
    }

    val (blurNavBarPref) = rememberPreference(BlurNavBarKey, defaultValue = true)
    val (disableBlur) = rememberPreference(DisableBlurKey, defaultValue = false)
    val effectiveBlurNavBar = blurNavBar ?: blurNavBarPref

    val baseBackground = if (pureBlack) {
        Modifier.background(Color.Black)
    } else {
        Modifier.background(backgroundBrush)
    }

    if (glassState != null && effectiveBlurNavBar && !disableBlur) {
        val currentProvider by rememberUpdatedState(expansionFractionProvider)
        val isBlurEnabled by remember {
            derivedStateOf { currentProvider() < 0.99f }
        }
        if (isBlurEnabled) {
            Modifier
        } else {
            baseBackground
        }
    } else {
        baseBackground
    }
}

internal fun Modifier.playerSheetGlassBorder(
    expansionFractionProvider: () -> Float,
    density: Density,
): Modifier = this.composed {
    val tokens = LocalYumaDesignTokens.current
    if (tokens.pixelCornersEnabled) {
        val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
            alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
        )
        val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        val topHighlightColor = Color.White.copy(alpha = if (isDark) 0.10f else 0.22f)
        val collapsedRadiusDp = (tokens.cornerRadiusDp * (20f / 16f)).coerceAtMost(24f)
        val borderWidthDp = tokens.borderWidthDp
        val stepDp = tokens.pixelStepDp
        return@composed Modifier.drawWithCache {
            onDrawWithContent {
                val fraction = expansionFractionProvider().coerceIn(0f, 1f)
                drawContent()
                if (fraction < SettingsDimensions.FullyExpandedThreshold) {
                    val borderFade = (1f - (fraction / SettingsDimensions.ExpansionThresholdFraction)).coerceIn(0f, 1f)
                    if (borderFade > 0f) {
                        val radiusDp = collapsedRadiusDp * (1f - fraction)
                        drawYumaPixelDynamicBorder(
                            borderColor = borderColor.copy(alpha = borderColor.alpha * borderFade),
                            borderWidthDp = borderWidthDp,
                            topHighlightColor = topHighlightColor.copy(alpha = topHighlightColor.alpha * borderFade),
                            cornerRadiusDp = radiusDp,
                            stepDp = stepDp,
                            layoutDirection = layoutDirection,
                        )
                    }
                }
            }
        }
    }

    Modifier.drawWithCache {
        onDrawWithContent {
            val fraction = expansionFractionProvider()
            drawContent()

            if (fraction < SettingsDimensions.FullyExpandedThreshold) {
                val borderFade = (1f - (fraction / SettingsDimensions.ExpansionThresholdFraction)).coerceIn(0f, 1f)
                if (borderFade > 0f) {
                    val radiusPx = with(density) {
                        androidx.compose.ui.unit.lerp(32.dp, 0.dp, fraction.coerceIn(0f, 1f)).toPx()
                    }
                    drawChromeOutline(
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = radiusPx,
                        alpha = borderFade,
                    )
                }
            }
        }
    }
}

@Composable
internal fun rememberPlayerSheetPillShape(
    density: Density,
    expansionFraction: Animatable<Float, *>,
    isDocked: Boolean = true,
): Shape {
    val pixelCorners = LocalYumaDesignTokens.current.pixelCornersEnabled
    if (pixelCorners) return RectangleShape
    return remember(density, isDocked) {
        object : Shape {
            override fun createOutline(
                size: Size,
                layoutDirection: LayoutDirection,
                density: Density
            ): Outline {
                if (size.width <= 0f || size.height <= 0f) return Outline.Rectangle(Rect.Zero)
                val fraction = expansionFraction.value
                if (fraction >= 0.99f) return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
                val topRadiusPx = with(density) {
                    androidx.compose.ui.unit.lerp(32.dp, 0.dp, fraction.coerceIn(0f, 1f)).toPx()
                }
                val bottomCornerDp = if (isDocked) 10.dp else 28.dp
                val bottomRadiusPx = with(density) {
                    androidx.compose.ui.unit.lerp(bottomCornerDp, 0.dp, fraction.coerceIn(0f, 1f)).toPx()
                }
                val topCorner = CornerRadius(topRadiusPx, topRadiusPx)
                val bottomCorner = CornerRadius(bottomRadiusPx, bottomRadiusPx)
                return Outline.Rounded(
                    RoundRect(
                        left = 0f,
                        top = 0f,
                        right = size.width,
                        bottom = size.height,
                        topLeftCornerRadius = topCorner,
                        topRightCornerRadius = topCorner,
                        bottomRightCornerRadius = bottomCorner,
                        bottomLeftCornerRadius = bottomCorner
                    )
                )
            }
        }
    }
}
