/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.player_0

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import kotlin.math.min
import kotlin.math.roundToInt
import re.muwmix.yuma.playback.video.YouTubeVideoSessions
import re.muwmix.yuma.ui.component.glass.drawGlassNode
import re.muwmix.yuma.ui.component.glass.glassNodeHasContent
import re.muwmix.yuma.ui.component.glass.glassNodeHeight
import re.muwmix.yuma.ui.component.glass.glassNodeWidth
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens

internal fun liveMediaMorphFade(expansionFraction: Float): Float =
    ((expansionFraction - 0.65f) / 0.35f).coerceIn(0f, 1f)

internal val LocalCoverMorphState = staticCompositionLocalOf<CoverMorphState?> { null }

@Immutable
internal data class MorphEndpointsPx(
    val miniLeftPx: Float,
    val miniTopInsetPx: Float,
    val miniSizePx: Float,
    val immersiveRect: Rect,
    val cardLeftPx: Float,
    val cardDefaultTopPx: Float,
    val cardWidthPx: Float,
) {
    fun miniRect(collapsedY: Float): Rect {
        val top = collapsedY + miniTopInsetPx
        return Rect(
            left = miniLeftPx,
            top = top,
            right = miniLeftPx + miniSizePx,
            bottom = top + miniSizePx,
        )
    }

    fun cardRect(cardTopPxOverride: Float, scale: Float): Rect {
        val top = if (cardTopPxOverride > 0f) cardTopPxOverride else cardDefaultTopPx
        val scaledW = cardWidthPx * scale
        val left = cardLeftPx + cardWidthPx * (1f - scale) / 2f
        return Rect(
            left = left,
            top = top,
            right = left + scaledW,
            bottom = top + scaledW,
        )
    }
}

@Stable
internal class CoverMorphState(
    val expansionFraction: () -> Float,
    val isImmersive: () -> Boolean,
    val vinylRotation: Animatable<Float, AnimationVector1D>,
    val collapsedYProvider: () -> Float,
    endpoints: MorphEndpointsPx,
) {
    val vinylRotationDeg: () -> Float = { vinylRotation.value }

    var endpoints by mutableStateOf(endpoints)
    var cardTopPx by mutableFloatStateOf(0f)
        private set
    var cardRectOverride by mutableStateOf<Rect?>(null)
        private set
    var fullCardScale by mutableFloatStateOf(1f)
        private set

    fun updateFullCardScale(scale: Float) {
        if (fullCardScale != scale) {
            fullCardScale = scale
        }
    }

    fun updateCardTopPx(topPx: Float) {
        if (topPx > 0f && cardTopPx != topPx) {
            cardTopPx = topPx
        }
    }

    fun updateCardRect(rect: Rect) {
        if (rect.width.isFinite() &&
            rect.height.isFinite() &&
            rect.left.isFinite() &&
            rect.top.isFinite() &&
            rect.width > 0f &&
            rect.height > 0f &&
            cardRectOverride != rect
        ) {
            cardRectOverride = rect
        }
    }

    fun miniRect(): Rect = endpoints.miniRect(collapsedYProvider())

    fun immersiveRect(): Rect = endpoints.immersiveRect

    fun targetRect(): Rect {
        return if (isImmersive()) {
            endpoints.immersiveRect
        } else {
            val override = cardRectOverride
            if (override != null) {
                val scale = fullCardScale
                val scaledW = override.width * scale
                val scaledH = override.height * scale
                val left = override.left + override.width * (1f - scale) / 2f
                val top = override.top
                Rect(
                    left = left,
                    top = top,
                    right = left + scaledW,
                    bottom = top + scaledH,
                )
            } else {
                endpoints.cardRect(cardTopPxOverride = cardTopPx, scale = fullCardScale)
            }
        }
    }

    fun hasValidAnchors(): Boolean = true

    fun isMorphActive(): Boolean {
        val p = expansionFraction()
        return p in 0.001f..0.999f && hasValidAnchors()
    }
}

