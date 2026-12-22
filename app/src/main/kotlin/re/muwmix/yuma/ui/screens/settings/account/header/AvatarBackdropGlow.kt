/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.settings.account.header

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import kotlinx.coroutines.delay
import org.intellij.lang.annotations.Language
import kotlin.math.exp

@Language("AGSL")
private const val AVATAR_WARP_SHADER = """
uniform float2 resolution;
uniform float time;
layout(color) uniform half4 baseColor;
uniform float hasAvatar;
uniform shader avatarTex;

uniform float2 glowCenter;
uniform float2 glowSize;
uniform float glowFalloff;
uniform float opacity;
uniform float2 fadeRange;
uniform float3 noiseParams;
uniform float warpAmount;
uniform float loopDistance;
uniform float avatarSampleScale;

vec3 mod289(vec3 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
vec2 mod289(vec2 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
vec3 permute(vec3 x) { return mod289(((x * 34.0) + 1.0) * x); }

float snoise(vec2 v) {
    const vec4 C = vec4(
        0.211324865405187,
        0.366025403784439,
        -0.577350269189626,
        0.024390243902439
    );

    vec2 i = floor(v + dot(v, C.yy));
    vec2 x0 = v - i + dot(i, C.xx);
    vec2 i1 = (x0.x > x0.y) ? vec2(1.0, 0.0) : vec2(0.0, 1.0);

    vec4 x12 = x0.xyxy + C.xxzz;
    x12.xy -= i1;
    i = mod289(i);

    vec3 p = permute(
        permute(i.y + vec3(0.0, i1.y, 1.0))
        + i.x + vec3(0.0, i1.x, 1.0)
    );

    vec3 m = max(
        0.5 - vec3(
            dot(x0, x0),
            dot(x12.xy, x12.xy),
            dot(x12.zw, x12.zw)
        ),
        0.0
    );

    m = m * m;
    m = m * m;

    vec3 x = 2.0 * fract(p * C.www) - 1.0;
    vec3 h = abs(x) - 0.5;
    vec3 ox = floor(x + 0.5);
    vec3 a0 = x - ox;

    m *= 1.79284291400159 - 0.85373472095314 * (a0 * a0 + h * h);

    vec3 g;
    g.x = a0.x * x0.x + h.x * x0.y;
    g.yz = a0.yz * x12.xz + h.yz * x12.yw;

    return 130.0 * dot(m, g);
}

vec2 warpedNoise(vec2 uv, float t) {
    float scale = noiseParams.x;
    float detail = noiseParams.y;
    float warp = noiseParams.z;

    float phase = fract(t / loopDistance);
    float blend = phase * phase * (3.0 - 2.0 * phase);

    float offsetA = -phase * loopDistance;
    float offsetB = (1.0 - phase) * loopDistance;

    vec2 qA = vec2(
        snoise(uv * scale + vec2(0.0, offsetA)),
        snoise(uv * scale + vec2(5.2, 1.3 + offsetA))
    );
    vec2 qB = vec2(
        snoise(uv * scale + vec2(0.0, offsetB)),
        snoise(uv * scale + vec2(5.2, 1.3 + offsetB))
    );

    vec2 rA = vec2(
        snoise(uv * detail + warp * qA + vec2(1.7, 9.2 + offsetA * 0.7)),
        snoise(uv * detail + warp * qA + vec2(8.3, 2.8 + offsetA * 0.6))
    );
    vec2 rB = vec2(
        snoise(uv * detail + warp * qB + vec2(1.7, 9.2 + offsetB * 0.7)),
        snoise(uv * detail + warp * qB + vec2(8.3, 2.8 + offsetB * 0.6))
    );

    return mix(rA, rB, blend);
}

half4 main(float2 fragCoord) {
    vec2 uv = fragCoord / resolution;
    if (uv.y >= fadeRange.y) return half4(0.0);

    vec2 warp = warpedNoise(uv, time);
    vec2 domeUv = (uv - glowCenter) + warp * warpAmount;

    float d = length(domeUv * glowSize);
    float edge = exp(-glowFalloff * d * d) * opacity;
    float bottomFade = 1.0 - smoothstep(fadeRange.x, fadeRange.y, uv.y);

    // R2 sequence avoids sin() banding artifacts in dark gradients.
    float dither = (fract(dot(fragCoord, vec2(0.7548776662, 0.5698402909))) - 0.5) / 255.0;
    float rawAlpha = edge * bottomFade;
    float alpha = clamp(rawAlpha + (rawAlpha > 0.01 ? dither : 0.0), 0.0, 1.0);
    if (alpha <= 0.0) return half4(0.0);

    half3 color;
    if (hasAvatar > 0.5) {
        vec2 sampleUv = clamp((domeUv * avatarSampleScale) + 0.5, 0.0, 1.0);
        color = avatarTex.eval(sampleUv * resolution).rgb + dither;
    } else {
        color = baseColor.rgb;
    }

    return half4(color * alpha, alpha);
}
"""

