// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.component

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.designsystem.R

private const val MAX_CACHED_INLINE_MASCOT_SHEETS = 4
private const val INLINE_MASCOT_GRID = 2
private const val INLINE_MASCOT_FRAME_COUNT = 4

private val inlineMascotBitmapCache = LruCache<String, ImageBitmap>(MAX_CACHED_INLINE_MASCOT_SHEETS)

object YumaInlineMascotVisibility {
    private val activeCount = AtomicInteger(0)
    private val _isVisible = MutableStateFlow(false)
    val isVisible: StateFlow<Boolean> = _isVisible.asStateFlow()

    fun enter() {
        if (activeCount.incrementAndGet() == 1) {
            _isVisible.value = true
        }
    }

    fun exit() {
        val remaining = activeCount.updateAndGet { count -> (count - 1).coerceAtLeast(0) }
        _isVisible.value = remaining > 0
    }
}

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
    @DrawableRes spriteRes: Int,
    columns: Int,
    rows: Int,
    targetFramePx: Int,
): ImageBitmap? {
    if (columns <= 0 || rows <= 0) return null
    val safeTargetFramePx = targetFramePx.coerceAtLeast(1)
    val boundsOptions = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        inScaled = false
    }
    BitmapFactory.decodeResource(resources, spriteRes, boundsOptions)
    val outWidth = boundsOptions.outWidth
    val outHeight = boundsOptions.outHeight
    if (outWidth <= 0 || outHeight <= 0) return null

    val targetSheetWidth = (safeTargetFramePx * columns).coerceAtMost(outWidth)
    val targetSheetHeight = (safeTargetFramePx * rows).coerceAtMost(outHeight)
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
    return BitmapFactory.decodeResource(resources, spriteRes, decodeOptions)?.asImageBitmap()
}

@Composable
private fun rememberSampledMascotBitmap(
    @DrawableRes spriteRes: Int,
    columns: Int,
    rows: Int,
    targetSize: Dp,
): ImageBitmap? {
    val resources = LocalResources.current
    val density = LocalDensity.current
    val targetFramePx = with(density) { targetSize.roundToPx() }.coerceAtLeast(1)
    val cacheKey = "$spriteRes:$targetFramePx"
    var bitmap by remember(cacheKey) {
        mutableStateOf(inlineMascotBitmapCache.get(cacheKey))
    }

    LaunchedEffect(cacheKey, resources) {
        if (bitmap != null) return@LaunchedEffect
        val cached = inlineMascotBitmapCache.get(cacheKey)
        if (cached != null) {
            bitmap = cached
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.IO) {
            decodeSampledMascotSheet(
                resources = resources,
                spriteRes = spriteRes,
                columns = columns,
                rows = rows,
                targetFramePx = targetFramePx,
            )
        }
        if (decoded != null) {
            inlineMascotBitmapCache.put(cacheKey, decoded)
            bitmap = decoded
        }
    }
    return bitmap
}

@Composable
private fun TrackInlineMascotVisibility() {
    DisposableEffect(Unit) {
        YumaInlineMascotVisibility.enter()
        onDispose { YumaInlineMascotVisibility.exit() }
    }
}

@Composable
fun YumaLoadingMascot(
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    contentDescription: String? = null,
) {
    TrackInlineMascotVisibility()
    val animationsDisabled = LocalAnimationsDisabled.current
    val bitmap = rememberSampledMascotBitmap(
        spriteRes = R.drawable.yuma_loading,
        columns = INLINE_MASCOT_GRID,
        rows = INLINE_MASCOT_GRID,
        targetSize = size,
    )
    val description = contentDescription
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size),
    ) {
        if (bitmap != null) {
            YumaPixelMascotSprite(
                isAnimating = !animationsDisabled,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (description != null) {
                            Modifier.semantics { this.contentDescription = description }
                        } else {
                            Modifier
                        },
                    ),
                spriteRes = R.drawable.yuma_loading,
                preloadedBitmap = bitmap,
                columns = INLINE_MASCOT_GRID,
                rows = INLINE_MASCOT_GRID,
                frameCount = INLINE_MASCOT_FRAME_COUNT,
                frameSequence = listOf(0, 1, 2, 3),
                fixedFrameIndex = if (animationsDisabled) 0 else null,
                frameDuration = 160.milliseconds,
                loop = true,
            )
        } else {
            Spacer(modifier = Modifier.size(size))
        }
    }
}

@Composable
fun YumaEmptyMascot(
    modifier: Modifier = Modifier,
    size: Dp = 136.dp,
    contentDescription: String? = null,
) {
    TrackInlineMascotVisibility()
    val animationsDisabled = LocalAnimationsDisabled.current
    val bitmap = rememberSampledMascotBitmap(
        spriteRes = R.drawable.yuma_empty,
        columns = INLINE_MASCOT_GRID,
        rows = INLINE_MASCOT_GRID,
        targetSize = size,
    )
    val description = contentDescription
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size),
    ) {
        if (bitmap != null) {
            YumaPixelMascotSprite(
                isAnimating = !animationsDisabled,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (description != null) {
                            Modifier.semantics { this.contentDescription = description }
                        } else {
                            Modifier
                        },
                    ),
                spriteRes = R.drawable.yuma_empty,
                preloadedBitmap = bitmap,
                columns = INLINE_MASCOT_GRID,
                rows = INLINE_MASCOT_GRID,
                frameCount = INLINE_MASCOT_FRAME_COUNT,
                frameSequence = listOf(0, 1, 2, 3),
                fixedFrameIndex = if (animationsDisabled) 0 else null,
                frameDurations = listOf(
                    350.milliseconds,
                    700.milliseconds,
                    700.milliseconds,
                    850.milliseconds,
                ),
                loop = true,
            )
        } else {
            Spacer(modifier = Modifier.size(size))
        }
    }
}

@Composable
fun YumaMascotLoadingState(
    modifier: Modifier = Modifier,
    text: String? = null,
    size: Dp = 112.dp,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        YumaLoadingMascot(size = size)
        if (!text.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
