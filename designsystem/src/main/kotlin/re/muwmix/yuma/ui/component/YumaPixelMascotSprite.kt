/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.designsystem.R
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.ui.platform.LocalResources

private val DEFAULT_FRAME_DURATION = 250.milliseconds
private const val DEFAULT_HOLD_FRAME_INDEX = 4
private val DEFAULT_HOLD_FRAME_DURATION = 550.milliseconds

@Composable
fun YumaPixelMascotSprite(
    isAnimating: Boolean,
    modifier: Modifier = Modifier,
    @DrawableRes spriteRes: Int = R.drawable.yuma_dj,
    preloadedBitmap: ImageBitmap? = null,
    columns: Int = 3,
    rows: Int = 3,
    frameCount: Int = columns * rows,
    frameSequence: List<Int>? = null,
    startFrameIndex: Int = 0,
    fixedFrameIndex: Int? = null,
    frameDuration: Duration = DEFAULT_FRAME_DURATION,
    holdFrameIndex: Int = DEFAULT_HOLD_FRAME_INDEX,
    holdFrameDuration: Duration = DEFAULT_HOLD_FRAME_DURATION,
    frameDurations: List<Duration>? = null,
    loop: Boolean = true,
    onFinished: (() -> Unit)? = null,
) {
    val resources = LocalResources.current
    val sheet = remember(spriteRes, resources, preloadedBitmap) {
        preloadedBitmap ?: ImageBitmap.imageResource(resources, spriteRes)
    }
    val currentOnFinished by rememberUpdatedState(onFinished)

    val maxCells = columns * rows
    val safeFrameCount = frameCount.coerceIn(0, maxCells)
    val safeSequence = frameSequence?.takeIf { it.isNotEmpty() }
    val safeStartFrame = if (safeFrameCount > 0) startFrameIndex.coerceIn(0, safeFrameCount - 1) else 0
    val animationsDisabled = LocalAnimationsDisabled.current
    val safeFixedFrame = when {
        safeFrameCount <= 0 -> null
        fixedFrameIndex != null -> fixedFrameIndex.coerceIn(0, safeFrameCount - 1)
        animationsDisabled -> safeStartFrame
        else -> null
    }
    val initialFrame = safeFixedFrame
        ?: if (safeSequence != null && maxCells > 0) safeSequence[0].coerceIn(0, maxCells - 1) else safeStartFrame

    var frameIndex by remember { mutableIntStateOf(initialFrame) }

    val delayForFrame: (Int) -> Duration = { frame ->
        if (frameDurations != null && frameDurations.isNotEmpty()) {
            frameDurations[frame.coerceAtLeast(0) % frameDurations.size]
        } else if (frame == holdFrameIndex) {
            holdFrameDuration
        } else {
            frameDuration
        }
    }

    LaunchedEffect(
        isAnimating,
        spriteRes,
        columns,
        rows,
        frameCount,
        frameSequence,
        startFrameIndex,
        fixedFrameIndex,
        frameDuration,
        holdFrameIndex,
        holdFrameDuration,
        frameDurations,
        animationsDisabled,
        loop,
    ) {
        if (columns <= 0 || rows <= 0 || safeFrameCount <= 0) {
            frameIndex = 0
            return@LaunchedEffect
        }
        if (safeFixedFrame != null) {
            frameIndex = safeFixedFrame
            return@LaunchedEffect
        }
        if (safeSequence != null) {
            var seqIdx = 0
            frameIndex = safeSequence[0].coerceIn(0, maxCells - 1)
            if (!isAnimating) {
                return@LaunchedEffect
            }
            while (true) {
                val nextDelay = delayForFrame(frameIndex)
                if (nextDelay <= Duration.ZERO) {
                    return@LaunchedEffect
                }
                delay(nextDelay)
                val nextSeqIdx = seqIdx + 1
                if (nextSeqIdx >= safeSequence.size) {
                    if (loop) {
                        seqIdx = 0
                        frameIndex = safeSequence[0].coerceIn(0, maxCells - 1)
                    } else {
                        currentOnFinished?.invoke()
                        break
                    }
                } else {
                    seqIdx = nextSeqIdx
                    frameIndex = safeSequence[seqIdx].coerceIn(0, maxCells - 1)
                }
            }
            return@LaunchedEffect
        }
        frameIndex = safeStartFrame
        if (!isAnimating) {
            return@LaunchedEffect
        }
        while (true) {
            val nextDelay = delayForFrame(frameIndex)
            if (nextDelay <= Duration.ZERO) {
                return@LaunchedEffect
            }
            delay(nextDelay)
            val nextFrame = frameIndex + 1
            if (nextFrame >= safeFrameCount) {
                if (loop) {
                    frameIndex = safeStartFrame
                } else {
                    currentOnFinished?.invoke()
                    break
                }
            } else {
                frameIndex = nextFrame
            }
        }
    }

    Canvas(modifier = modifier) {
        if (columns <= 0 || rows <= 0 || safeFrameCount <= 0) return@Canvas
        val frameW = sheet.width / columns
        val frameH = sheet.height / rows
        val dstW = size.width.toInt()
        val dstH = size.height.toInt()
        if (frameW <= 0 || frameH <= 0 || dstW <= 0 || dstH <= 0) return@Canvas

        val maxFrameIndex = if (safeSequence != null) maxCells - 1 else safeFrameCount - 1
        val safeFrame = (safeFixedFrame ?: frameIndex).coerceIn(0, maxFrameIndex)
        val col = safeFrame % columns
        val row = safeFrame / columns

        drawImage(
            image = sheet,
            srcOffset = IntOffset(col * frameW, row * frameH),
            srcSize = IntSize(frameW, frameH),
            dstSize = IntSize(dstW, dstH),
            filterQuality = FilterQuality.None,
        )
    }
}
