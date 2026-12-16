/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp

private const val PANE_DRAG_SHARE = 0.7f
private val CloseDrag = 48.dp

private enum class DragMode { NONE, UNDECIDED, PANE, COLLAPSE }

internal fun Modifier.videoGestures(
    state: VideoModeState,
    frame: VideoFrame,
    onCollapse: () -> Unit,
    onSeek: (forward: Boolean) -> Unit,
): Modifier = this
    .pointerInput(state, frame) {
        detectTapGestures(
            onDoubleTap = { offset ->
                val videoWidth = size.width - (frame.paneWidth.toPx() * state.pane.value)
                if (offset.x < videoWidth) {
                    state.touched()
                    onSeek(offset.x > videoWidth / 2f)
                }
            },
            onTap = { offset ->
                if (paneHandleZone(frame, state.paneOpen, offset.x, offset.y, this)) {
                    if (state.paneOpen) state.closePane() else state.openPane(VideoPane.LYRICS)
                } else {
                    state.toggleControls()
                }
            },
        )
    }
    .pointerInput(state, frame) {
        val travel = size.height * PANE_DRAG_SHARE
        val closePx = CloseDrag.toPx()
        val tracker = VelocityTracker()
        var mode = DragMode.NONE
        var pulled = 0f
        detectVerticalDragGestures(
            onDragStart = { offset ->
                tracker.resetTracking()
                pulled = 0f
                mode = when {
                    state.paneOpen && paneHandleZone(frame, true, offset.x, offset.y, this) -> {
                        state.startPaneDrag()
                        DragMode.PANE
                    }
                    state.paneOpen || state.paneDragging -> DragMode.NONE
                    paneSide(frame, offset.x, this) -> DragMode.UNDECIDED
                    else -> DragMode.COLLAPSE
                }
            },
            onVerticalDrag = { change, dy ->
                tracker.addPosition(change.uptimeMillis, change.position)
                if (mode == DragMode.UNDECIDED) {
                    mode = if (dy < 0f) {
                        state.startPaneDrag()
                        DragMode.PANE
                    } else {
                        DragMode.COLLAPSE
                    }
                }
                when (mode) {
                    DragMode.PANE -> {
                        change.consume()
                        state.dragPaneBy(-dy / travel)
                    }
                    DragMode.COLLAPSE -> {
                        change.consume()
                        pulled += dy
                        if (pulled > closePx) {
                            mode = DragMode.NONE
                            onCollapse()
                        }
                    }
                    else -> Unit
                }
            },
            onDragEnd = {
                if (mode == DragMode.PANE) state.settlePane(-tracker.calculateVelocity().y / travel)
                mode = DragMode.NONE
            },
            onDragCancel = {
                if (mode == DragMode.PANE) state.settlePane(0f)
                mode = DragMode.NONE
            },
        )
    }
