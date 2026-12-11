/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.player.player_0

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.ui.player.host.MiniPlayerDropState
import moe.rukamori.archivetune.ui.player.player_0.scoped.SheetVerticalDragGestureHandler
import moe.rukamori.archivetune.ui.player.player_0.scoped.SheetVisualState
import moe.rukamori.archivetune.ui.player.player_0.scoped.playerSheetVerticalDragGesture
import moe.rukamori.archivetune.ui.state.PlayerSheetState
import kotlin.math.roundToInt

private const val PillPressedScale = 0.97f
private const val PillMaxTilt = 6f

@Composable
internal fun PlayerSheetScaffold(
    sheetVisualState: SheetVisualState,
    currentSheetState: PlayerSheetState,
    expansionFraction: Animatable<Float, *>,
    offsetAnimatable: Animatable<Float, *>,
    visualOvershootScaleY: Animatable<Float, *>,
    miniDismissGestureHandler: MiniPlayerDismissGestureHandler,
    dragHandler: SheetVerticalDragGestureHandler,
    screenHeightPx: Float,
    screenWidthPx: Float,
    density: Density,
    pillShape: Shape,
    modifier: Modifier = Modifier,
    backdropModifier: Modifier = Modifier,
    backdropContent: @Composable () -> Unit = {},
    dropState: MiniPlayerDropState = MiniPlayerDropState.Default,
    content: @Composable () -> Unit,
) {
    val animationsDisabled = LocalAnimationsDisabled.current
    var isPressed by remember { mutableStateOf(false) }
    var normX by remember { mutableFloatStateOf(0f) }
    var normY by remember { mutableFloatStateOf(0f) }
    val pressProgress by animateFloatAsState(
        targetValue = if (isPressed && !animationsDisabled) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 420f,
        ),
        label = "PlayerSheetPillPress",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .offset {
                val dropOffsetPx = (dropState.slideOffset.toPx() * (1f - expansionFraction.value)).roundToInt()
                IntOffset(0, sheetVisualState.visualSheetTranslationYProvider().roundToInt() + dropOffsetPx)
            }
            .graphicsLayer {
                translationX = if (currentSheetState == PlayerSheetState.COLLAPSED || expansionFraction.value < 0.01f) offsetAnimatable.value else 0f
                scaleY = visualOvershootScaleY.value
            }
    ) {
        Box(
            modifier = Modifier
                .layout { measurable, constraints ->
                    val targetHeightPx = sheetVisualState.playerContentAreaHeightPxProvider().toInt().coerceAtLeast(0)
                    val startPaddingPx = sheetVisualState.currentHorizontalPaddingStartPxProvider().toInt().coerceAtLeast(0)
                    val endPaddingPx = sheetVisualState.currentHorizontalPaddingEndPxProvider().toInt().coerceAtLeast(0)
                    val innerWidth = (constraints.maxWidth - startPaddingPx - endPaddingPx).coerceAtLeast(0)

                    val placeable = measurable.measure(
                        constraints.copy(
                            minWidth = innerWidth, maxWidth = innerWidth,
                            minHeight = targetHeightPx, maxHeight = targetHeightPx
                        )
                    )
                    layout(constraints.maxWidth, targetHeightPx) { placeable.placeRelative(startPaddingPx, 0) }
                }
                .graphicsLayer {
                    val f = expansionFraction.value
                    val t = if (animationsDisabled || f >= 0.02f) 0f else pressProgress
                    if (t > 0.0001f) {
                        val s = 1f - (1f - PillPressedScale) * t
                        scaleX = s
                        scaleY = s
                        rotationX = -normY * PillMaxTilt * t
                        rotationY = normX * PillMaxTilt * t
                        cameraDistance = (size.width * 3f).coerceAtLeast(12f)
                    } else {
                        scaleX = 1f
                        scaleY = 1f
                        rotationX = 0f
                        rotationY = 0f
                    }
                    shape = pillShape
                    clip = f < 0.99f
                }
                .then(backdropModifier)
                .then(
                    if (animationsDisabled) {
                        Modifier
                    } else {
                        Modifier.pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial,
                                )
                                if (expansionFraction.value >= 0.02f) return@awaitEachGesture
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                normX = ((down.position.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                                normY = ((down.position.y / h) * 2f - 1f).coerceIn(-1f, 1f)
                                isPressed = true
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        if (expansionFraction.value >= 0.02f) {
                                            isPressed = false
                                            break
                                        }
                                        val active = event.changes.firstOrNull { it.id == down.id }
                                            ?: event.changes.firstOrNull()
                                        if (active == null || !active.pressed) {
                                            isPressed = false
                                            break
                                        }
                                        normX = ((active.position.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                                        normY = ((active.position.y / h) * 2f - 1f).coerceIn(-1f, 1f)
                                    }
                                } finally {
                                    isPressed = false
                                }
                            }
                        }
                    }
                )
                .miniPlayerDismissHorizontalGesture(
                    enabled = currentSheetState == PlayerSheetState.COLLAPSED,
                    handler = miniDismissGestureHandler
                )
                .playerSheetVerticalDragGesture(
                    enabled = true,
                    handler = dragHandler
                )
        ) {
            backdropContent()
            Box(
                modifier = Modifier.layout { measurable, constraints ->
                    val targetContentHeightPx = screenHeightPx.roundToInt()
                    val startPaddingPx = sheetVisualState.currentHorizontalPaddingStartPxProvider().toInt()
                    val stableScreenWidthPx = screenWidthPx.roundToInt()

                    val placeable = measurable.measure(
                        constraints.copy(
                            minWidth = stableScreenWidthPx, maxWidth = stableScreenWidthPx,
                            minHeight = targetContentHeightPx, maxHeight = targetContentHeightPx
                        )
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.placeRelative(-startPaddingPx, 0) }
                }
            ) {
                content()
            }
        }
    }
}
