/* YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License */

package re.muwmix.yuma.ui.component.mascot

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.designsystem.R
import re.muwmix.yuma.ui.component.YumaInlineMascotVisibility
import re.muwmix.yuma.ui.component.YumaPixelMascotSprite
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import re.muwmix.yuma.utils.dataStore
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val MASCOT_SIZE = 72.dp
private val MASCOT_EDGE_MARGIN = 12.dp
private val MASCOT_TOP_MARGIN = 48.dp
private val MASCOT_DROP_ZONE_HEIGHT = 120.dp
private val FLOOR_DROP_THRESHOLD = 8.dp
private val DISMISS_BADGE_SIZE = 56.dp
private val DISMISS_SCRIM_SIZE = 128.dp
private val DISMISS_BOTTOM_PADDING = 28.dp
private val DISMISS_CAPTURE_RADIUS = 72.dp
private const val INERTIA_PROJECTION_SECONDS = 0.14f
private val SLEEP_DELAY = 15.seconds
private const val MAX_CACHED_SPRITE_SHEETS = 2
private const val InlineMascotOverlayAlpha = 0f

private data class MascotSpriteCacheKey(
    @DrawableRes val spriteRes: Int,
    val columns: Int,
    val rows: Int,
    val targetFramePx: Int,
)

private fun calculateInSampleSize(
    outWidth: Int,
    outHeight: Int,
    targetWidth: Int,
    targetHeight: Int,
): Int {
    var inSampleSize = 1
    if (outWidth > targetWidth || outHeight > targetHeight) {
        val halfWidth = outWidth / 2
        val halfHeight = outHeight / 2
        while (halfWidth / inSampleSize >= targetWidth && halfHeight / inSampleSize >= targetHeight) {
            inSampleSize *= 2
        }
    }
    return inSampleSize
}

private fun decodeSampledMascotSheet(
    resources: Resources,
    spec: YumaMascotSpriteSpec,
    targetFramePx: Int,
): ImageBitmap? {
    val safeTargetFramePx = targetFramePx.coerceAtLeast(1)
    val boundsOptions = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        inScaled = false
    }
    BitmapFactory.decodeResource(resources, spec.spriteRes, boundsOptions)
    val outWidth = boundsOptions.outWidth
    val outHeight = boundsOptions.outHeight
    if (outWidth <= 0 || outHeight <= 0) return null

    // Scale against full sheet dimensions (frame slot * grid) so each sliced frame stays sharp.
    val targetSheetWidth = (safeTargetFramePx * spec.columns).coerceAtMost(outWidth)
    val targetSheetHeight = (safeTargetFramePx * spec.rows).coerceAtMost(outHeight)
    val decodeOptions = BitmapFactory.Options().apply {
        inScaled = false
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inSampleSize = calculateInSampleSize(
            outWidth = outWidth,
            outHeight = outHeight,
            targetWidth = targetSheetWidth,
            targetHeight = targetSheetHeight,
        )
    }
    return BitmapFactory.decodeResource(resources, spec.spriteRes, decodeOptions)?.asImageBitmap()
}

private fun idleActionState(isPlaying: Boolean, isMixing: Boolean): YumaMascotActionState =
    when {
        !isPlaying -> YumaMascotActionState.PAUSED
        isMixing -> YumaMascotActionState.MIXING
        else -> YumaMascotActionState.LISTENING
    }

private fun YumaMascotActionState.isDraggingOrAirborne(): Boolean =
    this == YumaMascotActionState.DRAG ||
        this == YumaMascotActionState.FALLING ||
        this == YumaMascotActionState.LANDING

