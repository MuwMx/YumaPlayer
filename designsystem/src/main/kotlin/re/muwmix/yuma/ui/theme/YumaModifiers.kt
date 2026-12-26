/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.ui.settings.SettingsDimensions

enum class YumaSegmentPosition { Single, First, Middle, Last }

fun yumaSegmentPosition(index: Int, count: Int): YumaSegmentPosition = when {
    count <= 1 -> YumaSegmentPosition.Single
    index == 0 -> YumaSegmentPosition.First
    index == count - 1 -> YumaSegmentPosition.Last
    else -> YumaSegmentPosition.Middle
}

@Composable
fun rememberYumaSegmentShape(
    position: YumaSegmentPosition,
    tokens: YumaDesignTokens = LocalYumaDesignTokens.current,
): Shape = rememberYumaGroupedShape(
    position = position,
    tokens = tokens,
    radiusOverrideDp = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f),
    alwaysSegmented = true,
)

private val SegmentShapeSingle = RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge)
private val SegmentShapeFirst = RoundedCornerShape(
    topStart = SettingsDimensions.SegmentedCornerLarge,
    topEnd = SettingsDimensions.SegmentedCornerLarge,
    bottomStart = SettingsDimensions.SegmentedCornerSmall,
    bottomEnd = SettingsDimensions.SegmentedCornerSmall,
)
private val SegmentShapeMiddle = RoundedCornerShape(SettingsDimensions.SegmentedCornerSmall)
private val SegmentShapeLast = RoundedCornerShape(
    topStart = SettingsDimensions.SegmentedCornerSmall,
    topEnd = SettingsDimensions.SegmentedCornerSmall,
    bottomStart = SettingsDimensions.SegmentedCornerLarge,
    bottomEnd = SettingsDimensions.SegmentedCornerLarge,
)
private val DefaultGlassShape = RoundedCornerShape(SettingsDimensions.GlassCornerRadius)

fun yumaSegmentShape(position: YumaSegmentPosition): RoundedCornerShape = when (position) {
    YumaSegmentPosition.Single -> SegmentShapeSingle
    YumaSegmentPosition.First -> SegmentShapeFirst
    YumaSegmentPosition.Middle -> SegmentShapeMiddle
    YumaSegmentPosition.Last -> SegmentShapeLast
}

fun yumaSegmentAlphas(position: YumaSegmentPosition): Pair<Float, Float> = when (position) {
    YumaSegmentPosition.Single -> 0.20f to 0.04f
    YumaSegmentPosition.First -> 0.20f to 0.08f
    YumaSegmentPosition.Middle -> 0.08f to 0.08f
    YumaSegmentPosition.Last -> 0.08f to 0.04f
}

@Immutable
data class PseudoBlur(
    val backgroundColor: Color,
    val borderColor: Color = Color.White,
    val shadowColor: Color = Color.Black,
    val strokeWidth: Dp = SettingsDimensions.GlassBorderThickness,
    val topAlpha: Float = 0.20f,
    val bottomAlpha: Float = 0.08f,
) {
    companion object {
        @Composable
        fun default(
            position: YumaSegmentPosition = YumaSegmentPosition.Single,
            backgroundColor: Color = LocalYumaColors.current.glassBackground,
            borderColor: Color = LocalYumaColors.current.glassBorder,
            shadowColor: Color = Color.Black,
            strokeWidth: Dp = SettingsDimensions.GlassBorderThickness,
            topAlpha: Float? = null,
            bottomAlpha: Float? = null,
        ): PseudoBlur {
            val defaultAlphas = yumaSegmentAlphas(position)
            return PseudoBlur(
                backgroundColor = backgroundColor,
                borderColor = borderColor,
                shadowColor = shadowColor,
                strokeWidth = strokeWidth,
                topAlpha = topAlpha ?: defaultAlphas.first,
                bottomAlpha = bottomAlpha ?: defaultAlphas.second,
            )
        }
    }
}

// Two-pass glassStroke intent: top highlight + bottom chamfer in one vertical gradient, no clipRect overdraw on 120fps.
fun Modifier.glassStroke(
    shape: Shape,
    strokeWidth: Dp = SettingsDimensions.GlassBorderThickness,
    topAlpha: Float = 0.20f,
    bottomAlpha: Float = 0.08f,
    topColor: Color = Color.White,
    bottomColor: Color = Color.Black
): Modifier = this.border(
    width = strokeWidth,
    brush = Brush.verticalGradient(
        0.0f to topColor.copy(alpha = topAlpha),
        1.0f to bottomColor.copy(alpha = bottomAlpha)
    ),
    shape = shape
)

