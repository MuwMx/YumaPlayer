/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Adapted from Mochy Music (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.component

import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

internal enum class BlurQuality {
    LOW,
    HIGH,
}

internal object BlurEffectCache {
    private val composeCache = ConcurrentHashMap<Int, RenderEffect>()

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
    ): RenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || radius <= 0.5f) {
            return null
        }

        val effectiveRadius = if (Build.VERSION.SDK_INT <= 34 && !allowLargeRadius) {
            radius.coerceAtMost(54f)
        } else {
            radius
        }

        val quant = when {
            effectiveRadius <= 16f -> 0.5f
            effectiveRadius <= 32f -> 1.0f
            effectiveRadius <= 64f -> 2.0f
            else -> 4.0f
        }
        val step = (effectiveRadius / quant).roundToInt().coerceAtLeast(1)
        val key = (step * 100) + (quant * 10).toInt() + tileMode.ordinal

        return composeCache.getOrPut(key) {
            val r = step * quant
            android.graphics.RenderEffect
                .createBlurEffect(r, r, tileMode)
                .asComposeRenderEffect()
        }
    }

    fun effectiveRadius(radius: Float, allowLargeRadius: Boolean = false): Float =
        if (Build.VERSION.SDK_INT <= 34 && !allowLargeRadius) radius.coerceAtMost(54f) else radius

    fun quantize(radius: Float): Float {
        val quant = when {
            radius <= 16f -> 0.5f
            radius <= 32f -> 1.0f
            radius <= 64f -> 2.0f
            else -> 4.0f
        }
        return (radius / quant).roundToInt().coerceAtLeast(1) * quant
    }
}
