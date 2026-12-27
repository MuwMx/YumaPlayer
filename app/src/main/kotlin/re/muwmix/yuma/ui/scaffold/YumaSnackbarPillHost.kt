/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.scaffold

import android.graphics.Shader
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.delay
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.constants.DisableBlurKey
import re.muwmix.yuma.ui.component.glass.GlassPillBackground
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.glass.LocalGlassConfig
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import re.muwmix.yuma.utils.rememberPreference

private val PillNeckMaxHeight = 24.dp
private val PillEnterOffset = 36.dp
private val PillExitOffset = 30.dp
private const val PillMaxWidthDp = 420

class YumaSnackbarVisuals(
    override val message: String,
    override val actionLabel: String? = null,
    override val withDismissAction: Boolean = false,
    override val duration: SnackbarDuration = SnackbarDuration.Short,
    @DrawableRes val iconRes: Int? = null,
) : SnackbarVisuals

private class DetachPillShape(
    private val path: Path,
    private val neckFactor: Float,
    private val maxNeckPx: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = size.width
        val h = size.height
        val pillTop = maxNeckPx.coerceAtMost(h * 0.4f)
        val pillHeight = (h - pillTop).coerceAtLeast(1f)
        val r = (pillHeight / 2f).coerceAtMost(w / 2f)
        if (neckFactor <= 0.001f) {
            return Outline.Rounded(
                RoundRect(
                    left = 0f,
                    top = pillTop,
                    right = w,
                    bottom = h,
                    cornerRadius = CornerRadius(r, r),
                ),
            )
        }
        val cx = w / 2f
        val neckTopY = pillTop - pillTop * neckFactor
        val halfBase = (w * 0.34f).coerceAtMost(((w - 2f * r) / 2f).coerceAtLeast(0f))
        val halfTip = halfBase * lerp(0.55f, 0.9f, neckFactor)
        val halfWaist = halfTip * 0.42f
        val waistY = lerp(pillTop, neckTopY, 0.52f)

        path.rewind()
        path.moveTo(r, h)
        path.arcTo(
            rect = Rect(0f, pillTop, 2f * r, h),
            startAngleDegrees = 90f,
            sweepAngleDegrees = 180f,
            forceMoveTo = false,
        )
        path.lineTo(cx - halfBase, pillTop)
        path.cubicTo(
            x1 = cx - halfBase * 0.65f, y1 = pillTop,
            x2 = cx - halfWaist, y2 = waistY,
            x3 = cx - halfTip, y3 = neckTopY,
        )
        path.lineTo(cx + halfTip, neckTopY)
        path.cubicTo(
            x1 = cx + halfWaist, y1 = waistY,
            x2 = cx + halfBase * 0.65f, y2 = pillTop,
            x3 = cx + halfBase, y3 = pillTop,
        )
        path.lineTo(w - r, pillTop)
        path.arcTo(
            rect = Rect(w - 2f * r, pillTop, w, h),
            startAngleDegrees = -90f,
            sweepAngleDegrees = 180f,
            forceMoveTo = false,
        )
        path.close()
        return Outline.Generic(path)
    }
}