@Composable
fun Modifier.glassBorder(
    shape: Shape,
    strokeWidth: Dp = SettingsDimensions.GlassBorderThickness,
    topAlpha: Float = 0.20f,
    bottomAlpha: Float = 0.08f,
    baseColor: Color = Color.White
): Modifier {
    val tokens = LocalYumaDesignTokens.current
    val effectiveStrokeWidth = if (strokeWidth == SettingsDimensions.GlassBorderThickness) {
        (tokens.borderWidthDp * 0.7f).dp
    } else {
        strokeWidth
    }
    val alphaScale = (tokens.surfaceBorderAlpha / 0.22f).coerceIn(0f, 4f)
    val effectiveTopAlpha = (topAlpha * alphaScale).coerceIn(0f, 1f)
    val effectiveBottomAlpha = (bottomAlpha * alphaScale).coerceIn(0f, 1f)
    if (effectiveStrokeWidth <= 0.dp || (effectiveTopAlpha <= 0f && effectiveBottomAlpha <= 0f)) {
        return this
    }
    return glassStroke(
        shape = shape,
        strokeWidth = effectiveStrokeWidth,
        topAlpha = effectiveTopAlpha,
        bottomAlpha = effectiveBottomAlpha,
        topColor = baseColor,
        bottomColor = Color.Black
    )
}

@Composable
fun Modifier.coverBorder(
    shape: Shape,
    strokeWidth: Dp = SettingsDimensions.CoverBorderThickness,
    alpha: Float = SettingsDimensions.CoverBorderAlpha,
): Modifier {
    val tokens = LocalYumaDesignTokens.current
    val effectiveStrokeWidth = if (strokeWidth == SettingsDimensions.CoverBorderThickness) {
        tokens.borderWidthDp.dp
    } else {
        strokeWidth
    }
    val effectiveAlpha = if (alpha == SettingsDimensions.CoverBorderAlpha) {
        (alpha * (tokens.surfaceBorderAlpha / 0.22f)).coerceIn(0f, 1f)
    } else {
        alpha
    }
    if (effectiveStrokeWidth <= 0.dp || effectiveAlpha <= 0f) return this
    return border(
        width = effectiveStrokeWidth,
        color = Color.White.copy(alpha = effectiveAlpha),
        shape = shape,
    )
}

@Composable
fun Modifier.pseudoGlass(
    shape: Shape = DefaultGlassShape,
    pseudoBlur: PseudoBlur = PseudoBlur.default(),
): Modifier = this
    .clip(shape)
    .background(pseudoBlur.backgroundColor, shape)
    .then(
        if (pseudoBlur.strokeWidth > 0.dp && pseudoBlur.borderColor.alpha > 0f) {
            Modifier.border(pseudoBlur.strokeWidth, pseudoBlur.borderColor, shape)
        } else {
            Modifier
        }
    )

@Composable
fun Modifier.pseudoGlass(
    shape: Shape = DefaultGlassShape,
    position: YumaSegmentPosition = YumaSegmentPosition.Single,
    backgroundColor: Color = LocalYumaColors.current.glassBackground,
    borderColor: Color = LocalYumaColors.current.glassBorder,
    strokeWidth: Dp = SettingsDimensions.GlassBorderThickness,
    topAlpha: Float? = null,
    bottomAlpha: Float? = null,
): Modifier = pseudoGlass(
    shape = shape,
    pseudoBlur = PseudoBlur.default(
        position = position,
        backgroundColor = backgroundColor,
        borderColor = borderColor,
        strokeWidth = strokeWidth,
        topAlpha = topAlpha,
        bottomAlpha = bottomAlpha,
    )
)

@Composable
private fun resolveOpaqueMatteBackground(
    backgroundColor: Color,
    defaultGlassBackground: Color,
    artworkGlassBackground: Color,
): Color {
    if (backgroundColor == defaultGlassBackground) {
        return MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)
    }
    if (backgroundColor.alpha >= 0.99f) {
        return backgroundColor.copy(alpha = 1f)
    }
    val localArtworkSurface = LocalYumaArtworkSurfaceColor.current
    if (backgroundColor == artworkGlassBackground || localArtworkSurface != Color.Unspecified) {
        val artSurface = localArtworkSurface.takeOrElse { MaterialTheme.colorScheme.surfaceContainerHigh }
        val artAccent = LocalYumaArtworkAccentColor.current.takeOrElse { MaterialTheme.colorScheme.primary }
        val vibrantBase = lerp(artSurface, artAccent, 0.24f).copy(alpha = 1f)
        return lerp(vibrantBase, backgroundColor.copy(alpha = 1f), backgroundColor.alpha).copy(alpha = 1f)
    }
    val baseSurface = LocalYumaSurfaceColor.current
        .takeOrElse { MaterialTheme.colorScheme.surfaceContainerLow }
        .copy(alpha = 1f)
    return lerp(baseSurface, backgroundColor.copy(alpha = 1f), backgroundColor.alpha).copy(alpha = 1f)
}

