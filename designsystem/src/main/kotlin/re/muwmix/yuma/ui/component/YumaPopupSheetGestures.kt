// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import re.muwmix.yuma.AnimationLevel
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaPixelSheetSurface

// Spring constants are unchanged from the sheet implementation.
internal val SheetSpring = spring<Float>(
    dampingRatio = 0.92f,
    stiffness = 340f,
    visibilityThreshold = 0.0005f,
)

// sheetHeightPx already includes the bottom inset reserve added by the
// outer layout clamp, so travel must not add navigation/IME insets again.
internal fun sheetTravelPx(sheetHeightPx: MutableFloatState, extraClearancePx: Float): Float =
    sheetHeightPx.floatValue + extraClearancePx

// Reads the live gesture offset synchronously during drags/scrolls so rapid
// deltas never see a stale Animatable value before a coroutine frame runs.
internal fun currentSheetOffset(
    offsetAnimatable: Animatable<Float, AnimationVector1D>,
    dragOffsetFraction: MutableFloatState,
    isDragActive: MutableState<Boolean>,
): Float = if (isDragActive.value) dragOffsetFraction.floatValue else offsetAnimatable.value

internal fun settleSheetOrDismiss(
    velocityY: Float,
    offsetAnimatable: Animatable<Float, AnimationVector1D>,
    dragOffsetFraction: MutableFloatState,
    isDragActive: MutableState<Boolean>,
    sheetHeightPx: MutableFloatState,
    extraClearancePx: Float,
    isSettleEnabled: () -> Boolean,
    exitVelocityFraction: MutableFloatState,
    onDismiss: () -> Unit,
    scope: CoroutineScope,
    animationSpec: AnimationSpec<Float> = SheetSpring,
    animationsDisabled: Boolean = false,
) {
    if (!isSettleEnabled() || sheetHeightPx.floatValue <= 0f) return
    val height = sheetHeightPx.floatValue
    val travel = sheetTravelPx(sheetHeightPx, extraClearancePx)
    val currentOffset = currentSheetOffset(offsetAnimatable, dragOffsetFraction, isDragActive)
    val shouldDismiss =
        currentOffset * travel > height * YumaSheetTokens.DismissDragFraction ||
            (velocityY > YumaSheetTokens.DismissVelocityPx && currentOffset > 0f)
    val velocityFraction = if (travel > 0f) velocityY / travel else 0f
    if (shouldDismiss) {
        exitVelocityFraction.floatValue = velocityFraction
        onDismiss()
    } else {
        scope.launch {
            if (animationsDisabled) {
                offsetAnimatable.snapTo(0f)
                isDragActive.value = false
            } else {
                offsetAnimatable.snapTo(currentOffset)
                isDragActive.value = false
                offsetAnimatable.animateTo(
                    targetValue = 0f,
                    animationSpec = animationSpec,
                    initialVelocity = velocityFraction,
                )
            }
        }
    }
}

internal fun createSheetNestedScrollConnection(
    offsetAnimatable: Animatable<Float, AnimationVector1D>,
    dragOffsetFraction: MutableFloatState,
    isDragActive: MutableState<Boolean>,
    sheetHeightPx: MutableFloatState,
    extraClearancePx: Float,
    isSettleEnabled: () -> Boolean,
    isUserDragging: MutableState<Boolean>,
    onSettleRequest: (Float) -> Unit,
): NestedScrollConnection = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val currentOffset = currentSheetOffset(offsetAnimatable, dragOffsetFraction, isDragActive)
        if (source != NestedScrollSource.UserInput || !isSettleEnabled() || available.y >= 0f || currentOffset <= 0f) {
            return Offset.Zero
        }
        val travel = sheetTravelPx(sheetHeightPx, extraClearancePx)
        if (travel <= 0f) return Offset.Zero
        val newOffset = (currentOffset + available.y / travel).coerceAtLeast(0f)
        val consumedY = (newOffset - currentOffset) * travel
        dragOffsetFraction.floatValue = newOffset
        isDragActive.value = true
        isUserDragging.value = newOffset > 0f
        return Offset(0f, consumedY)
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (source != NestedScrollSource.UserInput || !isSettleEnabled() || available.y <= 0f) {
            return Offset.Zero
        }
        val travel = sheetTravelPx(sheetHeightPx, extraClearancePx)
        if (travel <= 0f) return Offset.Zero
        val currentOffset = currentSheetOffset(offsetAnimatable, dragOffsetFraction, isDragActive)
        val newOffset = (currentOffset + available.y / travel).coerceAtLeast(0f)
        val consumedY = (newOffset - currentOffset) * travel
        dragOffsetFraction.floatValue = newOffset
        isDragActive.value = true
        isUserDragging.value = true
        return Offset(0f, consumedY)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        isUserDragging.value = false
        val currentOffset = currentSheetOffset(offsetAnimatable, dragOffsetFraction, isDragActive)
        if (!isSettleEnabled() || currentOffset <= 0f) return Velocity.Zero
        onSettleRequest(available.y)
        return Velocity(0f, available.y)
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        isUserDragging.value = false
        val currentOffset = currentSheetOffset(offsetAnimatable, dragOffsetFraction, isDragActive)
        if (!isSettleEnabled() || currentOffset <= 0f) return Velocity.Zero
        onSettleRequest(available.y)
        return Velocity(0f, available.y)
    }
}