@Composable
internal fun YumaSnackbarPillHost(
    hostState: SnackbarHostState,
    glassState: GlassState?,
    blurRadius: Float,
    pureBlack: Boolean,
    modifier: Modifier = Modifier,
) {
    val currentSnackbarData = hostState.currentSnackbarData
    val accessibilityManager = LocalAccessibilityManager.current
    val animationsDisabled = LocalAnimationsDisabled.current
    val density = LocalDensity.current
    val enterOffsetPx = with(density) { PillEnterOffset.toPx() }
    val exitOffsetPx = with(density) { PillExitOffset.toPx() }

    LaunchedEffect(currentSnackbarData) {
        if (currentSnackbarData != null) {
            val duration = currentSnackbarData.visuals.duration.toMillis(
                hasAction = currentSnackbarData.visuals.actionLabel != null,
                accessibilityManager = accessibilityManager,
            )
            delay(duration)
            currentSnackbarData.dismiss()
        }
    }

    var renderedData by remember { mutableStateOf(currentSnackbarData) }
    var isExiting by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(currentSnackbarData, animationsDisabled) {
        if (currentSnackbarData != null) {
            if (animationsDisabled) {
                isExiting = false
                renderedData = currentSnackbarData
                progress.snapTo(1f)
                return@LaunchedEffect
            }
            if (renderedData != null && renderedData !== currentSnackbarData) {
                isExiting = true
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 120),
                )
            }
            isExiting = false
            renderedData = currentSnackbarData
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 140f),
            )
        } else if (renderedData != null) {
            if (animationsDisabled) {
                isExiting = false
                progress.snapTo(0f)
                renderedData = null
            } else {
                isExiting = true
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 300),
                )
                renderedData = null
                isExiting = false
            }
        }
    }

    val data = renderedData
    if (data != null) {
        Box(
            modifier = modifier.graphicsLayer {
                val p = progress.value
                transformOrigin = TransformOrigin(0.5f, 0f)
                if (isExiting) {
                    scaleX = lerp(0.9f, 1f, p)
                    scaleY = lerp(0.75f, 1f, p)
                    translationY = -exitOffsetPx * (1f - p)
                    alpha = p.coerceIn(0f, 1f)
                } else {
                    scaleX = lerp(0.86f, 1f, p).coerceAtLeast(0f)
                    scaleY = lerp(0.68f, 1f, p).coerceAtLeast(0f)
                    translationY = -enterOffsetPx * (1f - p)
                    alpha = (p / 0.2f).coerceIn(0f, 1f)
                }
            },
            contentAlignment = Alignment.TopCenter,
        ) {
            val p = progress.value
            val neckFactor = if (p >= 0.85f) 0f else (1f - p / 0.85f).coerceIn(0f, 1f)
            val contentAlpha = if (isExiting) {
                ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)
            } else {
                ((p - 0.32f) / 0.48f).coerceIn(0f, 1f)
            }
            YumaSnackbarPill(
                data = data,
                glassState = glassState,
                blurRadius = blurRadius,
                pureBlack = pureBlack,
                neckFactor = neckFactor,
                contentAlpha = contentAlpha,
            )
        }
    }
}

