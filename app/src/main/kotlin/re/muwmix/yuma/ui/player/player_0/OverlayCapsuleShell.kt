/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaPixelSurface

internal object CapsuleDefaults {
    val Shape: Shape = RoundedCornerShape(24.dp)
    val Height: Dp = 64.dp
    val HorizontalPadding: Dp = 24.dp
    val Elevation: Dp = 12.dp
    val BottomSpacing: Dp = 8.dp

    @Composable
    fun topPadding(): Dp {
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        return if (statusBarTop > 0.dp) statusBarTop + 8.dp else 44.dp
    }

    @Composable
    fun totalHeaderHeight(): Dp = topPadding() + Height + BottomSpacing
}

@Composable
internal fun OverlayCapsuleShell(
    isBlurBackgroundEnabled: Boolean,
    darkMutedColor: Int,
    modifier: Modifier = Modifier,
    progressProvider: (() -> Float)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val capsuleColor = if (isBlurBackgroundEnabled) Color.Black else Color(darkMutedColor)
    val topPadding = CapsuleDefaults.topPadding()
    val tokens = LocalYumaDesignTokens.current
    val baseMuted = if (darkMutedColor != 0) Color(darkMutedColor).copy(alpha = 1f) else MaterialTheme.colorScheme.surfaceContainerHigh
    val pixelCapsuleColor = if (isBlurBackgroundEnabled) {
        lerp(MaterialTheme.colorScheme.surfaceContainerLowest, baseMuted, 0.72f).copy(alpha = 1f)
    } else {
        baseMuted
    }
    val pixelBorderColor = if (isBlurBackgroundEnabled) {
        lerp(baseMuted, MaterialTheme.colorScheme.onSurface, 0.28f).copy(alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f))
    } else {
        Color.Unspecified
    }

    Box(
        modifier = modifier
            .padding(top = topPadding, start = CapsuleDefaults.HorizontalPadding, end = CapsuleDefaults.HorizontalPadding)
            .fillMaxWidth()
            .height(CapsuleDefaults.Height)
            .then(
                if (progressProvider != null) {
                    Modifier.graphicsLayer {
                        val progress = progressProvider().coerceIn(0f, 1f)
                        alpha = progress
                        scaleX = 0.8f + (0.2f * progress)
                        scaleY = 0.8f + (0.2f * progress)
                    }
                } else {
                    Modifier
                }
            )
            .then(
                if (tokens.pixelCornersEnabled) {
                    Modifier.yumaPixelSurface(
                        backgroundColor = pixelCapsuleColor,
                        borderColor = pixelBorderColor,
                        borderWidth = if (isBlurBackgroundEnabled) tokens.borderWidthDp.dp else 0.dp,
                        cornerRadiusDp = tokens.cornerRadiusDp,
                        tokens = tokens,
                    )
                } else {
                    Modifier.background(capsuleColor, CapsuleDefaults.Shape)
                }
            )
    ) {
        content()

        if (isBlurBackgroundEnabled && !tokens.pixelCornersEnabled) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(BorderStroke(1.dp, Color(0x22FFFFFF)), CapsuleDefaults.Shape)
            )
        }
    }
}
