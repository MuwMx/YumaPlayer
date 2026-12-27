/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component.glass

import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import java.util.Locale
import kotlin.math.ceil

enum class GlassBlurQuality {
    LOW,
    HIGH,
}

private val StrongGlassChips = listOf(
    "sm8350", "sm8450", "sm8475", "sm8550", "sm8635", "sm8650", "sm8750",
    "mt6983", "mt6985", "mt6989", "mt6991",
)

val DefaultGlassBlurQuality: GlassBlurQuality by lazy {
    val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL.lowercase(Locale.ROOT) else ""
    val strong = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        (Build.VERSION.MEDIA_PERFORMANCE_CLASS >= Build.VERSION_CODES.S || StrongGlassChips.any { soc.startsWith(it) })
    if (strong) GlassBlurQuality.HIGH else GlassBlurQuality.LOW
}

@Immutable
data class GlassConfig(
    val disableBlur: Boolean = false,
    val blurStrengthPx: Float = 25f,
    val enableProgressiveBlur: Boolean = true,
    val quality: GlassBlurQuality = DefaultGlassBlurQuality,
    val allowBlurInPixelMode: Boolean = false,
)

val LocalGlassConfig = staticCompositionLocalOf { GlassConfig() }

@Stable
class GlassState {
    // Typed as Any? so API 29 RenderNode never leaks into class verification on API 26-28.
    var renderNode by mutableStateOf<Any?>(null)
    var rootPosition by mutableStateOf(Offset.Zero)
    var hasContent by mutableStateOf(false)

    fun discard() {
        hasContent = false
        val node = renderNode ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) glassNodeDiscard(node)
    }
}

@Composable
fun rememberGlassState(): GlassState = remember { GlassState() }

val LocalGlassState = staticCompositionLocalOf<GlassState?> { null }

@RequiresApi(Build.VERSION_CODES.Q)
private fun glassNodeDiscard(node: Any) {
    (node as RenderNode).discardDisplayList()
}

@RequiresApi(Build.VERSION_CODES.Q)
internal fun glassNodeFor(existing: Any?, width: Int, height: Int): Any =
    (existing as? RenderNode ?: RenderNode("GlassRoot")).apply { setPosition(0, 0, width, height) }

@RequiresApi(Build.VERSION_CODES.Q)
fun glassNodeHasContent(node: Any): Boolean = (node as? RenderNode)?.hasDisplayList() == true

@RequiresApi(Build.VERSION_CODES.Q)
fun glassNodeWidth(node: Any): Int =
    (node as? RenderNode)?.takeIf { it.hasDisplayList() }?.width ?: 0

@RequiresApi(Build.VERSION_CODES.Q)
fun glassNodeHeight(node: Any): Int =
    (node as? RenderNode)?.takeIf { it.hasDisplayList() }?.height ?: 0

@RequiresApi(Build.VERSION_CODES.Q)
internal fun glassNodeBeginRecording(node: Any): android.graphics.Canvas = (node as RenderNode).beginRecording()

@RequiresApi(Build.VERSION_CODES.Q)
internal fun glassNodeEndRecording(node: Any) {
    (node as RenderNode).endRecording()
}

@RequiresApi(Build.VERSION_CODES.Q)
fun android.graphics.Canvas.drawGlassNode(node: Any) {
    (node as? RenderNode)?.let { drawRenderNode(it) }
}

@RequiresApi(Build.VERSION_CODES.Q)
private fun damageNode(width: Int, height: Int): Any =
    RenderNode("DamageBoundary").apply {
        setPosition(0, 0, width, height)
        // Only a RenderNode that clips to its bounds restricts damage to its own rectangle;
        // Compose's outline-clipped layers dirty the whole parent.
        setClipToBounds(true)
    }

@RequiresApi(Build.VERSION_CODES.Q)
private fun damageNodeBeginRecording(node: Any): android.graphics.Canvas = (node as RenderNode).beginRecording()

