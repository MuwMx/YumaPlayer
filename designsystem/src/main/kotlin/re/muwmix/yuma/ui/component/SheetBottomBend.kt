// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.component

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer

private const val BendTranslationThresholdPx = 1f

private const val SHEET_BEND_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float translationY;
uniform float bendFraction;

half4 main(float2 fragCoord) {
    float bendHeight = min(resolution.y * bendFraction, 220.0);
    if (bendHeight <= 1.0) {
        return content.eval(fragCoord);
    }

    float rawStrength = translationY <= 1.0
        ? 0.0
        : clamp(translationY / (bendHeight * 0.85), 0.0, 1.0);
    float strength = rawStrength * rawStrength * (3.0 - 2.0 * rawStrength);
    float visibleBottom = resolution.y - translationY;
    float zoneStart = visibleBottom - bendHeight;
    if (strength <= 0.001 || fragCoord.y <= zoneStart) {
        return content.eval(fragCoord);
    }
    if (fragCoord.y >= visibleBottom) {
        return half4(0.0);
    }

    float t = clamp((fragCoord.y - zoneStart) / bendHeight, 0.0, 1.0);
    float smoothT = t * t * (3.0 - 2.0 * t);
    float curve = strength * smoothT * t;

    float sampleY = zoneStart + (t + curve * 0.60) * bendHeight;
    if (sampleY >= resolution.y) {
        return half4(0.0);
    }

    float centerX = resolution.x * 0.5;
    float pinch = 1.0 + curve * 0.10;
    float sampleX = centerX + (fragCoord.x - centerX) * pinch;
    if (sampleX < 0.0 || sampleX >= resolution.x) {
        return half4(0.0);
    }

    half4 color = content.eval(float2(sampleX, sampleY));
    float shade = 1.0 - curve * 0.25;
    return half4(color.rgb * shade, color.a);
}
"""

@Composable
fun Modifier.sheetBottomBend(
    translationYPx: () -> Float,
    enabled: Boolean = true,
    bendFraction: Float = 0.15f,
): Modifier {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return this
    }

    val shader = remember { RuntimeShader(SHEET_BEND_AGSL) }
    val clampedBendFraction = bendFraction.coerceIn(0f, 1f)

    return graphicsLayer {
        val currentTranslationY = translationYPx().coerceAtLeast(0f)
        if (currentTranslationY <= BendTranslationThresholdPx || size.width <= 0f || size.height <= 0f) {
            renderEffect = null
            return@graphicsLayer
        }
        shader.setFloatUniform("resolution", size.width, size.height)
        shader.setFloatUniform("translationY", currentTranslationY)
        shader.setFloatUniform("bendFraction", clampedBendFraction)
        renderEffect = RenderEffect
            .createRuntimeShaderEffect(shader, "content")
            .asComposeRenderEffect()
    }
}