@Composable
internal fun rememberSheetDraggableState(
    offsetAnimatable: Animatable<Float, AnimationVector1D>,
    dragOffsetFraction: MutableFloatState,
    isDragActive: MutableState<Boolean>,
    sheetHeightPx: MutableFloatState,
    extraClearancePx: Float,
    isSettleEnabled: () -> Boolean,
): DraggableState = rememberDraggableState { delta ->
    if (!isSettleEnabled()) return@rememberDraggableState
    val travel = sheetTravelPx(sheetHeightPx, extraClearancePx)
    if (travel <= 0f) return@rememberDraggableState
    val currentOffset = currentSheetOffset(offsetAnimatable, dragOffsetFraction, isDragActive)
    dragOffsetFraction.floatValue = (currentOffset + delta / travel).coerceAtLeast(0f)
    isDragActive.value = true
}

@Composable
internal fun SheetDragHandle(
    color: Color,
    animationLevel: AnimationLevel,
    isUserDragging: MutableState<Boolean>,
    offsetAnimatable: Animatable<Float, AnimationVector1D>,
    dragOffsetFraction: MutableFloatState,
    isDragActive: MutableState<Boolean>,
    sheetHeightPx: MutableFloatState,
    extraClearancePx: Float,
    modifier: Modifier = Modifier,
) {
    val handlePath = remember { Path() }
    Canvas(
        modifier = modifier
            .padding(bottom = YumaSheetTokens.HandleBottomPadding)
            .size(
                width = YumaSheetTokens.HandleWidth,
                height = YumaSheetTokens.HandleCanvasHeight,
            ),
    ) {
        val strokeWidthPx = YumaSheetTokens.HandleHeight.toPx()
        val halfStroke = strokeWidthPx / 2f
        val heightPx = sheetHeightPx.floatValue
        val dragDown = if (animationLevel == AnimationLevel.OFF || !isUserDragging.value || heightPx <= 0f) {
            0f
        } else {
            val currentOffset = currentSheetOffset(offsetAnimatable, dragOffsetFraction, isDragActive)
            (currentOffset * sheetTravelPx(sheetHeightPx, extraClearancePx) /
                (heightPx * YumaSheetTokens.DismissDragFraction)).coerceIn(0f, 1f)
        }
        val maxBendPx = YumaSheetTokens.HandleMaxBend.toPx()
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
            color = color,
            style = Stroke(
                width = strokeWidthPx,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

@Composable
internal fun sheetCardModifier(
    statusBarInsets: WindowInsets,
    navigationBarInsets: WindowInsets,
    imeInsets: WindowInsets,
    sheetHeightPx: MutableFloatState,
    extraClearancePx: Float,
    peekPx: Float,
    offsetAnimatable: Animatable<Float, AnimationVector1D>,
    dragOffsetFraction: MutableFloatState,
    isDragActive: MutableState<Boolean>,
    abovePresenceProvider: () -> Float,
    aboveHeightProvider: () -> Float,
    effectiveDepthAboveProvider: () -> Float,
    onFrameHeightChanged: ((Float) -> Unit)?,
    isFront: Boolean,
    isInteractive: Boolean,
    nestedScrollConnection: NestedScrollConnection,
    sheetDraggableState: DraggableState,
    onDragStarted: () -> Unit,
    onDragStopped: (Float) -> Unit,
    containerColor: Color,
    sheetShape: Shape,
    primaryGlowColor: Color,
    topGlowAlpha: Float,
): Modifier {
    var sheetModifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = YumaSheetTokens.HorizontalMargin)
        .layout { measurable, constraints ->
            // Insets are read in this layout phase only; the bottom reserve
            // is included in the reported height and rendered inside the
            // card by the content layout, avoiding an empty strip outside.
            val maxHeightPx = constraints.maxHeight
            if (maxHeightPx == Constraints.Infinity) {
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    placeable.placeRelative(0, 0)
                }
            } else {
                val statusTopPx = statusBarInsets.getTop(this)
                val imeBottomPx = imeInsets.getBottom(this)
                val navBottomPx = navigationBarInsets.getBottom(this)
                val bottomPaddingPx = imeBottomPx + navBottomPx
                val topClearancePx = YumaSheetTokens.TopClearance.toPx().toInt()
                val minHeightPx = 120.dp.toPx().toInt().coerceAtMost(maxHeightPx)
                val insetsLimit = (maxHeightPx - statusTopPx - imeBottomPx - topClearancePx)
                    .coerceAtLeast(minHeightPx)
                val fractionLimit = (maxHeightPx * YumaSheetTokens.MaxHeightFraction).toInt()
                val availableLimit = (maxHeightPx - bottomPaddingPx).coerceAtLeast(0)
                val limit = minOf(fractionLimit, insetsLimit, availableLimit)
                val totalLimit = (limit + bottomPaddingPx).coerceAtMost(maxHeightPx)
                val placeable = measurable.measure(
                    constraints.copy(
                        minHeight = minOf(constraints.minHeight, totalLimit),
                        maxHeight = totalLimit,
                    ),
                )
                layout(placeable.width, placeable.height) {
                    placeable.placeRelative(0, 0)
                }
            }
        }
        .onSizeChanged {
            sheetHeightPx.floatValue = it.height.toFloat()
            onFrameHeightChanged?.invoke(it.height.toFloat())
        }
        .graphicsLayer {
            // Continuous values are read here in the draw phase only.
            // Travel uses sheetHeightPx alone: it already includes the
            // bottom inset reserve from the layout clamp above.
            val ownHeightPx = sheetHeightPx.floatValue
            val abovePresence = abovePresenceProvider().coerceIn(0f, 1f)
            val effectiveDepthAbove = effectiveDepthAboveProvider().coerceIn(0f, 2f)
            val aboveHeightPx = aboveHeightProvider()
            val travel = ownHeightPx + extraClearancePx
            val heightAlignmentPx = if (aboveHeightPx > 0f) {
                (ownHeightPx - aboveHeightPx).coerceAtMost(0f) * abovePresence
            } else {
                0f
            }
            val currentOffset = currentSheetOffset(offsetAnimatable, dragOffsetFraction, isDragActive)
            translationY = travel * currentOffset + heightAlignmentPx -
                peekPx * effectiveDepthAbove.coerceAtMost(1f)
            if (effectiveDepthAbove > 0f) {
                val scale = (1f - YumaSheetTokens.StackScaleStep * effectiveDepthAbove)
                    .coerceIn(YumaSheetTokens.StackMinScale, 1f)
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0.5f, 0f)
                alpha = if (effectiveDepthAbove <= 1f) {
                    1f
                } else {
                    (2f - effectiveDepthAbove).coerceIn(0f, 1f)
                }
            }
        }
    if (!isFront) {
        sheetModifier = sheetModifier.clearAndSetSemantics {}
    }
    if (isInteractive) {
        sheetModifier = sheetModifier
            .nestedScroll(nestedScrollConnection)
            .draggable(
                orientation = Orientation.Vertical,
                state = sheetDraggableState,
                onDragStarted = { onDragStarted() },
                onDragStopped = { velocity -> onDragStopped(velocity) },
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
    }
    val tokens = LocalYumaDesignTokens.current
    val effectiveTopGlowAlpha = if (tokens.bgEffectAlpha != 0.12f) {
        (topGlowAlpha * (tokens.bgEffectAlpha / 0.12f)).coerceIn(0f, 0.5f)
    } else {
        topGlowAlpha
    }
    sheetModifier = if (tokens.pixelCornersEnabled) {
        val scaledRadiusDp = (tokens.cornerRadiusDp * (SettingsDimensions.BottomSheetCornerRadius.value / 16f)).coerceAtMost(32f)
        sheetModifier
            .yumaPixelSheetSurface(
                containerColor = containerColor,
                cornerRadiusDp = scaledRadiusDp,
                tokens = tokens,
            )
            .drawWithContent {
                drawContent()
                val stackFraction = effectiveDepthAboveProvider().coerceIn(0f, 2f)
                if (stackFraction > 0f) {
                    drawRect(
                        Color.Black.copy(
                            alpha = (YumaSheetTokens.StackDimAlpha * stackFraction).coerceIn(0f, 1f),
                        ),
                    )
                }
            }
    } else {
        sheetModifier
            .then(
                if (tokens.hardShadowEnabled) {
                    Modifier
                } else {
                    Modifier.shadow(elevation = 10.dp, shape = sheetShape, clip = false)
                },
            )
            .clip(sheetShape)
            .background(containerColor, sheetShape)
            .drawWithContent {
                drawContent()
                val stackFraction = effectiveDepthAboveProvider().coerceIn(0f, 2f)
                if (stackFraction > 0f) {
                    drawRect(
                        Color.Black.copy(
                            alpha = (YumaSheetTokens.StackDimAlpha * stackFraction).coerceIn(0f, 1f),
                        ),
                    )
                }
            }
            .drawWithCache {
                val glowBrush = Brush.verticalGradient(
                    0.0f to primaryGlowColor.copy(alpha = effectiveTopGlowAlpha),
                    0.5f to Color.Transparent,
                    startY = 0f,
                    endY = size.height,
                )
                onDrawBehind {
                    drawRect(brush = glowBrush)
                }
            }
    }
    return sheetModifier
}