@RequiresApi(Build.VERSION_CODES.Q)
private fun damageNodeEndRecording(node: Any) {
    (node as RenderNode).endRecording()
}

@RequiresApi(Build.VERSION_CODES.Q)
private fun android.graphics.Canvas.drawDamageNode(node: Any) {
    drawRenderNode(node as RenderNode)
}

/**
 * Isolates animated content inside a clipped RenderNode so repaints only dirty this bounds
 * rather than invalidating the parent glassRoot. Use only where nothing draws outside bounds.
 */
fun Modifier.damageBoundary(): Modifier =
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        this
    } else {
        this.drawWithCache {
            val width = size.width.toInt()
            val height = size.height.toInt()
            val node = if (width > 0 && height > 0) damageNode(width, height) else null
            onDrawWithContent {
                val target = drawContext.canvas
                if (node == null || !target.nativeCanvas.isHardwareAccelerated) {
                    drawContent()
                    return@onDrawWithContent
                }
                drawContext.canvas = Canvas(damageNodeBeginRecording(node))
                try {
                    drawContent()
                } finally {
                    drawContext.canvas = target
                    damageNodeEndRecording(node)
                }
                target.nativeCanvas.drawDamageNode(node)
            }
        }
            .graphicsLayer()
    }

fun Modifier.glassRoot(
    state: GlassState,
    isActive: () -> Boolean = { true },
    drawOnScreen: () -> Boolean = { true },
): Modifier = this
    .onGloballyPositioned { state.rootPosition = it.positionOnScreen() }
    .drawWithCache {
        val width = size.width.toInt()
        val height = size.height.toInt()

        val node: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && width > 0 && height > 0) {
            glassNodeFor(state.renderNode, width, height)
        } else {
            state.hasContent = false
            null
        }

        state.renderNode = node

        onDrawWithContent {
            val drawContextCanvas = drawContext.canvas
            val hasDisplayList = node != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                glassNodeHasContent(node)
            if (node != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (isActive() || !hasDisplayList) &&
                drawContextCanvas.nativeCanvas.isHardwareAccelerated
            ) {
                val nativeCanvas = glassNodeBeginRecording(node)
                val composeCanvas = Canvas(nativeCanvas)

                drawContext.canvas = composeCanvas
                try {
                    drawContent()
                } finally {
                    drawContext.canvas = drawContextCanvas
                    glassNodeEndRecording(node)
                    state.hasContent = true
                }

                if (drawOnScreen() && glassNodeHasContent(node)) {
                    drawIntoCanvas { it.nativeCanvas.drawGlassNode(node) }
                }
            } else {
                state.hasContent = hasDisplayList
                if (drawOnScreen()) {
                    drawContent()
                }
            }
        }
    }

internal fun glassDownscale(effectiveRadius: Float, low: Boolean = false): Int = when {
    effectiveRadius >= 64f -> 4
    low && effectiveRadius >= 32f -> 4
    effectiveRadius >= 16f -> 2
    low && effectiveRadius >= 2f -> 2
    else -> 1
}

internal fun Modifier.bleed(margin: () -> Int): Modifier = layout { measurable, constraints ->
    val m = margin().coerceAtLeast(0)
    val width = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
    val height = if (constraints.hasBoundedHeight) constraints.maxHeight else constraints.minHeight
    val placeable = measurable.measure(Constraints.fixed(width + m * 2, height + m * 2))
    layout(width, height) { placeable.place(-m, -m) }
}

private class FullSize {
    var width = 0
    var height = 0
}

private fun Modifier.downscaledLayout(downscale: () -> Int, full: FullSize): Modifier = layout { measurable, constraints ->
    val k = downscale().coerceAtLeast(1)
    val fullWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
    val fullHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else 0
    full.width = fullWidth
    full.height = fullHeight
    val placeable = measurable.measure(
        Constraints.fixed((fullWidth + k - 1) / k, (fullHeight + k - 1) / k),
    )
    layout(fullWidth, fullHeight) { placeable.place(0, 0) }
}

