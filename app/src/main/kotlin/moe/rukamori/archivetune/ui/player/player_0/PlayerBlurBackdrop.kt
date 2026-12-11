/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.ui.player.player_0

import android.graphics.Shader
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
import moe.rukamori.archivetune.ui.component.glass.GlassPillBackground
import moe.rukamori.archivetune.ui.component.glass.GlassState
import moe.rukamori.archivetune.ui.component.glass.LocalGlassConfig
import moe.rukamori.archivetune.ui.component.glass.glassRoot
import moe.rukamori.archivetune.ui.component.glass.rememberGlassState

@Composable
internal fun PlayerBlurBackdrop(
    carousel: SongCarousel?,
    targetUrl: String?,
    needsBlur: Boolean,
    blurOverlayAlpha: Float,
    modifier: Modifier = Modifier,
    playerGlassState: GlassState = rememberGlassState(),
) {
    if (!needsBlur) return

    val painters = rememberPlayerBackgroundPainters(
        targetUrl = targetUrl,
        needsBlur = needsBlur
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = blurOverlayAlpha
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassRoot(playerGlassState)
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

        val currentConfig = LocalGlassConfig.current
        val fixedConfig = remember(currentConfig) {
            currentConfig.copy(blurStrengthPx = 55f)
        }
        CompositionLocalProvider(LocalGlassConfig provides fixedConfig) {
            GlassPillBackground(
                state = playerGlassState,
                blurRadius = { 54f },
                tint = Color.Black.copy(alpha = 0.35f),
                tileMode = Shader.TileMode.CLAMP,
                bleed = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
