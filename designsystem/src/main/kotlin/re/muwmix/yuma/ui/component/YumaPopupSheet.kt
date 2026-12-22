/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.component

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import re.muwmix.yuma.LocalAnimationsDisabled

object YumaSheetTokens {
    const val MaxHeightFraction = 0.86f
    val TopClearance = 12.dp
    val HorizontalMargin = 16.dp
    val ContentHorizontalPadding = 20.dp
    val ContentTopPadding = 16.dp
    val ContentBottomPadding = 20.dp
    val HandleWidth = 40.dp
    val HandleHeight = 4.dp
    val HandleCanvasHeight = 10.dp
    val HandleMaxBend = 3.5.dp
    val HandleBottomPadding = 10.dp
    val DismissExtraClearance = 24.dp
    val StackPeekHeight = 36.dp
    const val ScrimMaxAlpha = 0.55f
    const val DismissDragFraction = 0.35f
    const val DismissVelocityPx = 1200f
    const val StackScaleStep = 0.1f
    const val StackMinScale = 0.8f
    const val StackDimAlpha = 0.14f
}

@Composable
fun YumaPopupSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
    showDragHandle: Boolean = true,
    onProgressProviderChanged: (((() -> Float)) -> Unit)? = null,
    onDismissFinished: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val host = LocalYumaPopupSheetHost.current
    if (host != null) {
        val requestId = remember { Any() }
        SideEffect {
            host.sync(
                YumaPopupSheetRequest(
                    id = requestId,
                    visible = visible,
                    onDismiss = onDismiss,
                    modifier = modifier,
                    containerColor = containerColor,
                    contentColor = contentColor,
                    showDragHandle = showDragHandle,
                    onProgressProviderChanged = onProgressProviderChanged,
                    onDismissFinished = onDismissFinished,
                    content = content,
                ),
            )
        }
        DisposableEffect(requestId) {
            onDispose { host.requestClosing(requestId) }
        }
        return
    }

    YumaPopupSheetContent(
        visible = visible,
        onDismiss = onDismiss,
        modifier = modifier,
        containerColor = containerColor,
        contentColor = contentColor,
        showDragHandle = showDragHandle,
        onProgressProviderChanged = onProgressProviderChanged,
        onDismissFinished = onDismissFinished,
        content = content,
    )
}