private class MaskedEffectCache {
    var radius = -1f
    var width = -1f
    var height = -1f
    var tileOrdinal = -1
    var mask: Brush? = null
    var effect: RenderEffect? = null
}

@RequiresApi(Build.VERSION_CODES.S)
private fun maskedBlurEffect(radius: Float, tileMode: Shader.TileMode, mask: Shader): RenderEffect {
    val content = if (radius > 0.5f) {
        android.graphics.RenderEffect.createBlurEffect(radius, radius, tileMode)
    } else {
        android.graphics.RenderEffect.createOffsetEffect(0f, 0f)
    }
    return android.graphics.RenderEffect.createBlendModeEffect(
        content,
        android.graphics.RenderEffect.createShaderEffect(mask),
        android.graphics.BlendMode.DST_IN,
    ).asComposeRenderEffect()
}

@Composable
fun DownscaledBlur(
    radius: () -> Float,
    tileMode: Shader.TileMode? = null,
    mask: Brush? = null,
    modifier: Modifier = Modifier,
    offscreen: (() -> Boolean)? = null,
    growDown: Boolean? = null,
    growAcross: Boolean = false,
    growRamp: Float = 1f,
    obscured: (() -> Boolean)? = null,
    draw: DrawScope.(fullSize: Size) -> Unit,
) {
    val config = LocalGlassConfig.current
    val pixelMode = LocalYumaDesignTokens.current.pixelCornersEnabled && !config.allowBlurInPixelMode
    if (!pixelMode && growDown != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ProgressiveBlurBands(radius, mask, modifier, offscreen, growDown, growAcross, growRamp, obscured, draw)
        return
    }
    val blurDisabled = config.disableBlur || pixelMode
    val currentRadius by rememberUpdatedState(radius)
    val currentOffscreen by rememberUpdatedState(offscreen)
    val currentObscured by rememberUpdatedState(obscured)
    val low = config.quality == GlassBlurQuality.LOW
    val downscale by remember(low, pixelMode) {
        derivedStateOf { if (pixelMode) 1 else glassDownscale(currentRadius(), low) }
    }
    val maskCache = remember { MaskedEffectCache() }
    val full = remember { FullSize() }

    Box(
        modifier = modifier
            .clipToBounds()
            .then(
                if (mask != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    Modifier
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(brush = mask, blendMode = BlendMode.DstIn)
                        }
                } else {
                    Modifier
                },
            ),
    ) {
        Canvas(
            modifier = Modifier
                .downscaledLayout({ downscale }, full)
                .graphicsLayer {
                    if (currentObscured?.invoke() == true) {
                        renderEffect = null
                        return@graphicsLayer
                    }
                    val k = downscale.toFloat()
                    scaleX = k
                    scaleY = k
                    transformOrigin = TransformOrigin(0f, 0f)
                    val r = if (pixelMode) 0f else currentRadius() / k
                    renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && r > 0.5f) {
                        val mode = tileMode ?: Shader.TileMode.DECAL
                        if (mask is ShaderBrush) {
                            if (size.minDimension <= 0f) {
                                null
                            } else {
                                val quantized = BlurEffectCache.quantize(r)
                                val cache = maskCache
                                if (cache.effect == null || cache.radius != quantized || cache.width != size.width ||
                                    cache.height != size.height || cache.tileOrdinal != mode.ordinal || cache.mask != mask
                                ) {
                                    cache.effect = maskedBlurEffect(quantized, mode, mask.createShader(size))
                                    cache.radius = quantized
                                    cache.width = size.width
                                    cache.height = size.height
                                    cache.tileOrdinal = mode.ordinal
                                    cache.mask = mask
                                }
                                cache.effect
                            }
                        } else {
                            BlurEffectCache.get(r, mode, disableBlur = blurDisabled)
                        }
                    } else {
                        null
                    }
                    compositingStrategy = if (currentOffscreen?.invoke() == true) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                    clip = true
                },
        ) {
            if (currentObscured?.invoke() == true) return@Canvas
            val k = downscale.toFloat()
            val fullSize = Size(full.width.toFloat(), full.height.toFloat())
            scale(1f / k, 1f / k, pivot = Offset.Zero) { draw(fullSize) }
        }
    }
}