@Composable
fun YumaGlobalMascotOverlay(
    isPlaying: Boolean,
    isMixing: Boolean,
    isFullscreenVideo: Boolean,
    overlayEnabled: Boolean,
    isLiked: Boolean = false,
    currentTrackId: String? = null,
    bottomClearanceDp: Dp = 160.dp,
    onDismissedForFiveMinutes: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val haptics = rememberYumaHaptics()
    val context = LocalContext.current
    val dataStore = remember(context) { context.applicationContext.dataStore }
    YumaMascotPositionStore.hydrateIfNeeded()
    val density = LocalDensity.current
    val resources = LocalResources.current
    val targetFramePx = with(density) { MASCOT_SIZE.roundToPx() }.coerceAtLeast(1)
    val mascotBitmapCache = remember(resources, targetFramePx) {
        java.util.LinkedHashMap<MascotSpriteCacheKey, ImageBitmap>(MAX_CACHED_SPRITE_SHEETS + 1, 0.75f, true)
    }
    var displayedSprite by remember(resources, targetFramePx) {
        mutableStateOf<Pair<YumaMascotActionState, ImageBitmap>?>(null)
    }
    val scope = rememberCoroutineScope()
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val dismissedUntilMs by YumaMascotDismissStore.dismissedUntilMs.collectAsStateWithLifecycle()
    val inlineMascotVisible by YumaInlineMascotVisibility.isVisible.collectAsStateWithLifecycle()
    val inlineDimAlpha = animateFloatAsState(
        targetValue = if (inlineMascotVisible) InlineMascotOverlayAlpha else 1f,
        animationSpec = tween(220),
        label = "inlineMascotDimAlpha",
    )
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
    val isVisible = overlayEnabled &&
        !isFullscreenVideo &&
        !isImeVisible &&
        !isDismissed

    val currentIsPlaying by rememberUpdatedState(isPlaying)
    val currentIsMixing by rememberUpdatedState(isMixing)
    val currentOnDismissedForFiveMinutes by rememberUpdatedState(onDismissedForFiveMinutes)
    var actionState by remember { mutableStateOf(idleActionState(isPlaying, isMixing)) }
    var wasPlaying by remember { mutableStateOf(isPlaying) }
    var prevTrackId by remember { mutableStateOf(currentTrackId) }
    var prevIsLiked by remember { mutableStateOf(isLiked) }
    var isDragging by remember { mutableStateOf(false) }
    var hasDraggedThisSession by remember { mutableStateOf(false) }
    var isInsideDismissZone by remember { mutableStateOf(false) }
    var hasInitializedPosition by remember { mutableStateOf(false) }
    var isRestingOnFloor by remember { mutableStateOf(YumaMascotPositionStore.isRestingOnFloor) }
    var settleJobX by remember { mutableStateOf<Job?>(null) }
    var settleJobY by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(mascotBitmapCache) {
        onDispose {
            mascotBitmapCache.clear()
            displayedSprite = null
        }
    }

    LaunchedEffect(isVisible, mascotBitmapCache) {
        if (!isVisible) {
            delay(5_000L)
            mascotBitmapCache.clear()
            displayedSprite = null
        }
    }

    LaunchedEffect(isVisible, actionState, resources, targetFramePx) {
        if (!isVisible) return@LaunchedEffect
        val targetSpec = actionState.toSpriteSpec()
        val targetKey = MascotSpriteCacheKey(
            spriteRes = targetSpec.spriteRes,
            columns = targetSpec.columns,
            rows = targetSpec.rows,
            targetFramePx = targetFramePx,
        )
        val cached = mascotBitmapCache[targetKey]
        if (cached != null) {
            displayedSprite = actionState to cached
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.IO) {
            decodeSampledMascotSheet(
                resources = resources,
                spec = targetSpec,
                targetFramePx = targetFramePx,
            )
        } ?: return@LaunchedEffect
        mascotBitmapCache[targetKey] = decoded
        while (mascotBitmapCache.size > MAX_CACHED_SPRITE_SHEETS) {
            val eldestKey = mascotBitmapCache.entries.firstOrNull()?.key ?: break
            mascotBitmapCache.remove(eldestKey)
        }
        displayedSprite = actionState to decoded
    }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            if (YumaMascotPositionStore.hydrateIfNeeded()) {
                isRestingOnFloor = YumaMascotPositionStore.isRestingOnFloor
            }
            isDragging = false
            isInsideDismissZone = false
            actionState = idleActionState(currentIsPlaying, currentIsMixing)
        } else {
            settleJobX?.cancel()
            settleJobY?.cancel()
            settleJobX = null
            settleJobY = null
        }
    }

    LaunchedEffect(isPlaying, isVisible) {
        val transitionedToPlaying = !wasPlaying && isPlaying
        wasPlaying = isPlaying
        if (!isVisible) return@LaunchedEffect

        if (isPlaying) {
            if (!isDragging && !actionState.isDraggingOrAirborne()) {
                when {
                    transitionedToPlaying && actionState == YumaMascotActionState.SLEEP -> {
                        actionState = YumaMascotActionState.WAKE
                    }

                    actionState == YumaMascotActionState.PAUSED || actionState == YumaMascotActionState.SLEEP -> {
                        actionState = idleActionState(isPlaying = true, isMixing = currentIsMixing)
                    }
                }
            }
        } else {
            if (!isDragging && !actionState.isDraggingOrAirborne() && actionState != YumaMascotActionState.SLEEP) {
                actionState = YumaMascotActionState.PAUSED
            }
            delay(SLEEP_DELAY)
            if (!currentIsPlaying && !isDragging && actionState == YumaMascotActionState.PAUSED) {
                actionState = YumaMascotActionState.SLEEP
            }
        }
    }

    LaunchedEffect(isMixing) {
        if (
            currentIsPlaying &&
            !isDragging &&
            !actionState.isDraggingOrAirborne() &&
            actionState != YumaMascotActionState.WAKE &&
            actionState != YumaMascotActionState.LIKE &&
            actionState != YumaMascotActionState.DOUBLE_TAP
        ) {
            actionState = idleActionState(isPlaying = true, isMixing = isMixing)
        }
    }

    LaunchedEffect(currentTrackId, isLiked) {
        val justLikedSameTrack = currentTrackId != null &&
            currentTrackId == prevTrackId &&
            !prevIsLiked &&
            isLiked
        prevTrackId = currentTrackId
        prevIsLiked = isLiked
        if (justLikedSameTrack && isVisible && !isDragging && !actionState.isDraggingOrAirborne()) {
            actionState = YumaMascotActionState.LIKE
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
            val bottomClearancePx = with(density) { bottomClearanceDp.toPx() }
            val dropZoneHeightPx = with(density) { MASCOT_DROP_ZONE_HEIGHT.toPx() }
            val dropThresholdPx = with(density) { FLOOR_DROP_THRESHOLD.toPx() }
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

            val hasValidBounds = minX.isFinite() && maxX.isFinite() && maxX > minX &&
                minY.isFinite() && floorY.isFinite() && floorY > minY
            var justReentered by remember { mutableStateOf(true) }
            val initialResting = YumaMascotPositionStore.isRestingOnFloor
            val offsetX = remember {
                val initialX = if (hasValidBounds) {
                    YumaMascotPositionStore.restoreX(minX, maxX)
                } else {
                    maxX.takeIf { it.isFinite() } ?: 0f
                }
                Animatable(initialX)
            }
            val offsetY = remember {
                val initialY = if (hasValidBounds) {
                    YumaMascotPositionStore.restoreY(minY, floorY, initialResting)
                } else {
                    floorY.takeIf { it.isFinite() } ?: 0f
                }
                Animatable(initialY)
            }

            LaunchedEffect(maxX, floorY, hasInitializedPosition) {
                if (!hasInitializedPosition || justReentered) {
                    if (!hasValidBounds) return@LaunchedEffect
                    YumaMascotPositionStore.hydrateIfNeeded()
                    val restoredResting = YumaMascotPositionStore.isRestingOnFloor
                    val initialX = YumaMascotPositionStore.restoreX(minX, maxX)
                    val initialY = YumaMascotPositionStore.restoreY(minY, floorY, restoredResting)
                    offsetX.snapTo(initialX)
                    offsetY.snapTo(initialY)
                    isRestingOnFloor = restoredResting || (floorY > minY && initialY == floorY)
                    hasInitializedPosition = true
                    justReentered = false
                } else if (!isDragging && actionState == YumaMascotActionState.FALLING) {
                    settleJobY?.cancel()
                    settleJobY = null
                    val clampedX = offsetX.value.coerceIn(minX, maxX)
                    if (offsetX.value != clampedX) {
                        settleJobX?.cancel()
                        settleJobX = scope.launch {
                            offsetX.animateTo(
                                targetValue = clampedX,
                                animationSpec = spring(
                                    dampingRatio = 0.85f,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                        }
                    }
                    isRestingOnFloor = true
                    val deltaY = floorY - offsetY.value
                    when {
                        deltaY > 4f -> {
                            val fallDuration = (deltaY / 2.0f).roundToInt().coerceIn(180, 620).milliseconds
                            settleJobY = scope.launch {
                                offsetY.animateTo(
                                    targetValue = floorY,
                                    animationSpec = tween(
                                        durationMillis = fallDuration.inWholeMilliseconds.toInt(),
                                        easing = FastOutLinearInEasing,
                                    ),
                                )
                                if (!isDragging && actionState == YumaMascotActionState.FALLING) {
                                    actionState = YumaMascotActionState.LANDING
                                }
                            }
                        }

                        deltaY < -4f -> {
                            actionState = YumaMascotActionState.LANDING
                            settleJobY = scope.launch {
                                offsetY.animateTo(
                                    targetValue = floorY,
                                    animationSpec = spring(
                                        dampingRatio = 0.85f,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                )
                            }
                        }

                        else -> {
                            offsetY.snapTo(floorY)
                            actionState = YumaMascotActionState.LANDING
                        }
                    }
                } else if (!isDragging) {
                    val clampedX = offsetX.value.coerceIn(minX, maxX)
                    if (offsetX.value != clampedX) {
                        offsetX.animateTo(
                            targetValue = clampedX,
                            animationSpec = spring(
                                dampingRatio = 0.85f,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        )
                    }
                    val targetY = if (isRestingOnFloor) floorY else offsetY.value.coerceIn(minY, floorY)
                    val deltaY = targetY - offsetY.value
                    if (isRestingOnFloor && deltaY > dropThresholdPx) {
                        settleJobY?.cancel()
                        actionState = YumaMascotActionState.FALLING
                        val fallDuration = (deltaY / 2.0f).roundToInt().coerceIn(180, 620).milliseconds
                        settleJobY = scope.launch {
                            offsetY.animateTo(
                                targetValue = targetY,
                                animationSpec = tween(
                                    durationMillis = fallDuration.inWholeMilliseconds.toInt(),
                                    easing = FastOutLinearInEasing,
                                ),
                            )
                            if (!isDragging && actionState == YumaMascotActionState.FALLING) {
                                actionState = YumaMascotActionState.LANDING
                            }
                        }
                    } else if (offsetY.value != targetY) {
                        offsetY.animateTo(
                            targetValue = targetY,
                            animationSpec = spring(
                                dampingRatio = 0.85f,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        )
                    }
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

            LaunchedEffect(dataStore, hasValidBounds) {
                if (!hasValidBounds) return@LaunchedEffect
                dataStore.data.collect { prefs ->
                    if (isDragging || hasDraggedThisSession) return@collect
                    if (!YumaMascotPositionStore.hydrateFrom(prefs)) return@collect
                    val restoredResting = YumaMascotPositionStore.isRestingOnFloor
                    val targetX = YumaMascotPositionStore.restoreX(currentMinX, currentMaxX)
                    val targetY = YumaMascotPositionStore.restoreY(currentMinY, currentFloorY, restoredResting)
                    offsetX.snapTo(targetX)
                    offsetY.snapTo(targetY)
                    isRestingOnFloor = restoredResting || (currentFloorY > currentMinY && targetY == currentFloorY)
                    hasInitializedPosition = true
                    justReentered = false
                }
            }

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
                    .graphicsLayer { alpha = inlineDimAlpha.value }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (!isDragging && !actionState.isDraggingOrAirborne()) {
                                    actionState = YumaMascotActionState.DOUBLE_TAP
                                }
                            },
                        )
                    }
                    .pointerInput(Unit) {
                        val velocityTracker = VelocityTracker()
                        detectDragGestures(
                            onDragStart = {
                                settleJobX?.cancel()
                                settleJobY?.cancel()
                                settleJobX = null
                                settleJobY = null
                                velocityTracker.resetTracking()
                                scope.launch {
                                    offsetX.stop()
                                    offsetY.stop()
                                }
                                isDragging = true
                                hasDraggedThisSession = true
                                isInsideDismissZone = false
                                actionState = YumaMascotActionState.DRAG
                                haptics.gestureStart()
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                velocityTracker.addPointerInputChange(change)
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
                                val velocity = velocityTracker.calculateVelocity()
                                val targetIdleState = idleActionState(currentIsPlaying, currentIsMixing)
                                isDragging = false
                                isInsideDismissZone = false
                                if (shouldDismiss) {
                                    haptics.confirm()
                                    actionState = targetIdleState
                                    YumaMascotDismissStore.dismissForFiveMinutes()
                                    currentOnDismissedForFiveMinutes()
                                } else {
                                    val midX = (currentMinX + currentMaxX) / 2f
                                    val projectedX = offsetX.value + velocity.x * INERTIA_PROJECTION_SECONDS
                                    val targetEdgeX = if (projectedX <= midX) currentMinX else currentMaxX
                                    settleJobX = scope.launch {
                                        offsetX.animateTo(
                                            targetValue = targetEdgeX,
                                            animationSpec = spring(
                                                dampingRatio = 0.82f,
                                                stiffness = Spring.StiffnessLow,
                                            ),
                                            initialVelocity = velocity.x,
                                        )
                                    }

                                    val deltaY = currentFloorY - offsetY.value
                                    when {
                                        deltaY in 4f..currentDropZoneHeightPx -> {
                                            isRestingOnFloor = true
                                            YumaMascotPositionStore.saveNormalized(
                                                dataStore = dataStore,
                                                x = targetEdgeX,
                                                y = currentFloorY,
                                                minX = currentMinX,
                                                maxX = currentMaxX,
                                                minY = currentMinY,
                                                floorY = currentFloorY,
                                                restingOnFloor = true,
                                            )
                                            actionState = YumaMascotActionState.FALLING
                                            val fallDuration = (deltaY / 2.0f).roundToInt().coerceIn(180, 620).milliseconds
                                            settleJobY = scope.launch {
                                                offsetY.animateTo(
                                                    targetValue = currentFloorY,
                                                    animationSpec = tween(
                                                        durationMillis = fallDuration.inWholeMilliseconds.toInt(),
                                                        easing = FastOutLinearInEasing,
                                                    ),
                                                )
                                                if (!isDragging && actionState == YumaMascotActionState.FALLING) {
                                                    actionState = YumaMascotActionState.LANDING
                                                }
                                            }
                                        }

                                        deltaY > currentDropZoneHeightPx -> {
                                            val clampedY = offsetY.value.coerceIn(currentMinY, currentFloorY)
                                            isRestingOnFloor = false
                                            YumaMascotPositionStore.saveNormalized(
                                                dataStore = dataStore,
                                                x = targetEdgeX,
                                                y = clampedY,
                                                minX = currentMinX,
                                                maxX = currentMaxX,
                                                minY = currentMinY,
                                                floorY = currentFloorY,
                                                restingOnFloor = false,
                                            )
                                            actionState = YumaMascotActionState.LANDING
                                        }

                                        deltaY < -4f -> {
                                            isRestingOnFloor = true
                                            YumaMascotPositionStore.saveNormalized(
                                                dataStore = dataStore,
                                                x = targetEdgeX,
                                                y = currentFloorY,
                                                minX = currentMinX,
                                                maxX = currentMaxX,
                                                minY = currentMinY,
                                                floorY = currentFloorY,
                                                restingOnFloor = true,
                                            )
                                            actionState = YumaMascotActionState.LANDING
                                            settleJobY = scope.launch {
                                                offsetY.animateTo(
                                                    targetValue = currentFloorY,
                                                    animationSpec = spring(
                                                        dampingRatio = 0.85f,
                                                        stiffness = Spring.StiffnessMediumLow,
                                                    ),
                                                    initialVelocity = velocity.y,
                                                )
                                            }
                                        }

                                        else -> {
                                            isRestingOnFloor = true
                                            YumaMascotPositionStore.saveNormalized(
                                                dataStore = dataStore,
                                                x = targetEdgeX,
                                                y = currentFloorY,
                                                minX = currentMinX,
                                                maxX = currentMaxX,
                                                minY = currentMinY,
                                                floorY = currentFloorY,
                                                restingOnFloor = true,
                                            )
                                            actionState = YumaMascotActionState.LANDING
                                        }
                                    }
                                }
                            },
                            onDragCancel = {
                                settleJobX?.cancel()
                                settleJobY?.cancel()
                                settleJobX = null
                                settleJobY = null
                                isDragging = false
                                isInsideDismissZone = false
                                actionState = idleActionState(currentIsPlaying, currentIsMixing)
                                val targetY = if (isRestingOnFloor) {
                                    currentFloorY
                                } else {
                                    offsetY.value.coerceIn(currentMinY, currentFloorY)
                                }
                                if (offsetY.value != targetY) {
                                    settleJobY = scope.launch {
                                        offsetY.animateTo(
                                            targetValue = targetY,
                                            animationSpec = spring(
                                                dampingRatio = 0.85f,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        )
                                    }
                                }
                            },
                        )
                    },
            ) {
                val currentDisplayed = displayedSprite
                if (currentDisplayed != null) {
                    AnimatedContent(
                        targetState = currentDisplayed,
                        contentKey = { it.first },
                        transitionSpec = {
                            val isIdleSwap =
                                (initialState.first == YumaMascotActionState.MIXING && targetState.first == YumaMascotActionState.LISTENING) ||
                                    (initialState.first == YumaMascotActionState.LISTENING && targetState.first == YumaMascotActionState.MIXING)
                            if (isIdleSwap) {
                                (fadeIn(tween(200)) + scaleIn(initialScale = 0.94f, animationSpec = tween(200)))
                                    .togetherWith(fadeOut(tween(200)))
                            } else {
                                EnterTransition.None togetherWith ExitTransition.None
                            }
                        },
                        label = "mascotActionState",
                        modifier = Modifier.fillMaxSize(),
                    ) { (state, bitmap) ->
                        val spriteSpec = state.toSpriteSpec()
                        YumaPixelMascotSprite(
                            isAnimating = true,
                            spriteRes = spriteSpec.spriteRes,
                            preloadedBitmap = bitmap,
                            columns = spriteSpec.columns,
                            rows = spriteSpec.rows,
                            frameCount = spriteSpec.frameCount,
                            frameSequence = spriteSpec.frameSequence,
                            startFrameIndex = spriteSpec.startFrameIndex,
                            fixedFrameIndex = spriteSpec.fixedFrameIndex,
                            frameDuration = spriteSpec.frameDuration,
                            holdFrameIndex = spriteSpec.holdFrameIndex,
                            holdFrameDuration = spriteSpec.holdFrameDuration,
                            loop = spriteSpec.loop,
                            onFinished = {
                                if (state == actionState) {
                                    when (state) {
                                        YumaMascotActionState.LANDING,
                                        YumaMascotActionState.WAKE,
                                        YumaMascotActionState.LIKE,
                                        YumaMascotActionState.DOUBLE_TAP,
                                        -> actionState = idleActionState(currentIsPlaying, currentIsMixing)

                                        else -> Unit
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
}
