/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.component.sheet

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.ui.theme.SheetMotionTokens

fun Modifier.yumaSheetBackdropRecession(
    progressProvider: () -> Float,
    alphaProvider: (() -> Float)? = null,
    enabled: Boolean = true,
): Modifier = composed {
    val animationsDisabled = LocalAnimationsDisabled.current
    if (!enabled || animationsDisabled) {
        if (alphaProvider != null) {
            Modifier.graphicsLayer {
                alpha = alphaProvider().coerceIn(0f, 1f)
            }
        } else {
            Modifier
        }
    } else {
        Modifier.graphicsLayer {
            val p = progressProvider().coerceIn(0f, 1f)
            val scale = 1f - SheetMotionTokens.BackdropRecessionDelta * p
            scaleX = scale
            scaleY = scale
            shape = RoundedCornerShape(SheetMotionTokens.BackdropMaxCornerRadius * p)
            clip = p > 0f
            if (alphaProvider != null) {
                alpha = alphaProvider().coerceIn(0f, 1f)
            }
            compositingStrategy = if (p > 0f && p < 1f) {
                CompositingStrategy.Offscreen
            } else {
                CompositingStrategy.Auto
            }
        }
    }
}