@Composable
fun GlassPillBackground(
    state: GlassState?,
    blurRadius: () -> Float = { 24f },
    tint: Color = Color.Transparent,
    foundationColor: Color? = null,
    shape: Shape? = null,
    // Null resolves to Shader.TileMode.DECAL inside the API 31+ guard to avoid NoSuchFieldError on API < 31.
    tileMode: Shader.TileMode? = null,
    mask: Brush? = null,
    accentWash: (() -> Color)? = null,
    bleed: Boolean = false,
    progressive: GlassFadeDirection? = null,
    progressiveRamp: Float = 1f,
    obscured: (() -> Boolean)? = null,
    modifier: Modifier = Modifier,
) {
    val config = LocalGlassConfig.current
    val pixelMode = LocalYumaDesignTokens.current.pixelCornersEnabled && !config.allowBlurInPixelMode
    val blurDisabled = config.disableBlur || pixelMode
    var position by remember { mutableStateOf(Offset.Zero) }
    val currentBlurRadius by rememberUpdatedState(blurRadius)

    val radius = {
        if (blurDisabled) {
            0f
        } else {
            BlurEffectCache.effectiveRadius(
                radius = currentBlurRadius() * (config.blurStrengthPx / 25f),
                disableBlur = false,
            )
        }
    }

    DownscaledBlur(
        radius = radius,
        tileMode = tileMode,
        mask = mask,
        growDown = progressive?.let { it == GlassFadeDirection.TopToBottom },
        growRamp = progressiveRamp,
        obscured = obscured,
        modifier = modifier
            .then(if (shape != null) Modifier.clip(shape) else Modifier)
            .then(
                if (!blurDisabled && bleed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    config.quality == GlassBlurQuality.HIGH
                ) {
                    Modifier.bleed {
                        val raw = ceil(radius()).toInt()
                        if (raw <= 0) 0 else ((raw + 15) / 16) * 16
                    }
                } else {
                    Modifier
                },
            )
            .onGloballyPositioned {
                position = it.positionOnScreen()
            },
    ) { fullSize ->
        if (foundationColor != null) {
            drawRect(color = foundationColor, size = fullSize)
        }
        if (!blurDisabled && state != null) {
            val node = state.renderNode
            if (node != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && glassNodeHasContent(node)) {
                val relX = position.x - state.rootPosition.x
                val relY = position.y - state.rootPosition.y
                translate(left = -relX, top = -relY) {
                    drawIntoCanvas { it.nativeCanvas.drawGlassNode(node) }
                }
            }
        }
        if (tint != Color.Transparent) {
            drawRect(color = tint, size = fullSize)
        }
        val wash = accentWash?.invoke()
        if (wash != null && wash.alpha > 0f) {
            drawRect(color = wash, size = fullSize)
        }
    }
}

enum class GlassFadeDirection {
    TopToBottom,
    BottomToTop,
}

private val FlatBarEdgeColor = Color.White.copy(alpha = 0.16f)
private val FlatBarEdgeWidth = 1.dp

const val FlatBarScrimAlpha = 0.45f

