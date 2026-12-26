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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import re.muwmix.yuma.designsystem.R
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.ui.platform.LocalResources

@Composable
fun YumaPixelMascotSprite(
    isAnimating: Boolean,
    modifier: Modifier = Modifier,
    @DrawableRes spriteRes: Int = R.drawable.yuma_dj,
    columns: Int = 3,
    rows: Int = 3,
    frameDurationProvider: (frameIndex: Int) -> Long = { frame -> if (frame == 4) 550L else 250L },
) {
    val resources = LocalResources.current
    val sheet = remember(spriteRes, resources) {
        ImageBitmap.imageResource(resources, spriteRes)
    }

    var frameIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(isAnimating, columns, rows, frameDurationProvider) {
        val totalFrames = columns * rows
        if (!isAnimating || columns <= 0 || rows <= 0 || totalFrames <= 0) {
            frameIndex = 0
            return@LaunchedEffect
        }
        while (true) {
            val durationMs = frameDurationProvider(frameIndex)
            if (durationMs <= 0L) {
                frameIndex = 0
                return@LaunchedEffect
            }
            delay(durationMs.milliseconds)
            frameIndex = (frameIndex + 1) % totalFrames
        }
    }

    Canvas(modifier = modifier) {
        if (columns <= 0 || rows <= 0) return@Canvas
        val frameW = sheet.width / columns
        val frameH = sheet.height / rows
        val dstW = size.width.toInt()
        val dstH = size.height.toInt()
        if (frameW <= 0 || frameH <= 0 || dstW <= 0 || dstH <= 0) return@Canvas

        val totalFrames = columns * rows
        val safeFrame = frameIndex.mod(totalFrames)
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
