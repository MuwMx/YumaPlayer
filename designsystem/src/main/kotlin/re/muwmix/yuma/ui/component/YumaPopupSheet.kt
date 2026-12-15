/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import re.muwmix.yuma.AnimationLevel
import re.muwmix.yuma.LocalAnimationLevel
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors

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
    const val ScrimMaxAlpha = 0.55f
    const val DismissDragFraction = 0.35f
    const val DismissVelocityPx = 1200f
}

private const val SheetOffscreenFallbackPx = 10_000f

internal data class YumaPopupSheetRequest(
    val id: Any,
    val visible: Boolean,
    val onDismiss: () -> Unit,
    val modifier: Modifier,
    val containerColor: Color,
    val contentColor: Color,
    val showDragHandle: Boolean,
    val onProgressProviderChanged: (((() -> Float)) -> Unit)?,
    val onDismissFinished: (() -> Unit)?,
    val content: @Composable ColumnScope.() -> Unit,
)

@Stable
class YumaPopupSheetHostState {
    internal var currentRequest by mutableStateOf<YumaPopupSheetRequest?>(null)
        private set

    var progressProvider: (() -> Float)? by mutableStateOf(null)
        internal set

    internal fun register(request: YumaPopupSheetRequest) {
        currentRequest = request
    }

    internal fun unregister(id: Any) {
        if (currentRequest?.id == id) {
            currentRequest = null
            progressProvider = null
        }
    }

    internal fun dismissRequest(id: Any) {
        val req = currentRequest ?: return
        if (req.id == id && req.visible) {
            currentRequest = req.copy(visible = false)
        }
    }
}

val LocalYumaPopupSheetHost = compositionLocalOf<YumaPopupSheetHostState?> { null }

