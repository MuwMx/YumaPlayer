/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.player.player_0

import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import moe.rukamori.archivetune.constants.BlurNavBarKey
import moe.rukamori.archivetune.constants.DisableBlurKey
import moe.rukamori.archivetune.ui.component.glass.GlassPillBackground
import moe.rukamori.archivetune.ui.component.glass.GlassState
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.utils.rememberPreference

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
    val fixedTintAlpha = if (pureBlack) SettingsDimensions.HazePureBlackTintAlpha else SettingsDimensions.HazeDefaultTintAlpha
    val foundationColor = if (pureBlack) Color.Black else defaultContainer

    GlassPillBackground(
        state = glassState,
        blurRadius = { SettingsDimensions.BlurRadiusDefault },
        tint = tintColor.copy(alpha = fixedTintAlpha),
        foundationColor = foundationColor,
        tileMode = Shader.TileMode.CLAMP,
        bleed = true,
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
): Modifier = this.drawWithCache {
    val strokeWidthPx = SettingsDimensions.GlassBorderThickness.toPx()
    val halfStroke = strokeWidthPx / 2f
    val borderBrush = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = SettingsDimensions.GlassBorderTopAlpha),
        1.0f to Color.Black.copy(alpha = SettingsDimensions.GlassBorderBottomAlpha)
    )

    onDrawWithContent {
        val fraction = expansionFractionProvider()
        drawContent()

        if (fraction < SettingsDimensions.FullyExpandedThreshold) {
            val borderFade = (1f - (fraction / SettingsDimensions.ExpansionThresholdFraction)).coerceIn(0f, 1f)
            if (borderFade > 0f) {
                val radiusPx = with(density) {
                    androidx.compose.ui.unit.lerp(32.dp, 0.dp, fraction.coerceIn(0f, 1f)).toPx()
                }
                drawRoundRect(
                    brush = borderBrush,
                    alpha = borderFade,
                    topLeft = Offset(halfStroke, halfStroke),
                    size = Size(size.width - strokeWidthPx, size.height - strokeWidthPx),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = strokeWidthPx)
                )
            }
        }
    }
}

@Composable
internal fun rememberPlayerSheetPillShape(
    density: Density,
    expansionFraction: Animatable<Float, *>,
    isDocked: Boolean = true,
): Shape = remember(density, isDocked) {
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