@Composable
internal fun YumaPopupSheetContent(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
    showDragHandle: Boolean = true,
    onProgressProviderChanged: (((() -> Float)) -> Unit)? = null,
    onDismissFinished: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
    closing: Boolean = !visible,
    isFront: Boolean = true,
    depthAbove: Int = 0,
    abovePresenceProvider: () -> Float = { 0f },
    aboveHeightProvider: () -> Float = { 0f },
    effectiveDepthAboveProvider: () -> Float = { 0f },
    onFrameHeightChanged: ((Float) -> Unit)? = null,
    onCoveredStripTap: (() -> Unit)? = null,
    includeScrim: Boolean = true,
    externalOffset: Animatable<Float, AnimationVector1D>? = null,
    externalDragOffsetFraction: MutableFloatState? = null,
    externalIsDragActive: MutableState<Boolean>? = null,
    onExitFinished: (() -> Unit)? = null,
) {
    val effectiveClosing = closing || !visible
    val isInteractive = isFront && !effectiveClosing

    var isMounted by remember { mutableStateOf(visible) }
    LaunchedEffect(visible) {
        if (visible) isMounted = true
    }
    if (!isMounted && !visible && externalOffset == null) return

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val animationsDisabled = LocalAnimationsDisabled.current
    val animationsDisabledState = rememberUpdatedState(animationsDisabled)
    // Captured instances do not subscribe composition: getTop/getBottom
    // are read only in layout, draw and event phases below.
    val statusBarInsets = WindowInsets.statusBars
    val navigationBarInsets = WindowInsets.navigationBars
    val imeInsets = WindowInsets.ime
    val extraClearancePx = with(density) { YumaSheetTokens.DismissExtraClearance.toPx() }
    val peekPx = with(density) { YumaSheetTokens.StackPeekHeight.toPx() }

    val sheetHeightPx = remember { mutableFloatStateOf(0f) }
    val isUserDragging = remember { mutableStateOf(false) }
    val dragOffsetFraction = externalDragOffsetFraction ?: remember { mutableFloatStateOf(0f) }
    val isDragActive = externalIsDragActive ?: remember { mutableStateOf(false) }
    val exitVelocityFraction = remember { mutableFloatStateOf(0f) }
    val offsetAnimatable = externalOffset ?: remember { Animatable(1f) }

    val contentProgressProvider = remember(offsetAnimatable, dragOffsetFraction, isDragActive, sheetHeightPx) {
        {
            if (sheetHeightPx.floatValue <= 0f) {
                0f
            } else {
                val currentOffset = currentSheetOffset(offsetAnimatable, dragOffsetFraction, isDragActive)
                (1f - currentOffset).coerceIn(0f, 1f)
            }
        }
    }

    DisposableEffect(onProgressProviderChanged, contentProgressProvider) {
        onProgressProviderChanged?.invoke(contentProgressProvider)
        onDispose {
            onProgressProviderChanged?.invoke { 0f }
        }
    }

    // Geometry is deliberately not a key: height is read live inside.
    LaunchedEffect(effectiveClosing) {
        if (!effectiveClosing) {
            if (offsetAnimatable.value > 0f) {
                snapshotFlow { sheetHeightPx.floatValue }.first { it > 0f }
                withFrameNanos {}
            }
            if (animationsDisabledState.value) {
                offsetAnimatable.snapTo(0f)
            } else {
                offsetAnimatable.animateTo(0f, SheetSpring)
            }
        } else {
            isUserDragging.value = false
            if (isDragActive.value) {
                offsetAnimatable.snapTo(dragOffsetFraction.floatValue)
                isDragActive.value = false
            }
            if (animationsDisabledState.value) {
                offsetAnimatable.snapTo(1f)
            } else {
                offsetAnimatable.animateTo(
                    targetValue = 1f,
                    animationSpec = SheetSpring,
                    initialVelocity = exitVelocityFraction.floatValue,
                )
            }
            if (onExitFinished != null) {
                onExitFinished.invoke()
            } else {
                isMounted = false
                onDismissFinished?.invoke()
            }
        }
    }

    val onDismissState = rememberUpdatedState(onDismiss)
    val isInteractiveState = rememberUpdatedState(isInteractive)
    val effectiveClosingState = rememberUpdatedState(effectiveClosing)
    val isSettleEnabled: () -> Boolean = { isInteractiveState.value && !effectiveClosingState.value }

    fun settleOrDismiss(velocityY: Float) {
        settleSheetOrDismiss(
            velocityY = velocityY,
            offsetAnimatable = offsetAnimatable,
            dragOffsetFraction = dragOffsetFraction,
            isDragActive = isDragActive,
            sheetHeightPx = sheetHeightPx,
            extraClearancePx = extraClearancePx,
            isSettleEnabled = isSettleEnabled,
            exitVelocityFraction = exitVelocityFraction,
            onDismiss = { onDismissState.value() },
            scope = scope,
            animationsDisabled = animationsDisabledState.value,
        )
    }

    // The dispatcher resolves LIFO, so a handler registered inside the
    // sheet content later still wins while this one is enabled.
    PredictiveBackHandler(enabled = visible && isFront && !effectiveClosing) { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                offsetAnimatable.snapTo((backEvent.progress * 0.35f).coerceIn(0f, 0.35f))
            }
            onDismissState.value()
        } catch (e: CancellationException) {
            scope.launch {
                if (animationsDisabledState.value) {
                    offsetAnimatable.snapTo(0f)
                } else {
                    offsetAnimatable.animateTo(0f, SheetSpring)
                }
            }
            throw e
        }
    }

    val nestedScrollConnection = remember(isInteractive) {
        createSheetNestedScrollConnection(
            offsetAnimatable = offsetAnimatable,
            dragOffsetFraction = dragOffsetFraction,
            isDragActive = isDragActive,
            sheetHeightPx = sheetHeightPx,
            extraClearancePx = extraClearancePx,
            isSettleEnabled = isSettleEnabled,
            isUserDragging = isUserDragging,
            onSettleRequest = { velocityY -> settleOrDismiss(velocityY) },
        )
    }

    val sheetDraggableState = rememberSheetDraggableState(
        offsetAnimatable = offsetAnimatable,
        dragOffsetFraction = dragOffsetFraction,
        isDragActive = isDragActive,
        sheetHeightPx = sheetHeightPx,
        extraClearancePx = extraClearancePx,
        isSettleEnabled = isSettleEnabled,
    )

    Box(modifier = modifier.fillMaxSize()) {
        if (includeScrim) {
            YumaPopupSheetScrim(
                progressProvider = contentProgressProvider,
                onDismiss = onDismiss,
            )
        }
        YumaPopupSheetCard(
            containerColor = containerColor,
            contentColor = contentColor,
            showDragHandle = showDragHandle,
            isFront = isFront,
            effectiveClosing = effectiveClosing,
            depthAbove = depthAbove,
            onCoveredStripTap = onCoveredStripTap,
            abovePresenceProvider = abovePresenceProvider,
            aboveHeightProvider = aboveHeightProvider,
            effectiveDepthAboveProvider = effectiveDepthAboveProvider,
            onFrameHeightChanged = onFrameHeightChanged,
            nestedScrollConnection = nestedScrollConnection,
            sheetDraggableState = sheetDraggableState,
            onDragStarted = {
                if (isInteractiveState.value && sheetHeightPx.floatValue > 0f) {
                    isUserDragging.value = true
                }
            },
            onDragStopped = { velocity ->
                isUserDragging.value = false
                settleOrDismiss(velocity)
            },
            offsetAnimatable = offsetAnimatable,
            dragOffsetFraction = dragOffsetFraction,
            isDragActive = isDragActive,
            sheetHeightPx = sheetHeightPx,
            extraClearancePx = extraClearancePx,
            peekPx = peekPx,
            statusBarInsets = statusBarInsets,
            navigationBarInsets = navigationBarInsets,
            imeInsets = imeInsets,
            isUserDragging = isUserDragging,
            content = content,
        )
    }
}
