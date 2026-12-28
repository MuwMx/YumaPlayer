/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.component

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val TOP_FADE_COLOR_STOPS = arrayOf(
    0.0f to Color.Transparent,
    0.3f to Color.Black.copy(alpha = 0.15f),
    0.5f to Color.Black.copy(alpha = 0.4f),
    0.7f to Color.Black.copy(alpha = 0.7f),
    0.85f to Color.Black.copy(alpha = 0.9f),
    1.0f to Color.Black,
)

private val BOTTOM_FADE_COLOR_STOPS = arrayOf(
    0.0f to Color.Black,
    0.15f to Color.Black.copy(alpha = 0.9f),
    0.3f to Color.Black.copy(alpha = 0.7f),
    0.5f to Color.Black.copy(alpha = 0.4f),
    0.7f to Color.Black.copy(alpha = 0.15f),
    1.0f to Color.Transparent,
)

/**
 * Применяет эффект плавного растворения (fading edge) по краям видимой области скролла.
 * Применяется к родительскому Box (контейнеру сэндвича скролла) до вызова horizontalScroll.
 */
fun Modifier.horizontalFadingEdge(
    scrollState: ScrollState,
    length: Dp = 20.dp,
): Modifier = this
    .graphicsLayer {
        val needsFade = scrollState.maxValue > 0 && length.toPx() > 0f
        compositingStrategy = if (needsFade) {
            CompositingStrategy.Offscreen
        } else {
            CompositingStrategy.Auto
        }
    }
    .drawWithCache {
        val lengthPx = length.toPx()
        val hasFade = lengthPx > 0f && size.width > 0f
        val leftFadeBrush = if (hasFade) {
            Brush.horizontalGradient(
                colors = listOf(Color.Black, Color.Transparent),
                startX = 0f,
                endX = lengthPx,
            )
        } else {
            null
        }
        val rightStartX = (size.width - lengthPx).coerceAtLeast(0f)
        val rightFadeBrush = if (hasFade) {
            Brush.horizontalGradient(
                colors = listOf(Color.Transparent, Color.Black),
                startX = size.width - lengthPx,
                endX = size.width,
            )
        } else {
            null
        }
        val leftDrawSize = Size(lengthPx.coerceAtMost(size.width), size.height)
        val rightDrawSize = Size((size.width - rightStartX).coerceAtLeast(0f), size.height)

        onDrawWithContent {
            drawContent()
            if (leftFadeBrush == null || rightFadeBrush == null) return@onDrawWithContent
            val maxScroll = scrollState.maxValue.toFloat()
            if (maxScroll <= 0f) return@onDrawWithContent

            val currentScroll = scrollState.value.toFloat()

            // DstOut with [Black -> Transparent] scaled by alpha is equivalent to DstIn with [(1 - alpha) -> 1].
            val leftAlpha = (currentScroll / lengthPx).coerceIn(0f, 1f)
            if (leftAlpha > 0f) {
                drawRect(
                    brush = leftFadeBrush,
                    topLeft = Offset.Zero,
                    size = leftDrawSize,
                    alpha = leftAlpha,
                    blendMode = BlendMode.DstOut,
                )
            }

            val rightAlpha = ((maxScroll - currentScroll) / lengthPx).coerceIn(0f, 1f)
            if (rightAlpha > 0f) {
                drawRect(
                    brush = rightFadeBrush,
                    topLeft = Offset(rightStartX, 0f),
                    size = rightDrawSize,
                    alpha = rightAlpha,
                    blendMode = BlendMode.DstOut,
                )
            }
        }
    }

fun Modifier.smoothFadingEdge(
    top: Dp? = null,
    bottom: Dp? = null,
): Modifier {
    val hasTop = top != null && top > 0.dp
    val hasBottom = bottom != null && bottom > 0.dp
    if (!hasTop && !hasBottom) return this
    return graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithCache {
            val topBrush = if (hasTop) {
                val topPx = top.toPx()
                if (topPx > 0f) {
                    Brush.verticalGradient(
                        colorStops = TOP_FADE_COLOR_STOPS,
                        startY = 0f,
                        endY = topPx,
                    )
                } else {
                    null
                }
            } else {
                null
            }
            val bottomBrush = if (hasBottom) {
                val bottomPx = bottom.toPx()
                if (bottomPx > 0f) {
                    Brush.verticalGradient(
                        colorStops = BOTTOM_FADE_COLOR_STOPS,
                        startY = size.height - bottomPx,
                        endY = size.height,
                    )
                } else {
                    null
                }
            } else {
                null
            }

            onDrawWithContent {
                drawContent()
                if (topBrush != null) {
                    drawRect(
                        brush = topBrush,
                        blendMode = BlendMode.DstIn,
                    )
                }
                if (bottomBrush != null) {
                    drawRect(
                        brush = bottomBrush,
                        blendMode = BlendMode.DstIn,
                    )
                }
            }
        }
}

fun Modifier.smoothFadingEdge(vertical: Dp) =
    smoothFadingEdge(
        top = vertical,
        bottom = vertical,
    )

