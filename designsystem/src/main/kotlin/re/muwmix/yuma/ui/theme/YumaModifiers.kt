/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.modifier.modifierLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import re.muwmix.yuma.ui.haptics.LocalYumaHaptics
import re.muwmix.yuma.ui.settings.SettingsAnimations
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
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.yumaClickable(
    enabled: Boolean = true,
    pressedScale: Float = SettingsAnimations.PressScale,
    onLongClick: (() -> Unit)? = null,
    immediatePress: Boolean = true,
    onClick: () -> Unit
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val disableAnimations = LocalDisableAnimations.current
    val haptics = LocalYumaHaptics.current
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val currentEnabled by rememberUpdatedState(enabled)
    val hapticOnClick = remember(haptics) {
        {
            if (currentEnabled) {
                haptics.click()
                currentOnClick()
            }
        }
    }
    val resolvedOnLongClick = remember {
        {
            if (currentEnabled) {
                currentOnLongClick?.invoke()
            }
        }
    }

    if (disableAnimations) {
        return if (onLongClick != null) {
            this.combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                hapticFeedbackEnabled = false,
                onClick = hapticOnClick,
                onLongClick = resolvedOnLongClick,
            )
        } else {
            this.clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = hapticOnClick
            )
        }
    }

    val scaled = this.yumaPressScale(
        interactionSource = interactionSource,
        pressedScale = pressedScale,
        immediatePress = immediatePress,
        enabled = enabled,
    )

    return if (onLongClick != null) {
        scaled.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            hapticFeedbackEnabled = false,
            onClick = hapticOnClick,
            onLongClick = resolvedOnLongClick,
        )
    } else {
        scaled.clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = hapticOnClick
        )
    }
}

@Composable
fun Modifier.yumaToggleable(
    value: Boolean,
    enabled: Boolean = true,
    role: Role? = Role.Switch,
    pressedScale: Float = SettingsAnimations.PressScale,
    immediatePress: Boolean = true,
    onValueChange: (Boolean) -> Unit,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val disableAnimations = LocalDisableAnimations.current
    val haptics = LocalYumaHaptics.current
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentEnabled by rememberUpdatedState(enabled)
    val hapticOnValueChange = remember(haptics) {
        { next: Boolean ->
            if (currentEnabled) {
                if (next) haptics.toggleOn() else haptics.toggleOff()
                currentOnValueChange(next)
            }
        }
    }

    val scaled = if (disableAnimations || !enabled) {
        this
    } else {
        this.yumaPressScale(
            interactionSource = interactionSource,
            pressedScale = pressedScale,
            immediatePress = immediatePress,
        )
    }

    return scaled.toggleable(
        value = value,
        enabled = enabled,
        role = role,
        interactionSource = interactionSource,
        indication = null,
        onValueChange = hapticOnValueChange,
    )
}

@Composable
private fun Modifier.yumaPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float,
    immediatePress: Boolean,
    enabled: Boolean = true,
): Modifier {
    var isImmediatePressed by remember { mutableStateOf(false) }
    val interactionPressed by interactionSource.collectIsPressedAsState()
    val isPressed = enabled && if (immediatePress) isImmediatePressed else interactionPressed
    val hardShadowEnabled = LocalYumaDesignTokens.current.hardShadowEnabled

    val pressModifier = if (immediatePress) {
        this.pointerInput(enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                isImmediatePressed = true
                try {
                    val slop = viewConfiguration.touchSlop
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed || change.isConsumed) {
                            break
                        }
                        if ((change.position - down.position).getDistance() > slop) {
                            break
                        }
                    }
                } finally {
                    isImmediatePressed = false
                }
            }
        }
    } else {
        this
    }

    return if (hardShadowEnabled) {
        val density = LocalDensity.current
        val pressProgressState = animateFloatAsState(
            targetValue = if (isPressed) 1f else 0f,
            animationSpec = if (isPressed) {
                tween(durationMillis = 50, easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1.0f))
            } else {
                SettingsAnimations.pressSpring()
            },
            label = "yumaClickShift",
        )
        val maxShiftPx = with(density) { 2.dp.toPx() }
        val pressOffsetProvider: () -> Offset = remember(pressProgressState, maxShiftPx) {
            {
                val shift = maxShiftPx * pressProgressState.value
                Offset(shift, shift)
            }
        }
        pressModifier
            .graphicsLayer {
                val offset = pressOffsetProvider()
                scaleX = 1f
                scaleY = 1f
                translationX = offset.x
                translationY = offset.y
            }
            .modifierLocalProvider(ModifierLocalYumaPressOffset) { pressOffsetProvider }
    } else {
        val scaleState = animateFloatAsState(
            targetValue = if (isPressed) pressedScale else 1f,
            animationSpec = if (isPressed) {
                tween(durationMillis = 60, easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1.0f))
            } else {
                SettingsAnimations.pressSpring()
            },
            label = "yumaClickScale",
        )
        pressModifier.graphicsLayer {
            val scale = scaleState.value
            scaleX = scale
            scaleY = scale
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.yumaCombinedClickable(
    enabled: Boolean = true,
    pressedScale: Float = SettingsAnimations.PressScale,
    onLongClick: (() -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val disableAnimations = LocalDisableAnimations.current
    val haptics = LocalYumaHaptics.current

    val hapticOnClick = remember(onClick, haptics) {
        {
            haptics.click()
            onClick()
        }
    }

    val hapticOnLongClick = remember(onLongClick, haptics) {
        onLongClick?.let {
            {
                haptics.longPress()
                it()
            }
        }
    }

    if (disableAnimations || !enabled) {
        return this.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onLongClick = if (onLongClick != null) hapticOnLongClick else null,
            onDoubleClick = onDoubleClick,
            onClick = hapticOnClick
        )
    }

    val isPressedState = interactionSource.collectIsPressedAsState()
    val hardShadowEnabled = LocalYumaDesignTokens.current.hardShadowEnabled
    val feedbackModifier = if (hardShadowEnabled) {
        val density = LocalDensity.current
        val pressProgressState = animateFloatAsState(
            targetValue = if (isPressedState.value) 1f else 0f,
            animationSpec = if (isPressedState.value) {
                tween(durationMillis = 50, easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1.0f))
            } else {
                SettingsAnimations.pressSpring()
            },
            label = "yumaCombinedClickShift",
        )
        val maxShiftPx = with(density) { 2.dp.toPx() }
        val pressOffsetProvider: () -> Offset = remember(pressProgressState, maxShiftPx) {
            {
                val shift = maxShiftPx * pressProgressState.value
                Offset(shift, shift)
            }
        }
        this
            .graphicsLayer {
                val offset = pressOffsetProvider()
                scaleX = 1f
                scaleY = 1f
                translationX = offset.x
                translationY = offset.y
            }
            .modifierLocalProvider(ModifierLocalYumaPressOffset) { pressOffsetProvider }
    } else {
        val scaleState = animateFloatAsState(
            targetValue = if (isPressedState.value) pressedScale else 1f,
            animationSpec = if (isPressedState.value) {
                tween(durationMillis = 60, easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1.0f))
            } else {
                SettingsAnimations.pressSpring()
            },
            label = "yumaCombinedClickScale",
        )
        this.graphicsLayer {
            val scale = scaleState.value
            scaleX = scale
            scaleY = scale
        }
    }

    return feedbackModifier.combinedClickable(
        interactionSource = interactionSource,
        indication = null,
        enabled = enabled,
        onLongClick = if (onLongClick != null) hapticOnLongClick else null,
        onDoubleClick = onDoubleClick,
        onClick = hapticOnClick
    )
}
