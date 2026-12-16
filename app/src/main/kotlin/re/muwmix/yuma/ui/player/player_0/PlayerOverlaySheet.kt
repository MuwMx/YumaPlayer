/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import re.muwmix.yuma.AnimationLevel
import re.muwmix.yuma.LocalAnimationLevel
import re.muwmix.yuma.ui.player.player_0.scoped.SheetVerticalDragGestureHandler
import re.muwmix.yuma.ui.player.player_0.scoped.playerSheetVerticalDragGesture
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.glassBorder

private const val CollapsedSheetFraction = 0.45f

@Composable
internal fun PlayerOverlaySheet(
    fractionProvider: () -> Float,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    cardShape: Shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    showDragHandle: Boolean = false,
    matchVisibleHeight: Boolean = false,
    dragHandler: SheetVerticalDragGestureHandler? = null,
    headerContent: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = CapsuleDefaults.totalHeaderHeight())
                .graphicsLayer {
                    val fraction = fractionProvider().coerceIn(0f, 1f)

                    alpha = 1f
                    translationY = (1f - fraction) * size.height

                    shape = cardShape
                    clip = true
                }
                .background(backgroundColor, cardShape)
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .layout { measurable, constraints ->
                        val inset = 1.dp.roundToPx()
                        val width = constraints.maxWidth + inset * 2

                        val placeable = measurable.measure(
                            constraints.copy(
                                minWidth = width,
                                maxWidth = width
                            )
                        )

                        layout(constraints.maxWidth, placeable.height) {
                            placeable.placeRelative(-inset, 0)
                        }
                    }
                    .glassBorder(
                        shape = cardShape,
                        strokeWidth = SettingsDimensions.GlassBorderThickness,
                        topAlpha = SettingsDimensions.GlassBorderTopAlpha,
                        bottomAlpha = SettingsDimensions.GlassBorderBottomAlpha,
                    )
            )

            if (matchVisibleHeight) {
                Box(
                    modifier = Modifier
                        .layout { measurable, constraints ->
                            if (!constraints.hasBoundedHeight) {
                                val placeable = measurable.measure(constraints)
                                return@layout layout(placeable.width, placeable.height) {
                                    placeable.placeRelative(0, 0)
                                }
                            }
                            val availableHeight = constraints.maxHeight
                            val fraction = fractionProvider().coerceIn(0f, 1f)
                            val effectiveFraction = fraction.coerceAtLeast(CollapsedSheetFraction)
                            val targetHeight = (effectiveFraction * availableHeight)
                                .roundToInt()
                                .coerceIn(0, availableHeight)
                            val placeable = measurable.measure(
                                constraints.copy(
                                    minHeight = targetHeight,
                                    maxHeight = targetHeight,
                                )
                            )
                            layout(placeable.width, placeable.height) {
                                placeable.placeRelative(0, 0)
                            }
                        }
                        .fillMaxSize(),
                    content = content,
                )
            } else {
                content()
            }

            if (showDragHandle) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .align(Alignment.TopCenter)
                        .then(
                            if (dragHandler != null) {
                                Modifier.playerSheetVerticalDragGesture(
                                    enabled = true,
                                    handler = dragHandler,
                                )
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    val animationLevel = LocalAnimationLevel.current
                    val handlePath = remember { Path() }
                    val handleColor = Color.White.copy(alpha = 0.40f)
                    Canvas(
                        modifier = Modifier.size(width = 36.dp, height = 10.dp),
                    ) {
                        val strokeWidthPx = 4.dp.toPx()
                        val halfStroke = strokeWidthPx / 2f
                        val dragDown = if (animationLevel == AnimationLevel.OFF) {
                            0f
                        } else {
                            (1f - fractionProvider().coerceIn(0f, 1f)).coerceIn(0f, 1f)
                        }
                        val maxBendPx = 3.5.dp.toPx()
                            .coerceAtMost((size.height - strokeWidthPx).coerceAtLeast(0f))
                        val bendPx = maxBendPx * dragDown
                        val centerY = size.height / 2f
                        val edgeY = centerY - bendPx * 0.4f
                        val midY = centerY + bendPx * 0.6f

                        handlePath.reset()
                        handlePath.moveTo(halfStroke, edgeY)
                        handlePath.lineTo(size.width / 2f, midY)
                        handlePath.lineTo(size.width - halfStroke, edgeY)
                        drawPath(
                            path = handlePath,
                            color = handleColor,
                            style = Stroke(
                                width = strokeWidthPx,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
                    }
                }
            }
        }

        if (headerContent != null) {
            headerContent()
        }
    }
}