@Composable
fun Modifier.yumaGlassCard(
    shape: Shape = rememberYumaCardShape(
        tokens = LocalYumaDesignTokens.current,
        radiusOverrideDp = (LocalYumaDesignTokens.current.cornerRadiusDp * (SettingsDimensions.GlassCornerRadius.value / 16f)).coerceAtMost(32f),
    ),
    backgroundColor: Color = LocalYumaColors.current.glassBackground,
    borderColor: Color = LocalYumaColors.current.glassBorder,
    strokeWidth: Dp = SettingsDimensions.GlassBorderThickness,
    position: YumaSegmentPosition = YumaSegmentPosition.Single,
    topAlpha: Float? = null,
    bottomAlpha: Float? = null,
    drawBorderOnTop: Boolean = false,
): Modifier {
    val tokens = LocalYumaDesignTokens.current
    val yumaColors = LocalYumaColors.current
    val defaultGlassBackground = yumaColors.glassBackground
    val effectiveBorderColor = borderColor.copy(
        alpha = (borderColor.alpha * (tokens.surfaceBorderAlpha / 0.22f)).coerceIn(0f, 1f),
    )

    // Mode 3: Pastel Pixel — 100% opaque matte surface via fast drawRect pixel strips.
    if (tokens.pixelCornersEnabled) {
        val pixelBg = resolveOpaqueMatteBackground(
            backgroundColor = backgroundColor,
            defaultGlassBackground = defaultGlassBackground,
            artworkGlassBackground = yumaColors.artworkGlassBackground,
        )
        val pixelBorderWidth = if (strokeWidth == SettingsDimensions.GlassBorderThickness) {
            tokens.borderWidthDp.dp
        } else {
            strokeWidth
        }
        val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        val topHighlight = Color.White.copy(alpha = if (isDark) 0.10f else 0.22f)
        val pixelRadiusDp = if (shape is YumaPixelRectShape) {
            maxOf(shape.topStartDp, shape.topEndDp, shape.bottomEndDp, shape.bottomStartDp)
        } else {
            (tokens.cornerRadiusDp * (SettingsDimensions.GlassCornerRadius.value / 16f)).coerceAtMost(32f)
        }
        return this.yumaPixelSurface(
            backgroundColor = pixelBg,
            borderColor = effectiveBorderColor,
            borderWidth = pixelBorderWidth,
            cornerRadiusDp = pixelRadiusDp,
            topHighlightColor = topHighlight,
            segmentPosition = position,
            drawBorderOnTop = drawBorderOnTop,
            tokens = tokens,
        )
    }

    // Mode 2: Strict Monochrome — solid opaque matte surface, no blur, no shadow, crisp thin border.
    if (tokens.bgEffectAlpha <= 0.001f) {
        val monoBg = resolveOpaqueMatteBackground(
            backgroundColor = backgroundColor,
            defaultGlassBackground = defaultGlassBackground,
            artworkGlassBackground = yumaColors.artworkGlassBackground,
        )
        val monoBorderWidth = if (strokeWidth == SettingsDimensions.GlassBorderThickness) {
            tokens.borderWidthDp.dp
        } else {
            strokeWidth
        }
        val monoBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(
            alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
        )
        return this
            .clip(shape)
            .background(monoBg, shape)
            .then(
                if (monoBorderWidth > 0.dp && monoBorderColor.alpha > 0f) {
                    Modifier.border(monoBorderWidth, monoBorderColor, shape)
                } else {
                    Modifier
                },
            )
    }

    // Mode 1: Default — preserve existing translucent glass visuals.
    val effectiveStrokeWidth = if (strokeWidth == SettingsDimensions.GlassBorderThickness) {
        (tokens.borderWidthDp * 0.7f).dp
    } else {
        strokeWidth
    }
    val isDefaultMode = !tokens.hardShadowEnabled && tokens.bgEffectAlpha == 0.12f
    val effectFraction = (tokens.bgEffectAlpha / 0.25f).coerceIn(0f, 1f)
    val effectiveBackgroundColor = when {
        isDefaultMode -> backgroundColor
        backgroundColor != defaultGlassBackground -> backgroundColor
        tokens.hardShadowEnabled -> {
            lerp(
                MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f),
                backgroundColor.copy(alpha = 1f),
                effectFraction,
            )
        }
        else -> {
            lerp(
                MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f),
                backgroundColor,
                effectFraction,
            )
        }
    }
    return pseudoGlass(
        shape = shape,
        position = position,
        backgroundColor = effectiveBackgroundColor,
        borderColor = effectiveBorderColor,
        strokeWidth = effectiveStrokeWidth,
        topAlpha = topAlpha,
        bottomAlpha = bottomAlpha,
    )
}
