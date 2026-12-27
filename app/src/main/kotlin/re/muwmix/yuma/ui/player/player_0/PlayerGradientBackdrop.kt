/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp

private class GradientBrushCache {
    private var bgColor: Color = Color.Unspecified
    private var glowTransition: Float = Float.NaN
    private var height: Float = Float.NaN
    private var brush: Brush? = null

    fun get(bg: Color, glow: Float, height: Float): Brush {
        val cached = brush
        if (cached != null && bgColor == bg && glowTransition == glow && this.height == height) {
            return cached
        }

        val charcoalTone = lerp(Color(0xFF080808), bg, 0.05f)
        val midTone = lerp(bg, Color(0xFF101010), 0.50f)
        val deepTone = lerp(bg, Color(0xFF060606), 0.90f)

        val stop0 = lerp(bg, charcoalTone, glow)
        val stop35 = lerp(bg, charcoalTone, glow)
        val stop70 = lerp(midTone, bg.copy(alpha = 0.70f), glow)
        val stop100 = lerp(deepTone, charcoalTone, glow)

        val newBrush = Brush.verticalGradient(
            0.0f to stop0,
            0.35f to stop35,
            0.70f to stop70,
            1.0f to stop100,
            startY = 0f,
            endY = height
        )

        bgColor = bg
        glowTransition = glow
        this.height = height
        brush = newBrush
        return newBrush
    }
}

@Composable
internal fun PlayerGradientBackdrop(
    carousel: SongCarousel?,
    colorProvider: () -> Color,
    glowTransition: Float,
    modifier: Modifier = Modifier,
) {
    val brushCache = remember { GradientBrushCache() }

    if (carousel != null && carousel.slots.isNotEmpty()) {
        for (slot in carousel.slots) {
            key(slot.uid) {
                Spacer(
                    modifier = modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = carousel.crossfadeAlpha(slot)
                        }
                        .drawBehind {
                            drawRect(
                                brush = brushCache.get(
                                    bg = colorProvider(),
                                    glow = glowTransition,
                                    height = size.height,
                                )
                            )
                        }
                )
            }
        }
    } else {
        Spacer(
            modifier = modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        brush = brushCache.get(
                            bg = colorProvider(),
                            glow = glowTransition,
                            height = size.height,
                        )
                    )
                }
        )
    }
}
