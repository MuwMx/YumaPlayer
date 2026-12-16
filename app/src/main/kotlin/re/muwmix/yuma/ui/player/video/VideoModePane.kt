/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.LocalBlurDisabled
import re.muwmix.yuma.ui.component.glass.BlurEffectCache
import re.muwmix.yuma.ui.component.glass.DownscaledBlur
import re.muwmix.yuma.ui.component.glass.GlassBlurQuality
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.glass.LocalGlassConfig
import re.muwmix.yuma.ui.component.glass.drawGlassNode
import re.muwmix.yuma.ui.component.glass.glassNodeHasContent
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.player.queue_0.QueueScreen
import re.muwmix.yuma.ui.state.QueueUiState
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PANE_BLUR_PX = 64f
private const val PANE_BLUR_RAMP = 0.34f
private const val PANE_TINT_ALPHA = 0.6f
private const val FLAT_TINT_ALPHA = 0.9f

private const val HANDLE_REST_ALPHA = 0.32f
private const val HANDLE_OPEN_ALPHA = 0.5f
private val HandleWidth = 36.dp
private val HandleHeight = 4.dp
private val HandleTop = 16.dp
private val HandleBottom = 10.dp
private val HandleOpenTouchHeight = 56.dp
private val HandleExclusionWidth = 180.dp
private val HandleExclusionHeight = 48.dp

@Composable
internal fun BoxScope.VideoPaneBackdrop(
    glass: GlassState,
    frame: VideoFrame,
    state: VideoModeState,
    tint: State<Color>,
) {
    val blurDisabled = LocalBlurDisabled.current
    val glassConfig = LocalGlassConfig.current
    val blur = !blurDisabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val progressive = blur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        glassConfig.quality == GlassBlurQuality.HIGH &&
        glassConfig.enableProgressiveBlur
    val density = LocalDensity.current
    val paneLeftPx = with(density) { (frame.width - frame.paneWidth).toPx() }
    val slidePx = with(density) { frame.videoSlide.toPx() }
    val rampMask = remember(progressive) {
        if (progressive) {
            null
        } else {
            Brush.horizontalGradient(0f to Color.Transparent, PANE_BLUR_RAMP to Color.Black, 1f to Color.Black)
        }
    }

    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .width(frame.paneWidth)
            .fillMaxHeight()
            .graphicsLayer { alpha = smooth(state.pane.value * 1.4f) },
    ) {
        if (blur) {
            DownscaledBlur(
                radius = { BlurEffectCache.effectiveRadius(PANE_BLUR_PX, disableBlur = blurDisabled) },
                tileMode = Shader.TileMode.CLAMP,
                mask = rampMask,
                growDown = if (progressive) true else null,
                growAcross = true,
                growRamp = PANE_BLUR_RAMP,
                modifier = Modifier.fillMaxSize(),
            ) { _ ->
                val node = glass.renderNode ?: return@DownscaledBlur
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !glassNodeHasContent(node)) return@DownscaledBlur
                val videoLeft = -slidePx * state.pane.value
                translate(left = videoLeft - paneLeftPx) {
                    drawIntoCanvas { it.nativeCanvas.drawGlassNode(node) }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val color = tint.value
                    val strength = if (blur) PANE_TINT_ALPHA else FLAT_TINT_ALPHA
                    drawRect(
                        Brush.horizontalGradient(
                            0f to color.copy(alpha = 0f),
                            PANE_BLUR_RAMP to color.copy(alpha = strength),
                            1f to color.copy(alpha = strength),
                        ),
                    )
                },
        )
    }
}

