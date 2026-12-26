/* YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License */

package re.muwmix.yuma.ui.component.mascot

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import re.muwmix.yuma.ui.component.YumaPixelMascotSprite
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

private val MASCOT_SIZE = 72.dp
private val MASCOT_EDGE_MARGIN = 12.dp
private val MASCOT_TOP_MARGIN = 48.dp
private val MASCOT_DROP_ZONE_HEIGHT = 120.dp
private val DISMISS_BADGE_SIZE = 56.dp
private val DISMISS_SCRIM_SIZE = 128.dp
private val DISMISS_BOTTOM_PADDING = 28.dp
private val DISMISS_CAPTURE_RADIUS = 72.dp

@Composable
fun YumaGlobalMascotOverlay(
    isPlaying: Boolean,
    isMixing: Boolean,
    isFullscreenVideo: Boolean,
    overlayEnabled: Boolean,
    bottomClearanceDp: Dp = 160.dp,
    onDismissedForFiveMinutes: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val tokens = LocalYumaDesignTokens.current
    val haptics = rememberYumaHaptics()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val dismissedUntilMs by YumaMascotDismissStore.dismissedUntilMs.collectAsStateWithLifecycle()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(dismissedUntilMs) {
        val current = System.currentTimeMillis()
        nowMs = current
        val remainingMs = dismissedUntilMs - current
        if (remainingMs > 0L) {
            delay(remainingMs.milliseconds)
            nowMs = System.currentTimeMillis()
        }
    }

    val isDismissed = dismissedUntilMs > nowMs
    val isVisible = tokens.pixelCornersEnabled &&
        overlayEnabled &&
        isPlaying &&
        !isFullscreenVideo &&
        !isImeVisible &&
        !isDismissed

    val currentIsMixing by rememberUpdatedState(isMixing)
    val currentOnDismissedForFiveMinutes by rememberUpdatedState(onDismissedForFiveMinutes)
    val baseActionState = if (isMixing) YumaMascotActionState.MIXING else YumaMascotActionState.LISTENING
    var actionState by remember { mutableStateOf(baseActionState) }
    var isDragging by remember { mutableStateOf(false) }
    var isInsideDismissZone by remember { mutableStateOf(false) }
    var hasInitializedPosition by remember { mutableStateOf(false) }

    LaunchedEffect(isMixing) {
        if (!isDragging && actionState != YumaMascotActionState.FALLING && actionState != YumaMascotActionState.LANDING) {
            actionState = if (isMixing) YumaMascotActionState.MIXING else YumaMascotActionState.LISTENING
        }
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.84f, animationSpec = tween(220)),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.84f, animationSpec = tween(180)),
        modifier = modifier.fillMaxSize(),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val maxWidthPx = constraints.maxWidth.toFloat()
            val maxHeightPx = constraints.maxHeight.toFloat()
            val mascotSizePx = with(density) { MASCOT_SIZE.toPx() }
            val edgeMarginPx = with(density) { MASCOT_EDGE_MARGIN.toPx() }
            val topMarginPx = with(density) { MASCOT_TOP_MARGIN.toPx() }
            val dropZoneHeightPx = with(density) { MASCOT_DROP_ZONE_HEIGHT.toPx() }
            val bottomClearancePx = with(density) { bottomClearanceDp.toPx() }
            val navBottomPx = with(density) { WindowInsets.navigationBars.getBottom(density).toFloat() }
            val dismissBottomPx = with(density) { (DISMISS_BOTTOM_PADDING + DISMISS_SCRIM_SIZE / 2).toPx() }
            val captureRadiusPx = with(density) { DISMISS_CAPTURE_RADIUS.toPx() }

            val minX = edgeMarginPx
            val maxX = (maxWidthPx - mascotSizePx - edgeMarginPx).coerceAtLeast(minX)
            val minY = topMarginPx
            val floorY = (maxHeightPx - bottomClearancePx - mascotSizePx).coerceAtLeast(minY)
            val maxDragY = (maxHeightPx - navBottomPx - mascotSizePx - edgeMarginPx).coerceAtLeast(minY)
            val dismissCenterX = maxWidthPx / 2f
            val dismissCenterY = maxHeightPx - navBottomPx - dismissBottomPx

            val offsetX = remember { Animatable(maxX) }
            val offsetY = remember { Animatable(floorY) }

            LaunchedEffect(maxX, floorY, hasInitializedPosition) {
                if (!hasInitializedPosition) {
                    offsetX.snapTo(maxX)
                    offsetY.snapTo(floorY)
                    hasInitializedPosition = true
                } else if (!isDragging && actionState != YumaMascotActionState.FALLING) {
                    offsetX.snapTo(offsetX.value.coerceIn(minX, maxX))
                    offsetY.snapTo(offsetY.value.coerceIn(minY, floorY))
                }
            }

            val currentMinX by rememberUpdatedState(minX)
            val currentMaxX by rememberUpdatedState(maxX)
            val currentMinY by rememberUpdatedState(minY)
            val currentFloorY by rememberUpdatedState(floorY)
            val currentDropZoneHeightPx by rememberUpdatedState(dropZoneHeightPx)
            val currentMaxDragY by rememberUpdatedState(maxDragY)
            val currentDismissCenterX by rememberUpdatedState(dismissCenterX)
            val currentDismissCenterY by rememberUpdatedState(dismissCenterY)

            AnimatedVisibility(
                visible = isDragging,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = DISMISS_BOTTOM_PADDING),
                enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.8f, animationSpec = tween(150)),
                exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.8f, animationSpec = tween(120)),
            ) {
                val badgeScale by animateFloatAsState(
                    targetValue = if (isInsideDismissZone) 1.18f else 1f,
                    animationSpec = tween(140),
                    label = "mascotDismissScale",
                )
                val badgeBg = if (isInsideDismissZone) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
                val badgeFg = if (isInsideDismissZone) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }

                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(DISMISS_SCRIM_SIZE)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = if (isInsideDismissZone) 0.42f else 0.28f),
                                        Color.Transparent,
                                    ),
                                ),
                            ),
                    )
                    Box(
                        modifier = Modifier
                            .size(DISMISS_BADGE_SIZE)
                            .graphicsLayer {
                                scaleX = badgeScale
                                scaleY = badgeScale
                            }
                            .yumaPixelSurface(
                                backgroundColor = badgeBg,
                                borderColor = lerp(badgeBg, badgeFg, if (isInsideDismissZone) 0.7f else 0.35f).copy(alpha = 1f),
                                borderWidth = 2.dp,
                                cornerRadiusDp = 12f,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = badgeFg,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
                    .size(MASCOT_SIZE)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = {
                                scope.launch {
                                    offsetX.stop()
                                    offsetY.stop()
                                }
                                isDragging = true
                                isInsideDismissZone = false
                                actionState = YumaMascotActionState.DRAG
                                haptics.gestureStart()
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val targetX = (offsetX.value + dragAmount.x).coerceIn(currentMinX, currentMaxX)
                                val targetY = (offsetY.value + dragAmount.y).coerceIn(currentMinY, currentMaxDragY)
                                scope.launch {
                                    offsetX.snapTo(targetX)
                                    offsetY.snapTo(targetY)
                                }

                                val centerX = targetX + mascotSizePx / 2f
                                val centerY = targetY + mascotSizePx / 2f
                                val distance = hypot(centerX - currentDismissCenterX, centerY - currentDismissCenterY)
                                val entered = distance <= captureRadiusPx
                                if (entered != isInsideDismissZone) {
                                    isInsideDismissZone = entered
                                    if (entered) haptics.gestureThresholdActivate() else haptics.gestureThresholdDeactivate()
                                }
                            },
                            onDragEnd = {
                                val shouldDismiss = isInsideDismissZone
                                isDragging = false
                                isInsideDismissZone = false
                                if (shouldDismiss) {
                                    haptics.confirm()
                                    scope.launch {
                                        offsetX.snapTo(currentMaxX)
                                        offsetY.snapTo(currentFloorY)
                                    }
                                    YumaMascotDismissStore.dismissForFiveMinutes()
                                    currentOnDismissedForFiveMinutes()
                                } else {
                                    val deltaY = currentFloorY - offsetY.value
                                    val targetIdleState = if (currentIsMixing) {
                                        YumaMascotActionState.MIXING
                                    } else {
                                        YumaMascotActionState.LISTENING
                                    }
                                    when {
                                        offsetY.value < currentFloorY - currentDropZoneHeightPx -> {
                                            val targetEdgeX = if (offsetX.value <= (currentMinX + currentMaxX) / 2f) {
                                                currentMinX
                                            } else {
                                                currentMaxX
                                            }
                                            val clampedY = offsetY.value.coerceIn(currentMinY, currentFloorY)
                                            actionState = targetIdleState
                                            scope.launch {
                                                offsetX.animateTo(
                                                    targetValue = targetEdgeX,
                                                    animationSpec = tween(durationMillis = 220),
                                                )
                                            }
                                            if (offsetY.value != clampedY) {
                                                scope.launch { offsetY.snapTo(clampedY) }
                                            }
                                        }

                                        deltaY > 4f -> {
                                            actionState = YumaMascotActionState.FALLING
                                            val durationMs = (deltaY / 2.2f).roundToInt().coerceIn(180, 520)
                                            scope.launch {
                                                offsetY.animateTo(
                                                    targetValue = currentFloorY,
                                                    animationSpec = tween(
                                                        durationMillis = durationMs,
                                                        easing = FastOutLinearInEasing,
                                                    ),
                                                )
                                                actionState = YumaMascotActionState.LANDING
                                            }
                                        }

                                        else -> {
                                            actionState = targetIdleState
                                            if (deltaY < -4f) {
                                                scope.launch {
                                                    offsetY.animateTo(
                                                        targetValue = currentFloorY,
                                                        animationSpec = tween(durationMillis = 220),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                            onDragCancel = {
                                isDragging = false
                                isInsideDismissZone = false
                                actionState = if (currentIsMixing) {
                                    YumaMascotActionState.MIXING
                                } else {
                                    YumaMascotActionState.LISTENING
                                }
                                scope.launch { offsetY.snapTo(currentFloorY) }
                            },
                        )
                    },
            ) {
                AnimatedContent(
                    targetState = actionState,
                    transitionSpec = {
                        val isIdleSwap =
                            (initialState == YumaMascotActionState.MIXING && targetState == YumaMascotActionState.LISTENING) ||
                                (initialState == YumaMascotActionState.LISTENING && targetState == YumaMascotActionState.MIXING)
                        if (isIdleSwap) {
                            (fadeIn(tween(200)) + scaleIn(initialScale = 0.94f, animationSpec = tween(200)))
                                .togetherWith(fadeOut(tween(200)))
                        } else {
                            EnterTransition.None togetherWith ExitTransition.None
                        }
                    },
                    label = "mascotActionState",
                    modifier = Modifier.fillMaxSize(),
                ) { state ->
                    val spriteSpec = state.toSpriteSpec()
                    YumaPixelMascotSprite(
                        isAnimating = true,
                        spriteRes = spriteSpec.spriteRes,
                        columns = spriteSpec.columns,
                        rows = spriteSpec.rows,
                        frameCount = spriteSpec.frameCount,
                        startFrameIndex = spriteSpec.startFrameIndex,
                        fixedFrameIndex = spriteSpec.fixedFrameIndex,
                        frameDuration = spriteSpec.frameDuration,
                        holdFrameIndex = spriteSpec.holdFrameIndex,
                        holdFrameDuration = spriteSpec.holdFrameDuration,
                        loop = spriteSpec.loop,
                        onFinished = {
                            if (state == YumaMascotActionState.LANDING && actionState == YumaMascotActionState.LANDING) {
                                actionState = if (currentIsMixing) {
                                    YumaMascotActionState.MIXING
                                } else {
                                    YumaMascotActionState.LISTENING
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}
