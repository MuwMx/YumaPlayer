/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import re.muwmix.yuma.ui.component.glass.GlassPillBackground
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.glass.LocalGlassConfig
import re.muwmix.yuma.ui.component.glass.glassRoot
import re.muwmix.yuma.ui.component.glass.rememberGlassState

@Composable
internal fun PlayerBlurBackdrop(
    carousel: SongCarousel?,
    targetUrl: String?,
    needsBlur: Boolean,
    blurOverlayAlphaProvider: () -> Float,
    modifier: Modifier = Modifier,
    playerGlassState: GlassState = rememberGlassState(),
) {
    if (!needsBlur) return

    val painters = rememberPlayerBackgroundPainters(
        targetUrl = targetUrl,
        needsBlur = needsBlur
    )

    val currentConfig = LocalGlassConfig.current
    val fixedConfig = remember(currentConfig) {
        currentConfig.copy(blurStrengthPx = 55f, allowBlurInPixelMode = true)
    }
    val blurDisabled = fixedConfig.disableBlur

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = blurOverlayAlphaProvider()
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassRoot(
                    state = playerGlassState,
                    isActive = { blurOverlayAlphaProvider() > 0.005f },
                    drawOnScreen = { blurDisabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.S },
                )
        ) {
            if (carousel != null && carousel.slots.isNotEmpty()) {
                for (slot in carousel.slots) {
                    key(slot.uid) {
                        val slotUrl = slot.artworkUri?.trim()?.takeIf(String::isNotBlank)
                        val slotPainters = rememberPlayerBackgroundPainters(
                            targetUrl = slotUrl,
                            needsBlur = needsBlur
                        )
                        val isSlotVisible by remember(carousel, slot) {
                            derivedStateOf { carousel.crossfadeAlpha(slot) > 0f }
                        }
                        val blurPainter = slotPainters.currentBlurPainter
                        if (isSlotVisible && blurPainter != null) {
                            Image(
                                painter = blurPainter,
                                contentDescription = null,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        alpha = carousel.crossfadeAlpha(slot)
                                    },
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                }
            } else {
                val blurPainter = painters.currentBlurPainter
                if (blurPainter != null) {
                    Image(
                        painter = blurPainter,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            }
        }

        CompositionLocalProvider(LocalGlassConfig provides fixedConfig) {
            GlassPillBackground(
                state = playerGlassState,
                blurRadius = { 54f },
                tint = Color.Transparent,
                tileMode = Shader.TileMode.CLAMP,
                bleed = true,
                obscured = { blurOverlayAlphaProvider() <= 0.005f },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
