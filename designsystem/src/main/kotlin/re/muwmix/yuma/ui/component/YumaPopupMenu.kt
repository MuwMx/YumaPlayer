/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import re.muwmix.yuma.ui.component.glass.FrostTintAlpha
import re.muwmix.yuma.ui.component.glass.FrostedChromeGlass
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.glass.drawChromeOutline
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalDisableAnimations
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface

@Composable
fun YumaPopupMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    glassState: GlassState? = null,
    @Suppress("UNUSED_PARAMETER") blurRadius: Float = SettingsDimensions.BlurRadiusDefault,
    blurNavBar: Boolean = true,
    pureBlack: Boolean = false,
    paneTitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val expandedState = remember { MutableTransitionState(false) }
    expandedState.targetState = expanded

    if (!expandedState.currentState && !expandedState.targetState) return

    val disableAnimations = LocalDisableAnimations.current
    val transition = rememberTransition(expandedState, label = "YumaPopupMenu")
    val scale by transition.animateFloat(
        transitionSpec = {
            when {
                disableAnimations -> snap()
                false isTransitioningTo true -> spring(dampingRatio = 0.72f, stiffness = 520f)
                else -> tween(durationMillis = 120)
            }
        },
        label = "YumaPopupMenuScale",
    ) { isExpanded ->
        if (isExpanded) 1f else if (transition.currentState) 0.92f else 0.86f
    }
    val alpha by transition.animateFloat(
        transitionSpec = {
            when {
                disableAnimations -> snap()
                false isTransitioningTo true -> tween(durationMillis = 90)
                else -> tween(durationMillis = 120)
            }
        },
        label = "YumaPopupMenuAlpha",
    ) { isExpanded ->
        if (isExpanded) 1f else 0f
    }

    val layoutDirection = LocalLayoutDirection.current
    val transformOrigin = remember(layoutDirection) {
        if (layoutDirection == LayoutDirection.Ltr) {
            TransformOrigin(1f, 0f)
        } else {
            TransformOrigin(0f, 0f)
        }
    }

    val tokens = LocalYumaDesignTokens.current
    val menuRadiusDp = (tokens.cornerRadiusDp * (20f / 16f)).coerceAtMost(32f)
    val shape = rememberYumaCardShape(
        tokens = tokens,
        radiusOverrideDp = menuRadiusDp,
    )
    val surfaceColor = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainerHigh
    val isGlassActive = blurNavBar && glassState != null && !tokens.pixelCornersEnabled
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val pixelTopHighlight = Color.White.copy(alpha = if (isDark) 0.10f else 0.22f)
    val pixelBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(
        alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
    )
    val effectiveTintAlpha = if (tokens.bgEffectAlpha != 0.12f) {
        (FrostTintAlpha * (tokens.bgEffectAlpha / 0.12f)).coerceIn(0f, 0.95f)
    } else {
        FrostTintAlpha
    }
    val chromeOutlineAlpha = (tokens.surfaceBorderAlpha / 0.22f).coerceIn(0f, 1f)
    val fallbackBorderAlpha = (0.35f * (tokens.surfaceBorderAlpha / 0.22f)).coerceIn(0f, 1f)
    val fallbackBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = fallbackBorderAlpha)
    val fallbackBorderWidth = if (tokens.borderWidthDp != 1f) {
        (tokens.borderWidthDp * 0.7f).dp
    } else {
        SettingsDimensions.GlassBorderThickness
    }

    val density = LocalDensity.current
    val positionProvider = remember(density) { TopEndDropdownPositionProvider(density) }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        Box(
            modifier = modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                    this.transformOrigin = transformOrigin
                }
                .widthIn(min = 210.dp, max = 270.dp)
                .width(IntrinsicSize.Max)
                .then(
                    if (tokens.hardShadowEnabled) {
                        Modifier.yumaHardShadow(shape = shape, enabled = true)
                    } else {
                        Modifier.shadow(SettingsDimensions.BottomSheetShadowElevation, shape)
                    },
                )
                .then(
                    if (tokens.pixelCornersEnabled) {
                        Modifier.yumaPixelSurface(
                            backgroundColor = surfaceColor,
                            borderColor = pixelBorderColor,
                            borderWidth = tokens.borderWidthDp.dp,
                            cornerRadiusDp = menuRadiusDp,
                            topHighlightColor = pixelTopHighlight,
                            tokens = tokens,
                        )
                    } else {
                        Modifier
                            .clip(shape)
                            .then(
                                if (isGlassActive) {
                                    if (tokens.borderWidthDp > 0f && tokens.surfaceBorderAlpha > 0f) {
                                        Modifier.drawWithCache {
                                            val cornerRadiusPx = when (val outline = shape.createOutline(size, layoutDirection, this)) {
                                                is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
                                                else -> 20.dp.toPx()
                                            }
                                            onDrawWithContent {
                                                drawContent()
                                                drawChromeOutline(
                                                    topLeft = Offset.Zero,
                                                    size = size,
                                                    cornerRadius = cornerRadiusPx,
                                                    alpha = chromeOutlineAlpha,
                                                )
                                            }
                                        }
                                    } else {
                                        Modifier
                                    }
                                } else {
                                    Modifier
                                        .background(surfaceColor)
                                        .then(
                                            if (fallbackBorderWidth > 0.dp && fallbackBorderAlpha > 0f) {
                                                Modifier.border(
                                                    width = fallbackBorderWidth,
                                                    color = fallbackBorderColor,
                                                    shape = shape,
                                                )
                                            } else {
                                                Modifier
                                            },
                                        )
                                },
                            )
                    },
                )
                .then(
                    if (paneTitle != null) {
                        Modifier.semantics { this.paneTitle = paneTitle }
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (isGlassActive) {
                FrostedChromeGlass(
                    state = glassState,
                    pureBlack = pureBlack,
                    tintColor = surfaceColor,
                    tintAlpha = effectiveTintAlpha,
                    foundationColor = surfaceColor,
                    modifier = Modifier.matchParentSize(),
                )
            }
            CompositionLocalProvider(LocalYumaSurfaceColor provides surfaceColor) {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp),
                    content = content,
                )
            }
        }
    }
}

private class TopEndDropdownPositionProvider(
    private val density: Density,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val marginPx = with(density) { 8.dp.roundToPx() }
        val preferredX = if (layoutDirection == LayoutDirection.Ltr) {
            anchorBounds.right - popupContentSize.width
        } else {
            anchorBounds.left
        }
        val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
        val x = preferredX.coerceIn(marginPx, maxX)

        val belowY = anchorBounds.bottom
        val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)
        val y = belowY.coerceIn(marginPx, maxY)

        return IntOffset(x, y)
    }
}