@Composable
fun YumaPopupSheetHost(state: YumaPopupSheetHostState, modifier: Modifier = Modifier) {
    val request = state.currentRequest ?: return
    val currentRequest by rememberUpdatedState(request)
    val onProgressProviderChanged: (((() -> Float)) -> Unit)? = remember(request.id, state) {
        { provider ->
            state.progressProvider = provider
            currentRequest.onProgressProviderChanged?.invoke(provider)
        }
    }
    val onDismissFinished = remember(request.id, state) {
        {
            currentRequest.onDismissFinished?.invoke()
            state.unregister(currentRequest.id)
        }
    }
    Box(modifier = modifier) {
        key(request.id) {
            YumaPopupSheetContent(
                visible = request.visible,
                onDismiss = request.onDismiss,
                modifier = request.modifier,
                containerColor = request.containerColor,
                contentColor = request.contentColor,
                showDragHandle = request.showDragHandle,
                onProgressProviderChanged = onProgressProviderChanged,
                onDismissFinished = onDismissFinished,
                content = request.content,
            )
        }
    }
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
        val currentVisible by rememberUpdatedState(visible)
        SideEffect {
            if (visible || host.currentRequest?.id == requestId) {
                host.register(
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
        }
        DisposableEffect(requestId) {
            onDispose {
                if (currentVisible) {
                    host.dismissRequest(requestId)
                }
            }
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
) {
    var isMounted by remember { mutableStateOf(visible) }
    if (visible && !isMounted) {
        isMounted = true
    }

    if (!isMounted) return

    val scope = rememberCoroutineScope()

    val density = LocalDensity.current
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val extraClearancePx = with(density) { YumaSheetTokens.DismissExtraClearance.toPx() }

    var sheetHeightPx by remember { mutableFloatStateOf(0f) }
    var hasInitializedEnter by remember { mutableStateOf(false) }
    var isUserDragging by remember { mutableStateOf(false) }
    val offsetY = remember { Animatable(0f) }

    val progressProvider: () -> Float = remember {
        {
            if (sheetHeightPx <= 0f || (!hasInitializedEnter && visible)) {
                0f
            } else {
                (1f - (offsetY.value / sheetHeightPx)).coerceIn(0f, 1f)
            }
        }
    }

    DisposableEffect(onProgressProviderChanged) {
        onProgressProviderChanged?.invoke(progressProvider)
        onDispose {
            onProgressProviderChanged?.invoke { 0f }
        }
    }

    LaunchedEffect(visible, sheetHeightPx) {
        val animSpec = spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        )
        val offscreenY = sheetHeightPx + navBarBottomPx + extraClearancePx
        if (visible) {
            if (sheetHeightPx <= 0f) return@LaunchedEffect
            if (!hasInitializedEnter) {
                offsetY.snapTo(offscreenY)
                hasInitializedEnter = true
            }
            offsetY.animateTo(0f, animSpec)
        } else {
            isUserDragging = false
            if (sheetHeightPx > 0f && hasInitializedEnter) {
                offsetY.animateTo(offscreenY, animSpec)
            }
            hasInitializedEnter = false
            isMounted = false
            onDismissFinished?.invoke()
        }
    }

    BackHandler(enabled = visible) {
        onDismiss()
    }

    fun settleOrDismiss(velocityY: Float) {
        if (!visible || sheetHeightPx <= 0f) return
        val shouldDismiss =
            offsetY.value > sheetHeightPx * YumaSheetTokens.DismissDragFraction ||
                (velocityY > YumaSheetTokens.DismissVelocityPx && offsetY.value > 0f)
        if (shouldDismiss) {
            onDismiss()
        } else {
            scope.launch {
                offsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
        }
    }

    val nestedScrollConnection = remember(visible) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || !visible || offsetY.value <= 0f) {
                    return Offset.Zero
                }
                val newOffset = (offsetY.value + available.y).coerceAtLeast(0f)
                val consumedY = newOffset - offsetY.value
                isUserDragging = newOffset > 0f
                scope.launch { offsetY.snapTo(newOffset) }
                return Offset(0f, consumedY)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput || !visible || available.y <= 0f) {
                    return Offset.Zero
                }
                val newOffset = (offsetY.value + available.y).coerceAtLeast(0f)
                val consumedY = newOffset - offsetY.value
                isUserDragging = true
                scope.launch { offsetY.snapTo(newOffset) }
                return Offset(0f, consumedY)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                isUserDragging = false
                if (!visible || offsetY.value <= 0f) return Velocity.Zero
                settleOrDismiss(available.y)
                return Velocity(0f, available.y)
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                isUserDragging = false
                if (!visible || offsetY.value <= 0f) return Velocity.Zero
                settleOrDismiss(available.y)
                return Velocity(0f, available.y)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val alpha = (YumaSheetTokens.ScrimMaxAlpha * progressProvider()).coerceIn(0f, 1f)
                    if (alpha > 0f) {
                        drawRect(Color.Black.copy(alpha = alpha))
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val maxSheetHeight = minOf(
                maxHeight * YumaSheetTokens.MaxHeightFraction,
                (maxHeight - statusBarTop - YumaSheetTokens.TopClearance).coerceAtLeast(120.dp),
            )
            val baseYumaColors = LocalYumaColors.current
            val resolvedContainerColor = if (containerColor.isSpecified) {
                containerColor
            } else {
                baseYumaColors.sheetBackground
            }
            val resolvedContentColor = if (contentColor.isSpecified) {
                contentColor
            } else {
                baseYumaColors.textPrimary
            }
            val sheetYumaColors = remember(baseYumaColors) {
                baseYumaColors.copy(
                    glassBackground = baseYumaColors.sheetSurfaceElevated,
                    cardBackgroundOpaque = baseYumaColors.sheetSurfaceElevated,
                )
            }
            val sheetShape = RoundedCornerShape(SettingsDimensions.BottomSheetCornerRadius)
            val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
            val topGlowAlpha = if (isDark) 0.14f else 0.09f
            val primaryGlowColor = MaterialTheme.colorScheme.primary

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = YumaSheetTokens.HorizontalMargin)
                    .heightIn(max = maxSheetHeight)
                    .onSizeChanged { sheetHeightPx = it.height.toFloat() }
                    .graphicsLayer {
                        translationY = if (!hasInitializedEnter && visible) {
                            SheetOffscreenFallbackPx
                        } else {
                            offsetY.value
                        }
                    }
                    .nestedScroll(nestedScrollConnection)
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta ->
                            if (!visible || sheetHeightPx <= 0f) return@rememberDraggableState
                            scope.launch {
                                offsetY.snapTo((offsetY.value + delta).coerceAtLeast(0f))
                            }
                        },
                        onDragStarted = {
                            if (visible && sheetHeightPx > 0f) {
                                isUserDragging = true
                            }
                        },
                        onDragStopped = { velocity ->
                            isUserDragging = false
                            settleOrDismiss(velocity)
                        },
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .shadow(elevation = 10.dp, shape = sheetShape, clip = false)
                    .clip(sheetShape)
                    .background(resolvedContainerColor, sheetShape)
                    .drawWithCache {
                        val glowBrush = Brush.verticalGradient(
                            0.0f to primaryGlowColor.copy(alpha = topGlowAlpha),
                            0.5f to Color.Transparent,
                            startY = 0f,
                            endY = size.height,
                        )
                        onDrawBehind {
                            drawRect(brush = glowBrush)
                        }
                    },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = YumaSheetTokens.ContentHorizontalPadding,
                            end = YumaSheetTokens.ContentHorizontalPadding,
                            top = YumaSheetTokens.ContentTopPadding,
                            bottom = YumaSheetTokens.ContentBottomPadding,
                        ),
                ) {
                    if (showDragHandle) {
                        val handleColor = baseYumaColors.textSecondary.copy(alpha = 0.55f)
                        val animationLevel = LocalAnimationLevel.current
                        val handlePath = remember { Path() }
                        Canvas(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = YumaSheetTokens.HandleBottomPadding)
                                .size(
                                    width = YumaSheetTokens.HandleWidth,
                                    height = YumaSheetTokens.HandleCanvasHeight,
                                ),
                        ) {
                            val strokeWidthPx = YumaSheetTokens.HandleHeight.toPx()
                            val halfStroke = strokeWidthPx / 2f
                            val dragDown = if (animationLevel == AnimationLevel.OFF || !isUserDragging || sheetHeightPx <= 0f) {
                                0f
                            } else {
                                (offsetY.value / (sheetHeightPx * YumaSheetTokens.DismissDragFraction)).coerceIn(0f, 1f)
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
                                color = handleColor,
                                style = Stroke(
                                    width = strokeWidthPx,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )
                        }
                    }
                    CompositionLocalProvider(
                        LocalYumaColors provides sheetYumaColors,
                        LocalContentColor provides resolvedContentColor,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                            content = content,
                        )
                    }
                }
            }
        }
    }
}
