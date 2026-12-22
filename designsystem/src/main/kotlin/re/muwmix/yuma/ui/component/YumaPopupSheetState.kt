// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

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

/**
 * One sheet in the stack. [offsetAnimatable] is the single animation clock:
 * 0f = resting open, 1f = dismissed offscreen. It is read only inside draw-phase
 * blocks (`graphicsLayer`, `drawBehind`, `drawWithContent`) by the host, the
 * scrim and the sheet itself, so per-frame values never recompose composition.
 */
class YumaPopupSheetFrame internal constructor(
    request: YumaPopupSheetRequest,
) {
    val id: Any = request.id

    internal var request: YumaPopupSheetRequest by mutableStateOf(request)

    val offsetAnimatable: Animatable<Float, AnimationVector1D> = Animatable(1f)

    internal val dragOffsetFraction: MutableFloatState = mutableFloatStateOf(0f)

    internal val isDragActive: MutableState<Boolean> = mutableStateOf(false)

    val presence: Float
        get() = (1f - currentSheetOffset(offsetAnimatable, dragOffsetFraction, isDragActive)).coerceIn(0f, 1f)

    /** Exit has started; the frame stays composed until its exit animation completes. */
    var closing: Boolean by mutableStateOf(false)
        internal set

    /**
     * Measured card height in px, written from `onSizeChanged` (layout phase) and
     * read only in draw/layout phases by covered sheets below this frame.
     */
    var heightPx: Float by mutableFloatStateOf(0f)
        internal set
}

@Stable
class YumaPopupSheetHostState {
    internal val frames = mutableStateListOf<YumaPopupSheetFrame>()

    /**
     * Kept for existing readers: recession must stay monotonic, so it reports the
     * maximum presence across the whole stack instead of only the front sheet.
     */
    var progressProvider: (() -> Float)? by mutableStateOf({ maxPresence() })
        internal set

    private fun maxPresence(): Float =
        frames.maxOfOrNull { it.presence } ?: 0f

    internal fun frameIndexOf(id: Any): Int = frames.indexOfFirst { it.id == id }

    /** Front-most frame that is not already exiting. */
    internal fun topFrame(): YumaPopupSheetFrame? = frames.lastOrNull { !it.closing }

    internal fun sync(request: YumaPopupSheetRequest) {
        val index = frameIndexOf(request.id)
        if (index < 0) {
            if (request.visible) {
                frames += YumaPopupSheetFrame(request)
            }
            return
        }
        val frame = frames[index]
        frame.request = request
        // Declarative lifecycle: hiding starts the exit, re-showing before the
        // exit completes revives the same frame instead of stacking a copy.
        frame.closing = !request.visible
    }

    /** Marks [id] closing without removing it; the host plays the exit to completion. */
    internal fun requestClosing(id: Any) {
        val frame = frames.getOrNull(frameIndexOf(id)) ?: return
        frame.request = frame.request.copy(visible = false)
        frame.closing = true
    }

    /** Dismissal always goes through the top frame's own callback, so callers keep owning visibility. */
    internal fun dismissTop() {
        topFrame()?.let { it.request.onDismiss() }
    }

    internal fun finishFrame(id: Any) {
        val index = frameIndexOf(id)
        if (index < 0) return
        val frame = frames[index]
        if (!frame.closing) return
        frames.removeAt(index)
        frame.request.onDismissFinished?.invoke()
        frame.request.onProgressProviderChanged?.invoke { 0f }
    }
}

val LocalYumaPopupSheetHost = compositionLocalOf<YumaPopupSheetHostState?> { null }
