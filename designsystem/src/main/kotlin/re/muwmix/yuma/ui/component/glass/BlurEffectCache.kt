/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component.glass

import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

enum class BlurQuality {
    LOW,
    HIGH,
}

/**
 * Quantized [RenderEffect] blur cache.
 *
 * Clamps radii above 54 px on API <= 34 to avoid multi-pass buffer allocations and GPU stalls,
 * quantizes radii into 0.5 / 1 / 2 / 4 px buckets to limit native filter allocations, and
 * returns `null` for radii <= 0.5 px so callers can skip offscreen layers.
 */
object BlurEffectCache {
    private val composeCache = ConcurrentHashMap<Int, RenderEffect>()
    private val nativeCache = ConcurrentHashMap<Int, android.graphics.RenderEffect>()

    val defaultQuality: BlurQuality by lazy { resolveDefaultQuality() }

    private fun resolveDefaultQuality(): BlurQuality {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return BlurQuality.LOW
        if (Build.VERSION.MEDIA_PERFORMANCE_CLASS >= Build.VERSION_CODES.S) return BlurQuality.HIGH
        val soc = Build.SOC_MODEL.uppercase()
        val isFlagshipSoc = soc.startsWith("SM8") ||
            soc.startsWith("MT69") ||
            soc.startsWith("S5E99") ||
            soc.contains("TENSOR")
        return if (isFlagshipSoc) BlurQuality.HIGH else BlurQuality.LOW
    }

    fun get(
        radius: Float,
        tileMode: Shader.TileMode = Shader.TileMode.CLAMP,
        allowLargeRadius: Boolean = false,
        disableBlur: Boolean = false,
    ): RenderEffect? {
        if (disableBlur || Build.VERSION.SDK_INT < Build.VERSION_CODES.S || radius <= 0.5f) {
            return null
        }

        val effectiveRadius = effectiveRadius(radius, allowLargeRadius, disableBlur)
        val quant = quantStep(effectiveRadius)
        val step = (effectiveRadius / quant).roundToInt().coerceAtLeast(1)
        val key = (step * 100) + (quant * 10).toInt() + tileMode.ordinal

        return composeCache.getOrPut(key) {
            val r = step * quant
            android.graphics.RenderEffect
                .createBlurEffect(r, r, tileMode)
                .asComposeRenderEffect()
        }
    }

    /** Coarser quantized blur for animating elements (lyrics, titles, rows) to avoid churning Skia targets. */
    fun element(
        radius: Float,
        tileMode: Shader.TileMode = Shader.TileMode.CLAMP,
        disableBlur: Boolean = false,
    ): RenderEffect? {
        if (disableBlur || radius <= 0.5f) return null
        val snapped = when {
            radius <= 16f -> (radius / 2f).roundToInt().coerceAtLeast(1) * 2f
            radius <= 32f -> (radius / 4f).roundToInt().coerceAtLeast(4) * 4f
            else -> (radius / 6f).roundToInt().coerceAtLeast(6) * 6f
        }
        return get(snapped, tileMode, disableBlur = disableBlur)
    }

    fun effectiveRadius(
        radius: Float,
        allowLargeRadius: Boolean = false,
        disableBlur: Boolean = false,
    ): Float = when {
        disableBlur -> 0f
        Build.VERSION.SDK_INT <= 34 && !allowLargeRadius -> radius.coerceAtMost(54f)
        else -> radius
    }

    fun quantize(radius: Float): Float {
        val quant = quantStep(radius)
        return (radius / quant).roundToInt().coerceAtLeast(1) * quant
    }

    fun getNative(
        radius: Float,
        tileMode: Shader.TileMode = Shader.TileMode.CLAMP,
        allowLargeRadius: Boolean = false,
        disableBlur: Boolean = false,
    ): android.graphics.RenderEffect? {
        if (disableBlur || Build.VERSION.SDK_INT < Build.VERSION_CODES.S || radius <= 0.5f) {
            return null
        }

        val effectiveRadius = effectiveRadius(radius, allowLargeRadius, disableBlur)
        val quant = quantStep(effectiveRadius)
        val step = (effectiveRadius / quant).roundToInt().coerceAtLeast(1)
        val key = (step * 100) + (quant * 10).toInt() + tileMode.ordinal

        return nativeCache.getOrPut(key) {
            val r = step * quant
            android.graphics.RenderEffect.createBlurEffect(r, r, tileMode)
        }
    }

    fun clear() {
        composeCache.clear()
        nativeCache.clear()
    }

    private fun quantStep(radius: Float): Float = when {
        radius <= 16f -> 0.5f
        radius <= 32f -> 1.0f
        radius <= 64f -> 2.0f
        else -> 4.0f
    }
}