@Composable
internal fun BoxScope.VideoPaneContent(
    frame: VideoFrame,
    state: VideoModeState,
    lyricsSyncOffset: Int,
    queueState: QueueUiState,
    onQueueAction: (PlayerAction) -> Unit,
) {
    val travelPx = with(LocalDensity.current) { (frame.height * 0.7f).toPx().coerceAtLeast(1f) }
    val paneNestedScroll = remember(state, travelPx) {
        object : NestedScrollConnection {
            private var dragging = false

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!dragging || source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y < 0f) {
                    val remainingPx = ((1f - state.pane.value) * travelPx).coerceAtLeast(0f)
                    val consumeY = available.y.coerceAtLeast(-remainingPx)
                    if (consumeY < 0f) {
                        state.dragPaneBy(-consumeY / travelPx)
                    }
                    if (available.y <= -remainingPx) {
                        dragging = false
                        state.settlePane(0f)
                    }
                    return Offset(0f, consumeY)
                }
                if (available.y > 0f) {
                    state.dragPaneBy(-available.y / travelPx)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                if (!dragging) {
                    dragging = true
                    state.startPaneDrag()
                }
                state.dragPaneBy(-available.y / travelPx)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!dragging) return Velocity.Zero
                dragging = false
                state.settlePane(-available.y / travelPx)
                return available
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (!dragging) return Velocity.Zero
                dragging = false
                state.settlePane(-available.y / travelPx)
                return available
            }
        }
    }

    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .width(frame.paneWidth)
            .fillMaxHeight()
            .nestedScroll(paneNestedScroll),
    ) {
        when (state.paneContent) {
            VideoPane.LYRICS -> VideoPaneLyrics(
                lyricsSyncOffset = lyricsSyncOffset,
                state = state,
            )

            VideoPane.QUEUE -> QueueScreen(
                state = queueState,
                onAction = onQueueAction,
                onCloseClick = state::closePane,
                queueFractionProvider = { state.pane.value },
                isSheetActive = state.paneMounted,
                contentPadding = PaddingValues(top = PaneListTop),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = state.pane.value
                        alpha = smooth(p)
                        translationY = (1f - p) * 56.dp.toPx()
                    },
            )
        }
    }
}

@Composable
internal fun BoxScope.VideoPaneHandle(
    frame: VideoFrame,
    state: VideoModeState,
) {
    val density = LocalDensity.current
    val travel = with(density) { (frame.height - HandleTop - HandleBottom - HandleHeight).toPx() }
    val handleOpen by remember { derivedStateOf { state.paneMounted || state.pane.value > 0.001f || state.paneDragging } }
    if (handleOpen) {
        val dragTravelPx = with(density) { (frame.height * 0.7f).toPx().coerceAtLeast(1f) }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(frame.paneWidth, HandleOpenTouchHeight)
                .pointerInput(state, frame) {
                    detectTapGestures(
                        onTap = {
                            if (state.paneOpen) state.closePane() else state.openPane(state.paneContent)
                        },
                    )
                }
                .pointerInput(state, dragTravelPx) {
                    val tracker = VelocityTracker()
                    detectVerticalDragGestures(
                        onDragStart = {
                            tracker.resetTracking()
                            state.startPaneDrag()
                        },
                        onVerticalDrag = { change, dy ->
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            state.dragPaneBy(-dy / dragTravelPx)
                        },
                        onDragEnd = {
                            state.settlePane(-tracker.calculateVelocity().y / dragTravelPx)
                        },
                        onDragCancel = {
                            state.settlePane(0f)
                        },
                    )
                },
        )
    }
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(end = ((frame.paneWidth - HandleWidth) / 2).coerceAtLeast(0.dp), top = HandleTop)
            .offset {
                IntOffset(0, (travel * (1f - state.pane.value)).roundToInt())
            }
            .graphicsLayer {
                alpha = HANDLE_REST_ALPHA + (HANDLE_OPEN_ALPHA - HANDLE_REST_ALPHA) * state.pane.value
            }
            .size(HandleWidth, HandleHeight)
            .clip(CircleShape)
            .background(Color.White),
    )
    val closed by remember { derivedStateOf { state.pane.value < 0.001f && !state.paneDragging } }
    if (closed) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = ((frame.paneWidth - HandleExclusionWidth) / 2).coerceAtLeast(0.dp))
                .size(HandleExclusionWidth, HandleExclusionHeight)
                .systemGestureExclusion(),
        )
    }
}

internal fun paneHandleZone(frame: VideoFrame, open: Boolean, x: Float, y: Float, density: Density): Boolean =
    with(density) {
        val left = (frame.width - frame.paneWidth).toPx()
        if (open) return x >= left && y < 56.dp.toPx()
        val center = (frame.width - frame.paneWidth / 2).toPx()
        abs(x - center) < (HandleExclusionWidth / 2).toPx() && y > (frame.height - HandleExclusionHeight).toPx()
    }

internal fun paneSide(frame: VideoFrame, x: Float, density: Density): Boolean =
    with(density) { x >= (frame.width - frame.paneWidth).toPx() }
