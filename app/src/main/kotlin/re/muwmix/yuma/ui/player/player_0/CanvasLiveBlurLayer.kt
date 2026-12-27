/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawTransform
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import re.muwmix.yuma.ui.component.glass.DownscaledBlur
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.glass.LocalGlassConfig
import re.muwmix.yuma.ui.component.glass.drawGlassNode
import re.muwmix.yuma.ui.component.glass.glassNodeHasContent
import re.muwmix.yuma.ui.component.glass.glassNodeHeight
import re.muwmix.yuma.ui.component.glass.glassNodeWidth
import kotlin.math.floor

internal val LocalCanvasGlassState = staticCompositionLocalOf<GlassState?> { null }

private const val CanvasBlurRadiusPx = 120f

internal fun canvasSheetFade(expansionFraction: Float): Float =
    FastOutSlowInEasing.transform(((expansionFraction - 0.25f) / 0.55f).coerceIn(0f, 1f))

@Composable
internal fun CanvasLiveBlurLayer(
    canvasGlassState: GlassState?,
    wanted: Boolean,
    isVideoReady: Boolean,
    expansionFractionProvider: () -> Float,
    overlayFractionProvider: () -> Float,
    upright: Boolean,
    coverRectProvider: () -> Rect?,
    magnifyProvider: () -> Float = { 1f },
    videoAlphaProvider: (() -> Float)? = null,
    modifier: Modifier = Modifier,
) {
    val glassConfig = LocalGlassConfig.current
    val canRender = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        !glassConfig.disableBlur &&
        canvasGlassState != null

    if (!canRender) return

    val currentExpansionProvider by rememberUpdatedState(expansionFractionProvider)
    val currentOverlayProvider by rememberUpdatedState(overlayFractionProvider)
    val currentWanted by rememberUpdatedState(wanted)
    val currentVideoReady by rememberUpdatedState(isVideoReady)

    val fallbackVideoAlphaState = if (videoAlphaProvider == null) {
        animateFloatAsState(
            targetValue = if (wanted && isVideoReady) 1f else 0f,
            animationSpec = tween(durationMillis = 650),
            label = "CanvasLiveBlurAlpha",
        )
    } else {
        null
    }
    val currentVideoAlphaProvider by rememberUpdatedState(
        videoAlphaProvider ?: { fallbackVideoAlphaState?.value ?: 0f },
    )

    val isSheetVisible by remember {
        derivedStateOf {
            val p = currentExpansionProvider()
            p > 0.005f && canvasSheetFade(p) > 0f
        }
    }

    val hasVisibleVideoAlpha by remember {
        derivedStateOf {
            (currentWanted && currentVideoReady) || currentVideoAlphaProvider() > 0.005f
        }
    }

    if (!isSheetVisible || !hasVisibleVideoAlpha) return

    var backdropPosOnScreen by remember { mutableStateOf(Offset.Zero) }

    val fixedConfig = remember(glassConfig) {
        glassConfig.copy(allowBlurInPixelMode = true)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { backdropPosOnScreen = it.positionOnScreen() }
            .graphicsLayer {
                val sheetFade = canvasSheetFade(currentExpansionProvider())
                val overlayFade = (1f - currentOverlayProvider()).coerceIn(0f, 1f)
                alpha = currentVideoAlphaProvider() * sheetFade * overlayFade
            },
    ) {
        CompositionLocalProvider(LocalGlassConfig provides fixedConfig) {
            DownscaledBlur(
                radius = { CanvasBlurRadiusPx },
                tileMode = Shader.TileMode.CLAMP,
                mask = null,
                modifier = Modifier.fillMaxSize(),
            ) { fullSize ->
                val node = canvasGlassState.renderNode
                if (node == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@DownscaledBlur
                if (!glassNodeHasContent(node)) return@DownscaledBlur
                val nodeWidth = glassNodeWidth(node).toFloat()
                val nodeHeight = glassNodeHeight(node).toFloat()
                if (nodeWidth <= 0f || nodeHeight <= 0f) return@DownscaledBlur

                val targetRect = if (upright) coverRectProvider() else null
                if (upright && targetRect != null && targetRect.width > 0f && targetRect.height > 0f) {
                    val m = magnifyProvider()
                    val centre = Offset(
                        x = targetRect.left + targetRect.width / 2f,
                        y = targetRect.top + targetRect.height / 2f,
                    )
                    val bottom = centre.y + targetRect.height * m / 2f
                    val placeCopy: DrawTransform.() -> Unit = {
                        scale(m, m, centre)
                        translate(left = targetRect.left, top = targetRect.top)
                        scale(targetRect.width / nodeWidth, targetRect.height / nodeHeight, Offset.Zero)
                    }
                    withTransform(placeCopy) {
                        drawIntoCanvas { it.nativeCanvas.drawGlassNode(node) }
                    }
                    withTransform({
                        scale(1f, -1f, Offset(0f, bottom))
                        placeCopy()
                    }) {
                        drawIntoCanvas { it.nativeCanvas.drawGlassNode(node) }
                    }
                    return@DownscaledBlur
                }

                val rootPos = canvasGlassState.rootPosition
                val rawLeft = rootPos.x - backdropPosOnScreen.x
                val rawTop = rootPos.y - backdropPosOnScreen.y
                val hasValidRootPos = (rootPos.x > 0f || rootPos.y > 0f) &&
                    rawLeft < fullSize.width &&
                    rawLeft + nodeWidth > 0f &&
                    rawTop < fullSize.height &&
                    rawTop + nodeHeight > 0f

                val s = maxOf(1.04f, fullSize.width / nodeWidth)
                val placedWidth = nodeWidth * s
                val placedHeight = nodeHeight * s
                val videoLeft = if (hasValidRootPos) {
                    (rawLeft - (placedWidth - nodeWidth) / 2f).coerceIn(fullSize.width - placedWidth, 0f)
                } else {
                    (fullSize.width - placedWidth) / 2f
                }
                val videoTop = if (hasValidRootPos) {
                    rawTop - (placedHeight - nodeHeight) / 2f
                } else {
                    (fullSize.height * 0.35f) - (placedHeight / 2f)
                }

                val minTile = maxOf(-20, floor((0f - videoTop) / placedHeight).toInt())
                val maxTile = minOf(20, floor((fullSize.height - videoTop) / placedHeight).toInt())
                for (tile in minTile..maxTile) {
                    val tileTop = videoTop + tile * placedHeight
                    val mirrored = (tile and 1) != 0
                    withTransform({
                        if (mirrored) {
                            scale(1f, -1f, Offset(0f, tileTop + placedHeight / 2f))
                        }
                        translate(left = videoLeft, top = tileTop)
                        scale(scaleX = s, scaleY = s, pivot = Offset.Zero)
                    }) {
                        drawIntoCanvas { it.nativeCanvas.drawGlassNode(node) }
                    }
                }
            }
        }
    }
}
