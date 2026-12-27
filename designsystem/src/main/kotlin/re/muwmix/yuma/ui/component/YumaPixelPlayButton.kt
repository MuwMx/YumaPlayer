/* YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License */

package re.muwmix.yuma.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.rememberYumaPixelOnColor
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface

@Composable
fun YumaPixelPlayButton(
    iconPainter: Painter,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 20.dp,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color? = null,
    standardContainerColor: Color = containerColor,
    standardContentColor: Color = contentColor ?: MaterialTheme.colorScheme.onPrimary,
    standardShape: Shape = CircleShape,
    cornerRadiusFactor: Float = 0.7f,
    maxCornerRadiusDp: Float = 10f,
    cornerRadiusDpOverride: Float? = null,
    borderWidthDp: Dp = Dp.Unspecified,
    hardShadowEnabled: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val tokens = LocalYumaDesignTokens.current
    val resolvedBg = if (tokens.pixelCornersEnabled) containerColor.copy(alpha = 1f) else standardContainerColor
    val resolvedFg = if (tokens.pixelCornersEnabled) {
        contentColor ?: rememberYumaPixelOnColor(resolvedBg)
    } else {
        standardContentColor
    }
    val resolvedCornerRadiusDp =
        cornerRadiusDpOverride ?: (tokens.cornerRadiusDp * cornerRadiusFactor).coerceAtMost(maxCornerRadiusDp)
    val resolvedBorderWidth = if (borderWidthDp == Dp.Unspecified) tokens.borderWidthDp.dp else borderWidthDp
    val pixelShadowShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = resolvedCornerRadiusDp)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .then(if (onClick != null) Modifier.yumaClickable(onClick = onClick) else Modifier)
            .yumaHardShadow(
                shape = if (tokens.pixelCornersEnabled) pixelShadowShape else standardShape,
                enabled = hardShadowEnabled,
                offsetX = 2.dp,
                offsetY = 2.dp,
            )
            .then(
                if (tokens.pixelCornersEnabled) {
                    Modifier.yumaPixelSurface(
                        backgroundColor = resolvedBg,
                        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                            alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                        ),
                        borderWidth = resolvedBorderWidth,
                        cornerRadiusDp = resolvedCornerRadiusDp,
                        tokens = tokens,
                    )
                } else {
                    Modifier
                        .clip(standardShape)
                        .background(standardContainerColor)
                },
            ),
    ) {
        Icon(
            painter = iconPainter,
            contentDescription = contentDescription,
            tint = resolvedFg,
            modifier = Modifier.size(iconSize),
        )
    }
}