@Composable
private fun YumaSnackbarPill(
    data: SnackbarData,
    glassState: GlassState?,
    blurRadius: Float,
    pureBlack: Boolean,
    neckFactor: Float,
    contentAlpha: Float,
) {
    val glassConfig = LocalGlassConfig.current
    val (disableBlurPref) = rememberPreference(DisableBlurKey, false)
    val yumaColors = LocalYumaColors.current
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.surface.luminance() < 0.5f
    val maxNeckPx = with(LocalDensity.current) { PillNeckMaxHeight.toPx() }
    val neckPath = remember { Path() }
    val pillShape = remember(neckFactor, maxNeckPx) {
        DetachPillShape(neckPath, neckFactor, maxNeckPx)
    }

    val tokens = LocalYumaDesignTokens.current
    val isPixel = tokens.pixelCornersEnabled
    val isBlurActive = !isPixel &&
        glassState != null &&
        !glassConfig.disableBlur &&
        !disableBlurPref &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val baseSurface = when {
        pureBlack && isDark -> Color(0xFF141414)
        else -> colorScheme.surfaceContainerHigh
    }
    val contentColor = colorScheme.onSurface
    val borderColor = if (isBlurActive) {
        yumaColors.glassBorder
    } else {
        colorScheme.outlineVariant.copy(alpha = 0.5f)
    }
    val borderWidth = if (isBlurActive) SettingsDimensions.GlassBorderThickness else 1.dp

    Box(
        modifier = Modifier
            .widthIn(max = PillMaxWidthDp.dp)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                dismiss {
                    data.dismiss()
                    true
                }
            }
            .then(
                if (isPixel) {
                    Modifier
                        .yumaClickable(
                            pressedScale = 0.97f,
                            onClick = { data.dismiss() },
                        )
                        .yumaPixelSurface(
                            backgroundColor = baseSurface,
                            borderColor = colorScheme.outlineVariant.copy(alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f)),
                            borderWidth = tokens.borderWidthDp.dp,
                            cornerRadiusDp = tokens.cornerRadiusDp,
                            tokens = tokens,
                        )
                } else {
                    Modifier
                        .shadow(
                            elevation = 8.dp,
                            shape = pillShape,
                            clip = false,
                        )
                        .yumaClickable(
                            pressedScale = 0.97f,
                            onClick = { data.dismiss() },
                        )
                        .clip(pillShape)
                        .then(
                            if (isBlurActive) {
                                Modifier
                            } else {
                                Modifier.background(baseSurface, pillShape)
                            },
                        )
                        .border(
                            width = borderWidth,
                            color = borderColor,
                            shape = pillShape,
                        )
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (isBlurActive) {
            GlassPillBackground(
                state = glassState,
                blurRadius = { blurRadius },
                tint = baseSurface.copy(alpha = 0.72f),
                foundationColor = baseSurface.copy(alpha = 0.86f),
                shape = pillShape,
                tileMode = Shader.TileMode.CLAMP,
                bleed = true,
                modifier = Modifier.matchParentSize(),
            )
        }

        Row(
            modifier = Modifier
                .then(if (isPixel) Modifier else Modifier.padding(top = PillNeckMaxHeight))
                .graphicsLayer {
                    alpha = contentAlpha
                    translationY = -8f * (1f - contentAlpha)
                }
                .padding(start = 10.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val customVisuals = data.visuals as? YumaSnackbarVisuals
            if (customVisuals == null || customVisuals.iconRes != null) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .then(
                            if (isPixel) {
                                Modifier.yumaPixelSurface(
                                    backgroundColor = colorScheme.primaryContainer,
                                    borderColor = colorScheme.primary.copy(alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f)),
                                    borderWidth = tokens.borderWidthDp.dp,
                                    cornerRadiusDp = (tokens.cornerRadiusDp / 2f).coerceAtMost(6f),
                                    tokens = tokens,
                                )
                            } else {
                                Modifier.background(
                                    color = colorScheme.primary.copy(alpha = if (isDark) 0.22f else 0.14f),
                                    shape = CircleShape,
                                )
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (customVisuals?.iconRes != null) {
                        Icon(
                            painter = painterResource(customVisuals.iconRes),
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            Text(
                text = data.visuals.message,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )

            data.visuals.actionLabel?.let { actionLabel ->
                Box(
                    modifier = Modifier
                        .yumaClickable(
                            pressedScale = 0.94f,
                            onClick = { data.performAction() },
                        )
                        .then(
                            if (isPixel) {
                                Modifier.yumaPixelSurface(
                                    backgroundColor = colorScheme.primaryContainer,
                                    borderColor = colorScheme.primary.copy(alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f)),
                                    borderWidth = tokens.borderWidthDp.dp,
                                    cornerRadiusDp = (tokens.cornerRadiusDp / 2f).coerceAtMost(6f),
                                    tokens = tokens,
                                )
                            } else {
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(colorScheme.primary.copy(alpha = if (isDark) 0.18f else 0.12f))
                            },
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.primary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun SnackbarDuration.toMillis(
    hasAction: Boolean,
    accessibilityManager: AccessibilityManager?,
): Long {
    val original = when (this) {
        SnackbarDuration.Indefinite -> Long.MAX_VALUE
        SnackbarDuration.Long -> 10_000L
        SnackbarDuration.Short -> 4_000L
    }
    if (accessibilityManager == null) {
        return original
    }
    return accessibilityManager.calculateRecommendedTimeoutMillis(
        originalTimeoutMillis = original,
        containsIcons = true,
        containsText = true,
        containsControls = hasAction,
    )
}