@Composable
internal fun rememberCoverMorphState(
    isPlaying: Boolean,
    isReady: Boolean,
    isImmersive: () -> Boolean,
    expansionFraction: () -> Float,
    collapsedYProvider: () -> Float,
    collapsedHorizontalInsetPx: Float,
    screenWidthPx: Float,
    screenHeightPx: Float,
    statusBarTopPx: Float,
): CoverMorphState {
    val density = LocalDensity.current
    val tokens = LocalYumaDesignTokens.current
    val endpoints = remember(
        screenWidthPx,
        screenHeightPx,
        collapsedHorizontalInsetPx,
        statusBarTopPx,
        density,
    ) {
        val safeW = screenWidthPx.coerceAtLeast(1f)
        val miniSizePx = with(density) { 40.dp.toPx() }
        val miniLeftPx = collapsedHorizontalInsetPx + with(density) { 16.dp.toPx() }
        val miniTopInsetPx = with(density) { 12.dp.toPx() }
        val cardHorizontalPaddingPx = with(density) { 22.dp.toPx() }
        val cardWidthPx = (safeW - cardHorizontalPaddingPx * 2f).coerceAtLeast(1f)
        val cardDefaultTopPx = statusBarTopPx + with(density) { 72.dp.toPx() }
        MorphEndpointsPx(
            miniLeftPx = miniLeftPx,
            miniTopInsetPx = miniTopInsetPx,
            miniSizePx = miniSizePx,
            immersiveRect = Rect(0f, 0f, safeW, safeW / 0.75f),
            cardLeftPx = cardHorizontalPaddingPx,
            cardDefaultTopPx = cardDefaultTopPx,
            cardWidthPx = cardWidthPx,
        )
    }
    val vinylRotation = remember { Animatable(0f) }
    val morphState = remember(
        expansionFraction,
        isImmersive,
        vinylRotation,
        collapsedYProvider,
    ) {
        CoverMorphState(
            expansionFraction = expansionFraction,
            isImmersive = isImmersive,
            vinylRotation = vinylRotation,
            collapsedYProvider = collapsedYProvider,
            endpoints = endpoints,
        )
    }
    morphState.endpoints = endpoints

    val isMiniSpinning by remember(isPlaying, isReady, tokens.pixelCornersEnabled) {
        derivedStateOf {
            !tokens.pixelCornersEnabled && isPlaying && isReady && expansionFraction() <= 0.01f
        }
    }

    LaunchedEffect(isMiniSpinning) {
        if (isMiniSpinning) {
            while (true) {
                val currentDegree = vinylRotation.value % 360f
                vinylRotation.snapTo(currentDegree)
                vinylRotation.animateTo(
                    targetValue = currentDegree + 360f,
                    animationSpec = tween(durationMillis = 15000, easing = LinearEasing)
                )
            }
        }
    }

    return morphState
}

private fun sideEdgeFade(p: Float): Float = when {
    p <= 0f -> 0f
    p < 0.28f -> (p / 0.28f).coerceIn(0f, 1f)
    p <= 0.55f -> 1f
    p < 0.90f -> (1f - (p - 0.55f) / 0.35f).coerceIn(0f, 1f)
    else -> 0f
}

private class MorphRoundedRectShape : Shape {
    var cornerRadiusPx: Float = 0f

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val maxR = min(size.width, size.height) / 2f
        val r = cornerRadiusPx.coerceIn(0f, maxR)
        return Outline.Rounded(
            RoundRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = size.height,
                cornerRadius = CornerRadius(r, r),
            )
        )
    }
}

