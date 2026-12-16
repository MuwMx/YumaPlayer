/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import android.os.SystemClock
import androidx.compose.animation.Animatable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

internal enum class VideoPane { LYRICS, QUEUE }

@Immutable
internal class SeekFlash(val forward: Boolean, val seconds: Int, val atMs: Long)

private const val SEEK_CHAIN_MS = 900L
private const val PANE_OPEN_MS = 620
private const val PANE_CLOSE_MS = 480
private const val AMBIENT_FADE_MS = 1_400
private const val AMBIENT_MIN_CHANGE = 0.04f

internal val PaneEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

@Stable
internal class VideoFrame(val width: Dp, val height: Dp) {
    val upright: Boolean = height > width
    val paneWidth: Dp = if (upright) width else (width * 0.4f).coerceIn(280.dp, 420.dp)
    val videoSlide: Dp = if (upright) 0.dp else paneWidth * 0.4f
    val lineWidth: Dp = if (upright) (width - 30.dp).coerceAtLeast(120.dp) else paneWidth
    val edgeStart: Dp = if (upright) 20.dp else 48.dp
    val edgeEnd: Dp = if (upright) 20.dp else 54.dp
}

@Stable
internal class VideoModeState(private val scope: CoroutineScope) {
    val pane = Animatable(0f)

    var paneContent by mutableStateOf(VideoPane.LYRICS)
    var paneMounted by mutableStateOf(false)
        private set
    var paneDragging by mutableStateOf(false)
    var controlsShown by mutableStateOf(false)
    var menuOpen by mutableStateOf(false)
    var seekFlash by mutableStateOf<SeekFlash?>(null)
    var lastTouchMs by mutableLongStateOf(0L)
        private set
    var regularRowHeightPx = 0
    var flyingLine by mutableIntStateOf(-1)

    private var paneJob: Job? = null
    private var dragValue = 0f

    val paneOpen: Boolean get() = pane.targetValue > 0.5f

    fun touched() {
        lastTouchMs = SystemClock.uptimeMillis()
    }

    fun flashSeek(forward: Boolean) {
        val now = SystemClock.uptimeMillis()
        val last = seekFlash
        val chained = last != null && last.forward == forward && now - last.atMs < SEEK_CHAIN_MS
        seekFlash = SeekFlash(forward, if (chained) last.seconds + 10 else 10, now)
    }

    fun toggleControls() {
        controlsShown = !controlsShown
        touched()
    }

    fun openPane(content: VideoPane = paneContent) {
        paneContent = content
        val wasMounted = paneMounted
        paneMounted = true
        paneJob?.cancel()
        paneJob = scope.launch {
            // Build the pane offscreen before starting the glide so the first frame never stalls.
            if (!wasMounted) repeat(2) { withFrameNanos { } }
            pane.animateTo(1f, tween(PANE_OPEN_MS, easing = PaneEasing))
        }
    }

    fun closePane() {
        paneJob?.cancel()
        paneJob = scope.launch {
            pane.animateTo(0f, tween(PANE_CLOSE_MS, easing = PaneEasing))
            paneMounted = false
            paneContent = VideoPane.LYRICS
        }
    }

    fun startPaneDrag() {
        paneJob?.cancel()
        paneMounted = true
        paneDragging = true
        dragValue = pane.value
    }

    fun dragPaneBy(delta: Float) {
        dragValue = (dragValue + delta).coerceIn(0f, 1f)
        val target = dragValue
        scope.launch { pane.snapTo(target) }
    }

    fun settlePane(velocity: Float) {
        paneDragging = false
        val open = when {
            velocity > 0.8f -> true
            velocity < -0.8f -> false
            else -> pane.value > 0.4f
        }
        paneJob?.cancel()
        paneJob = scope.launch {
            pane.animateTo(
                targetValue = if (open) 1f else 0f,
                animationSpec = spring(dampingRatio = 1f, stiffness = 260f),
                initialVelocity = velocity,
            )
            if (!open) {
                paneMounted = false
                paneContent = VideoPane.LYRICS
            }
        }
    }
}

@Stable
internal class VideoAmbientState(private val scope: CoroutineScope) {
    val backLeft = Animatable(Color.Black)
    val backRight = Animatable(Color.Black)
    private val paneTone = Animatable(Color(0xFF1E1E1E))
    val pane: State<Color> = paneTone.asState()

    private var seenLeft: Color? = null
    private var seenRight: Color? = null

    fun follow(left: Color, right: Color) {
        val lastL = seenLeft
        val lastR = seenRight
        if (lastL != null && lastR != null &&
            distance(lastL, left) < AMBIENT_MIN_CHANGE &&
            distance(lastR, right) < AMBIENT_MIN_CHANGE
        ) {
            return
        }
        seenLeft = left
        seenRight = right
        val spec = tween<Color>(AMBIENT_FADE_MS, easing = FastOutSlowInEasing)
        scope.launch { backLeft.animateTo(tone(left, 0.16f), spec) }
        scope.launch { backRight.animateTo(tone(right, 0.16f), spec) }
        scope.launch { paneTone.animateTo(tone(right, 0.24f), spec) }
    }

    private fun distance(a: Color, b: Color): Float =
        maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue))

    private fun tone(color: Color, maxLightness: Float): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color.toArgb(), hsl)
        hsl[1] = hsl[1] * 0.8f
        hsl[2] = hsl[2].coerceIn(0.06f, maxLightness)
        return Color(ColorUtils.HSLToColor(hsl))
    }
}
