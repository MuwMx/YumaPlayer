/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.player_0

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import re.muwmix.yuma.ui.component.glass.BlurEffectCache
import re.muwmix.yuma.ui.component.glass.drawGlassNode
import re.muwmix.yuma.ui.component.glass.glassNodeHasContent
import re.muwmix.yuma.ui.component.glass.glassNodeHeight
import re.muwmix.yuma.ui.component.glass.glassNodeWidth
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import kotlin.time.Duration.Companion.milliseconds

private const val GLOW_TEXTURE_SIZE = 80
private val GlowRadiusDp = 32.dp

@Composable
fun PlayerCoverGlow(
    coverUrl: String?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    preferLiveGlass: Boolean = false,
) {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.S || LocalYumaDesignTokens.current.pixelCornersEnabled) return

    val canvasGlassState = LocalCanvasGlassState.current
    val useLiveGlass = preferLiveGlass && canvasGlassState != null
    if (!useLiveGlass && coverUrl.isNullOrBlank()) return

    val isLiveReady = useLiveGlass && canvasGlassState.hasContent
    val liveAlphaState = animateFloatAsState(
        targetValue = if (isLiveReady) 1f else 0f,
        animationSpec = tween(450),
        label = "LiveGlowAlpha",
    )
    val showStaticCover by remember { derivedStateOf { liveAlphaState.value < 1f } }
    val showLiveCanvas by remember { derivedStateOf { liveAlphaState.value > 0f } }

    var frameTick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(isLiveReady) {
        if (!isLiveReady) return@LaunchedEffect
        while (isActive) {
            withFrameNanos { frameTick = it }
            delay(75L.milliseconds)
        }
    }

    val context = LocalContext.current
    val density = LocalDensity.current
    val blurRadiusPx = remember(density) { with(density) { GlowRadiusDp.toPx() } }

    val glowShape = remember { RoundedCornerShape(26.dp) }

    val glowRenderEffect = remember(blurRadiusPx) {
        createGlowRenderEffect(blurRadiusPx)
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                renderEffect = glowRenderEffect
                alpha = 0.95f
                scaleX = 1.04f
                scaleY = 1.04f
            }
    ) {
        if (showStaticCover && !coverUrl.isNullOrBlank()) {
            val glowRequest = remember(coverUrl) {
                ImageRequest.Builder(context)
                    .data(coverUrl)
                    .memoryCacheKey("cover-glow:$coverUrl")
                    .diskCacheKey("palette:$coverUrl")
                    .size(GLOW_TEXTURE_SIZE, GLOW_TEXTURE_SIZE)
                    .allowHardware(true)
                    .build()
            }
            AsyncImage(
                model = glowRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp)
                    .graphicsLayer { alpha = 1f - liveAlphaState.value }
                    .clip(glowShape),
            )
        }
        if (showLiveCanvas) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp)
                    .graphicsLayer { alpha = liveAlphaState.value }
                    .clip(glowShape),
            ) {
                if (frameTick < 0L) return@Canvas
                val node = canvasGlassState?.renderNode
                if (node != null && glassNodeHasContent(node)) {
                    val nodeW = glassNodeWidth(node).toFloat()
                    val nodeH = glassNodeHeight(node).toFloat()
                    if (nodeW > 0f && nodeH > 0f && size.width > 0f && size.height > 0f) {
                        drawIntoCanvas { canvas ->
                            scale(
                                scaleX = size.width / nodeW,
                                scaleY = size.height / nodeH,
                                pivot = Offset.Zero,
                            ) {
                                canvas.nativeCanvas.drawGlassNode(node)
                            }
                        }
                    }
                }
            }
        }
    }
}

@androidx.annotation.RequiresApi(Build.VERSION_CODES.S)
private fun createGlowRenderEffect(radiusPx: Float): RenderEffect? {
    val r = BlurEffectCache.quantize(BlurEffectCache.effectiveRadius(radiusPx))
    if (r <= 0.5f) return null
    val blurEffect = android.graphics.RenderEffect.createBlurEffect(
        r,
        r,
        android.graphics.Shader.TileMode.CLAMP,
    )
    val colorFilterEffect = android.graphics.RenderEffect.createColorFilterEffect(
        android.graphics.ColorMatrixColorFilter(
            floatArrayOf(
                1.25f, 0f, 0f, 0f, 0f,
                0f, 1.25f, 0f, 0f, 0f,
                0f, 0f, 1.25f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    )
    return android.graphics.RenderEffect
        .createChainEffect(blurEffect, colorFilterEffect)
        .asComposeRenderEffect()
}