@Composable
internal fun CoverMorphLayer(
    state: PlayerUiState,
    morphState: CoverMorphState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val tokens = LocalYumaDesignTokens.current
    val isPixelMode = tokens.pixelCornersEnabled
    val cardCornerRadiusPx = remember(density) { with(density) { 24.dp.toPx() } }
    val midImmersiveRadiusPx = remember(density) { with(density) { 28.dp.toPx() } }
    val morphShape = remember { MorphRoundedRectShape() }

    val cleanUrl = state.coverUrl.trim().takeIf(String::isNotBlank)
    val miniCacheUrl = state.coverUrl.takeIf(String::isNotBlank)
    val request = remember(cleanUrl, miniCacheUrl) {
        ImageRequest.Builder(context)
            .data(cleanUrl)
            .apply {
                if (cleanUrl != null) {
                    memoryCacheKey(cleanUrl)
                    diskCacheKey(cleanUrl)
                    placeholderMemoryCacheKey(miniCacheUrl?.let { "mini:$it" })
                }
            }
            .build()
    }
    val asyncPainter = rememberAsyncImagePainter(model = request)
    val painterState by asyncPainter.state.collectAsState()
    var currentPainter by remember { mutableStateOf<Painter?>(null) }
    var previousPainter by remember { mutableStateOf<Painter?>(null) }
    var lastLoadedUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(cleanUrl) {
        if (cleanUrl == null) {
            currentPainter = null
            previousPainter = null
            lastLoadedUrl = null
        } else if (currentPainter != null && lastLoadedUrl != cleanUrl) {
            previousPainter = currentPainter
            currentPainter = null
        }
    }

    LaunchedEffect(painterState) {
        when (painterState) {
            is AsyncImagePainter.State.Success -> {
                currentPainter = (painterState as AsyncImagePainter.State.Success).painter
                previousPainter = null
                lastLoadedUrl = cleanUrl
            }
            is AsyncImagePainter.State.Error -> {
                currentPainter = null
                previousPainter = null
            }
            else -> {}
        }
    }

    val placeholder = painterResource(id = state.placeholderResId)
    val loadedPainter = currentPainter ?: previousPainter
    val isPlaceholderFallback = cleanUrl == null || painterState is AsyncImagePainter.State.Error
    val showMascot = loadedPainter == null && isPlaceholderFallback
    val showLoadingSurface = loadedPainter == null && !isPlaceholderFallback
    val displayPainter: Painter = when {
        loadedPainter != null -> loadedPainter
        isPlaceholderFallback -> placeholder
        else -> asyncPainter
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                if (!morphState.isMorphActive()) {
                    val placeable = measurable.measure(Constraints.fixed(0, 0))
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.place(0, 0)
                    }
                } else {
                    val p = morphState.expansionFraction().coerceIn(0f, 1f)
                    val t = p
                    val start = morphState.miniRect()
                    val end = morphState.targetRect()

                    val cx = lerp(start.center.x, end.center.x, t)
                    val cy = lerp(start.center.y, end.center.y, t)
                    val w = lerp(start.width, end.width, t)
                    val h = lerp(start.height, end.height, t)

                    val wInt = w.roundToInt().coerceAtLeast(1)
                    val hInt = h.roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(wInt, hInt))
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.place(
                            x = (cx - w / 2f).roundToInt(),
                            y = (cy - h / 2f).roundToInt(),
                        )
                    }
                }
            }
    ) {
        val hasMountedCanvas = LocalCanvasPlaybackController.current != null
        val canvasGlassState = LocalCanvasGlassState.current
        val activeVideo = YouTubeVideoSessions.showing
        val hasActiveVideo = activeVideo != null && activeVideo.hasFrame && activeVideo.failures == 0
        val hasLiveMedia = hasMountedCanvas || hasActiveVideo
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!morphState.isMorphActive()) {
                        alpha = 0f
                        compositingStrategy = CompositingStrategy.Auto
                        return@graphicsLayer
                    }
                    val p = morphState.expansionFraction().coerceIn(0f, 1f)
                    val immersive = morphState.isImmersive()
                    alpha = 1f
                    val t = p

                    val start = morphState.miniRect()
                    val startRadius = if (isPixelMode) {
                        tokens.cornerRadiusDp.coerceAtMost(8f).dp.toPx()
                    } else {
                        min(start.width, start.height) / 2f
                    }
                    val midTargetRadius = if (immersive) midImmersiveRadiusPx else cardCornerRadiusPx
                    val targetRadius = if (immersive) 0f else cardCornerRadiusPx
                    val midRadius = lerp(startRadius, midTargetRadius, t)
                    val settleT = ((p - 0.85f) / 0.15f).coerceIn(0f, 1f)
                    morphShape.cornerRadiusPx = lerp(midRadius, targetRadius, settleT)

                    shape = morphShape
                    clip = true

                    rotationZ = if (isPixelMode) {
                        0f
                    } else {
                        val angle = morphState.vinylRotationDeg()
                        val norm = ((angle % 360f) + 540f) % 360f - 180f
                        val alignT = (p / 0.30f).coerceIn(0f, 1f)
                        val easedAlign = FastOutSlowInEasing.transform(alignT)
                        norm * (1f - easedAlign)
                    }

                    val sideFade = sideEdgeFade(p)
                    val bottomFade = if (immersive) ((p - 0.5f) / 0.45f).coerceIn(0f, 1f) else 0f
                    compositingStrategy = if (morphState.isMorphActive() && (sideFade > 0.001f || bottomFade > 0.001f)) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                }
                .drawWithContent {
                    if (!morphState.isMorphActive()) return@drawWithContent
                    drawContent()

                    val p = morphState.expansionFraction().coerceIn(0f, 1f)
                    val sideFade = sideEdgeFade(p)
                    if (sideFade > 0.001f) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0.0f to Color.Black.copy(alpha = sideFade),
                                0.20f to Color.Transparent,
                                0.80f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = sideFade),
                                startX = 0f,
                                endX = size.width,
                            ),
                            blendMode = BlendMode.DstOut,
                        )
                    }

                    val bottomFade = if (morphState.isImmersive()) {
                        ((p - 0.5f) / 0.45f).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    if (bottomFade > 0.001f) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.80f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = bottomFade),
                                startY = 0f,
                                endY = size.height,
                            ),
                            blendMode = BlendMode.DstOut,
                        )
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        if (!morphState.isMorphActive()) return@drawWithContent
                        val node = canvasGlassState?.renderNode
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                            !hasLiveMedia ||
                            node == null ||
                            !glassNodeHasContent(node)
                        ) {
                            return@drawWithContent
                        }
                        val p = morphState.expansionFraction().coerceIn(0f, 1f)
                        val coverAlpha = (1f - (p / 0.25f)).coerceIn(0f, 1f)
                        val liveAlpha = 1f - coverAlpha
                        if (liveAlpha <= 0.01f) return@drawWithContent

                        val nodeWidth = glassNodeWidth(node).toFloat()
                        val nodeHeight = glassNodeHeight(node).toFloat()
                        if (nodeWidth <= 0f || nodeHeight <= 0f) return@drawWithContent

                        val scale = maxOf(size.width / nodeWidth, size.height / nodeHeight)
                        val dx = (size.width - nodeWidth * scale) * 0.5f
                        val dy = (size.height - nodeHeight * scale) * 0.5f
                        if (liveAlpha < 0.999f) {
                            val alphaInt = (liveAlpha * 255f).roundToInt().coerceIn(0, 255)
                            drawIntoCanvas { canvas ->
                                val native = canvas.nativeCanvas
                                val saveCount = native.saveLayerAlpha(0f, 0f, size.width, size.height, alphaInt)
                                native.translate(dx, dy)
                                native.scale(scale, scale)
                                native.drawGlassNode(node)
                                native.restoreToCount(saveCount)
                            }
                        } else {
                            drawIntoCanvas { canvas ->
                                val native = canvas.nativeCanvas
                                val saveCount = native.save()
                                native.translate(dx, dy)
                                native.scale(scale, scale)
                                native.drawGlassNode(node)
                                native.restoreToCount(saveCount)
                            }
                        }
                    }
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (!morphState.isMorphActive()) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        val node = canvasGlassState?.renderNode
                        val canDrawLiveNode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            hasLiveMedia &&
                            node != null &&
                            glassNodeHasContent(node)
                        val p = morphState.expansionFraction().coerceIn(0f, 1f)
                        val coverAlpha = if (canDrawLiveNode) (1f - (p / 0.25f)).coerceIn(0f, 1f) else 1f
                        alpha = if (coverAlpha > 0.01f) coverAlpha else 0f
                    }
                    .background(
                        if (showMascot || showLoadingSurface) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            Color.Transparent
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = displayPainter,
                    contentDescription = null,
                    modifier = if (showMascot) Modifier.fillMaxSize(0.5f) else Modifier.fillMaxSize(),
                    contentScale = if (showMascot) ContentScale.Fit else ContentScale.Crop,
                    alignment = if (state.isImmersiveEnabled && !showMascot) {
                        Alignment.TopCenter
                    } else {
                        Alignment.Center
                    },
                )
            }
        }
    }
}