@Composable
fun AvatarBackdropGlow(
    accentColor: Color,
    avatarBitmap: Bitmap? = null,
    modifier: Modifier = Modifier,
    isPaused: Boolean = false,
    config: AvatarBackdropConfig = AvatarBackdropConfig.Default,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AgslBackdropGlow(
            accentColor = accentColor,
            avatarBitmap = avatarBitmap,
            isPaused = isPaused,
            config = config,
            modifier = modifier,
        )
    } else {
        FallbackBackdropGlow(
            accentColor = accentColor,
            config = config,
            modifier = modifier,
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslBackdropGlow(
    accentColor: Color,
    avatarBitmap: Bitmap?,
    isPaused: Boolean,
    config: AvatarBackdropConfig,
    modifier: Modifier = Modifier,
) {
    var currentTime by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPaused, config.loopDurationMs, config.loopDistance, config.frameIntervalMs) {
        if (isPaused || config.loopDurationMs <= 0f || config.loopDistance <= 0f) return@LaunchedEffect
        val speed = config.loopDistance / config.loopDurationMs
        var lastMs = SystemClock.uptimeMillis()
        while (true) {
            delay(config.frameIntervalMs)
            val nowMs = SystemClock.uptimeMillis()
            val delta = (nowMs - lastMs).coerceAtLeast(0L)
            lastMs = nowMs
            currentTime = (currentTime + delta * speed) % config.loopDistance
        }
    }

    val shader = remember { RuntimeShader(AVATAR_WARP_SHADER) }
    val shaderBrush = remember(shader) { ShaderBrush(shader) }
    val matrix = remember { Matrix() }
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bitmapShader = remember(avatarBitmap) {
        avatarBitmap?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    }

    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(config.height + statusBarHeight)
            .drawWithCache {
                shader.setFloatUniform("resolution", size.width, size.height)
                shader.setFloatUniform("glowCenter", config.glowCenterX, config.glowCenterY)
                shader.setFloatUniform("glowSize", config.glowWidth, config.glowHeight)
                shader.setFloatUniform("glowFalloff", config.glowFalloff)
                shader.setFloatUniform("opacity", config.opacity)
                shader.setFloatUniform("fadeRange", config.fadeStart, config.fadeEnd)
                shader.setFloatUniform(
                    "noiseParams",
                    config.noiseScale,
                    config.noiseDetail,
                    config.noiseWarp,
                )
                shader.setFloatUniform("warpAmount", config.warpAmount)
                shader.setFloatUniform("loopDistance", config.loopDistance)
                shader.setFloatUniform("avatarSampleScale", config.avatarSampleScale)
                shader.setColorUniform(
                    "baseColor",
                    android.graphics.Color.valueOf(
                        accentColor.red,
                        accentColor.green,
                        accentColor.blue,
                        1.0f,
                    ),
                )

                if (bitmapShader != null && avatarBitmap != null) {
                    matrix.setScale(
                        size.width / avatarBitmap.width.toFloat(),
                        size.height / avatarBitmap.height.toFloat(),
                    )
                    bitmapShader.setLocalMatrix(matrix)
                    shader.setFloatUniform("hasAvatar", 1.0f)
                    shader.setInputShader("avatarTex", bitmapShader)
                } else {
                    shader.setFloatUniform("hasAvatar", 0.0f)
                }

                onDrawBehind {
                    shader.setFloatUniform("time", currentTime)
                    drawRect(brush = shaderBrush)
                }
            },
    )
}

@Composable
private fun FallbackBackdropGlow(
    accentColor: Color,
    config: AvatarBackdropConfig,
    modifier: Modifier = Modifier,
) {
    val colorStops = remember(accentColor, config) {
        val steps = config.fallbackStops.coerceAtLeast(2)
        val last = steps - 1
        Array(steps) { i ->
            val l = i / last.toFloat()
            val alpha =
                if (i == last) 0f
                else exp((-config.fallbackFalloff * l * l).toDouble()).toFloat() * config.fallbackMaxAlpha
            l to accentColor.copy(alpha = alpha)
        }
    }

    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(config.height)
            .drawWithCache {
                val brush = Brush.radialGradient(
                    colorStops = colorStops,
                    center = Offset(size.width * 0.5f, size.height * config.fallbackCenterYRatio),
                    radius = size.width * config.fallbackRadiusRatio,
                )
                onDrawBehind {
                    drawRect(brush = brush)
                }
            },
    )
}