@Composable
fun ProgressiveGlassBackground(
    state: GlassState?,
    maxBlurRadius: () -> Float = { 24f },
    tint: Color = Color.Transparent,
    foundationColor: Color? = null,
    direction: GlassFadeDirection = GlassFadeDirection.TopToBottom,
    modifier: Modifier = Modifier,
    steps: Int = 5,
    obscured: (() -> Boolean)? = null,
) {
    val config = LocalGlassConfig.current
    val pixelMode = LocalYumaDesignTokens.current.pixelCornersEnabled && !config.allowBlurInPixelMode
    val blurDisabled = config.disableBlur || pixelMode

    if (!config.enableProgressiveBlur || blurDisabled) {
        Box(
            modifier = modifier
                .clipToBounds()
                .drawWithContent {
                    drawContent()
                    val line = FlatBarEdgeWidth.toPx()
                    val y = if (direction == GlassFadeDirection.TopToBottom) 0f else size.height - line
                    drawRect(FlatBarEdgeColor, topLeft = Offset(0f, y), size = Size(size.width, line))
                },
        ) {
            GlassPillBackground(
                state = state,
                blurRadius = maxBlurRadius,
                tint = tint,
                foundationColor = foundationColor,
                tileMode = Shader.TileMode.CLAMP,
                bleed = !blurDisabled,
                obscured = obscured,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    // API < 31 degrades cleanly to a single gradient-masked foundation/tint scrim without stacked blur passes.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        val fade = 1f / steps.coerceAtLeast(1)
        val mask = remember(direction, fade) {
            if (direction == GlassFadeDirection.TopToBottom) {
                Brush.verticalGradient(0f to Color.Transparent, fade to Color.Black, 1f to Color.Black)
            } else {
                Brush.verticalGradient(0f to Color.Black, (1f - fade) to Color.Black, 1f to Color.Transparent)
            }
        }
        Box(modifier = modifier) {
            GlassPillBackground(
                state = state,
                blurRadius = { 0f },
                tint = tint,
                foundationColor = foundationColor,
                mask = mask,
                obscured = obscured,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val fade = 1f / steps.coerceAtLeast(1)
        val mask = remember(direction, fade) {
            if (direction == GlassFadeDirection.TopToBottom) {
                Brush.verticalGradient(0f to Color.Transparent, fade to Color.Black, 1f to Color.Black)
            } else {
                Brush.verticalGradient(0f to Color.Black, (1f - fade) to Color.Black, 1f to Color.Transparent)
            }
        }
        Box(modifier = modifier) {
            GlassPillBackground(
                state = state,
                blurRadius = maxBlurRadius,
                tint = tint,
                foundationColor = foundationColor,
                mask = mask,
                progressive = direction,
                obscured = obscured,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    val effectiveSteps = if (config.quality == GlassBlurQuality.LOW) steps.coerceAtMost(3) else steps
    Box(modifier = modifier) {
        for (i in 1..effectiveSteps) {
            val fraction = i.toFloat() / effectiveSteps
            val radiusProvider = { maxBlurRadius() * (fraction * fraction) }
            val fadeStart = (i - 1).toFloat() / effectiveSteps
            val heightFraction = 1f - fadeStart

            if (heightFraction > 0f) {
                val internalFadeDistance = (1f / effectiveSteps) / heightFraction
                val mask = remember(direction, internalFadeDistance) {
                    if (direction == GlassFadeDirection.TopToBottom) {
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            internalFadeDistance to Color.Black,
                            1f to Color.Black,
                        )
                    } else {
                        Brush.verticalGradient(
                            0f to Color.Black,
                            (1f - internalFadeDistance) to Color.Black,
                            1f to Color.Transparent,
                        )
                    }
                }

                GlassPillBackground(
                    state = state,
                    blurRadius = radiusProvider,
                    tint = tint,
                    foundationColor = foundationColor,
                    mask = mask,
                    obscured = obscured,
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(heightFraction)
                        .align(
                            if (direction == GlassFadeDirection.TopToBottom) {
                                Alignment.BottomCenter
                            } else {
                                Alignment.TopCenter
                            },
                        ),
                )
            }
        }
    }
}
