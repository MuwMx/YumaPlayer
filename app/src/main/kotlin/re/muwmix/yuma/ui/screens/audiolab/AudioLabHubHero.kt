/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.audiolab

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.R
import re.muwmix.yuma.audiodsp.AudioLabState
import re.muwmix.yuma.audiodsp.SpectrumAnalyzer
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaPixelOnColor
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import kotlin.math.pow

private const val SpectrumBandCount = 28
private val HeroSpectrumBands = DoubleArray(SpectrumBandCount) { index ->
    32.0 * (16_000.0 / 32.0).pow(index / (SpectrumBandCount - 1).toDouble())
}

private data class SignalChainNode(
    val id: String,
    @StringRes val labelRes: Int,
    val onClick: () -> Unit,
)

@Composable
fun AudioLabSpectrumHero(
    state: AudioLabState,
    bypassed: Boolean,
    isPlaying: Boolean,
    onToggleBypass: () -> Unit,
    onNavigateEq: () -> Unit,
    onNavigateStage: () -> Unit,
    onNavigateFx: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animationsDisabled = LocalAnimationsDisabled.current
    val primary = MaterialTheme.colorScheme.primary
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val analyzer = remember { SpectrumAnalyzer(bands = HeroSpectrumBands) }
    val frameTick = remember { mutableFloatStateOf(0f) }
    val lastTick = remember { floatArrayOf(-1f) }

    val shouldAnimate = isPlaying && !animationsDisabled
    LaunchedEffect(shouldAnimate) {
        if (!shouldAnimate) {
            frameTick.floatValue = 0f
            lastTick[0] = -1f
            return@LaunchedEffect
        }
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                frameTick.floatValue = (now - startNanos) / 1_000_000_000f
            }
        }
    }

    val activeNodes = remember(state, onNavigateEq, onNavigateStage, onNavigateFx) {
        buildList {
            if (state.eq.enabled) add(SignalChainNode("eq", R.string.audio_lab_eq_title, onNavigateEq))
            if (state.stage.enabled) add(SignalChainNode("stage", R.string.stage_title, onNavigateStage))
            if (state.reverb.enabled) add(SignalChainNode("reverb", R.string.audio_lab_reverb_title, onNavigateFx))
            if (state.eightD.enabled) add(SignalChainNode("eight_d", R.string.audio_lab_eight_d_title, onNavigateFx))
            if (state.loudness.enabled) add(SignalChainNode("loudness", R.string.audio_lab_loudness_title, onNavigateFx))
            if (state.spatial.enabled) add(SignalChainNode("spatial", R.string.audio_lab_spatial_title, onNavigateFx))
        }
    }
    val hasActiveChain = activeNodes.isNotEmpty()

    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val shape = RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(end = shadowPad, bottom = shadowPad)
            .yumaHardShadow(
                shape = shape,
                enabled = tokens.hardShadowEnabled,
                offsetX = 2.dp,
                offsetY = 2.dp,
            )
            .yumaGlassCard(shape = shape)
            .clip(shape)
            .padding(vertical = SettingsDimensions.SegmentedItemPaddingVertical),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsDimensions.SegmentedItemPaddingHorizontal),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val dotColor by animateColorAsState(
                    targetValue = when {
                        bypassed -> MaterialTheme.colorScheme.error
                        hasActiveChain -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    },
                    animationSpec = if (animationsDisabled) snap() else tween(240),
                    label = "dspDotColor",
                )
                Box(
                    modifier = Modifier
                        .size(SettingsDimensions.BadgeSize)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.audio_lab_dsp_engine),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            val bypassShape = RoundedCornerShape(50)
            val bypassBg by animateColorAsState(
                targetValue = if (bypassed) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
                },
                animationSpec = if (animationsDisabled) snap() else tween(200),
                label = "bypassBg",
            )
            val pixelBypassBg = if (bypassed) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            }
            val pixelBypassBorder = lerp(
                pixelBypassBg,
                if (bypassed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                0.45f,
            ).copy(alpha = 1f)
            val bypassFg = if (tokens.pixelCornersEnabled) {
                rememberYumaPixelOnColor(pixelBypassBg)
            } else if (bypassed) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            val bypassModifier = if (tokens.pixelCornersEnabled) {
                Modifier
                    .yumaClickable(onClick = onToggleBypass)
                    .yumaPixelSurface(
                        backgroundColor = pixelBypassBg,
                        borderColor = pixelBypassBorder,
                        borderWidth = tokens.borderWidthDp.dp,
                        cornerRadiusDp = 12f,
                        tokens = tokens,
                    )
            } else {
                Modifier
                    .clip(bypassShape)
                    .yumaClickable(onClick = onToggleBypass)
                    .background(bypassBg)
            }
            Box(
                modifier = bypassModifier
                    .padding(horizontal = SettingsDimensions.SpaceM, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(
                        if (bypassed) R.string.audio_lab_bypass_active else R.string.audio_lab_bypass,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = bypassFg,
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .padding(horizontal = SettingsDimensions.SegmentedItemPaddingHorizontal),
        ) {
            val tick = frameTick.floatValue
            if (shouldAnimate && tick != lastTick[0]) {
                analyzer.update()
                lastTick[0] = tick
            }

            val usableWidth = size.width.coerceAtLeast(1f)
            val maxBarHeight = size.height.coerceAtLeast(1f)
            val slotWidth = usableWidth / SpectrumBandCount
            val barWidth = (slotWidth * 0.56f).coerceAtLeast(2.dp.toPx())
            val corner = CornerRadius(barWidth * 0.5f, barWidth * 0.5f)
            val activeBrush = if (shouldAnimate && !bypassed) {
                Brush.verticalGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.88f),
                        primary.copy(alpha = 0.22f),
                    ),
                    startY = 0f,
                    endY = size.height,
                )
            } else {
                null
            }
            val mutedColor = if (bypassed) {
                onSurfaceVariant.copy(alpha = 0.20f)
            } else {
                primary.copy(alpha = 0.18f)
            }

            val levels = analyzer.levels
            for (i in 0 until SpectrumBandCount) {
                val normalized = if (shouldAnimate && !bypassed) {
                    ((levels[i] + 66f) / 60f).coerceIn(0.06f, 1f)
                } else {
                    0.06f
                }
                val barHeight = (maxBarHeight * normalized).coerceAtLeast(barWidth)
                val x = i * slotWidth + (slotWidth - barWidth) * 0.5f
                val y = size.height - barHeight
                if (activeBrush != null) {
                    drawRoundRect(
                        brush = activeBrush,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barHeight),
                        cornerRadius = corner,
                    )
                } else {
                    drawRoundRect(
                        color = mutedColor,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barHeight),
                        cornerRadius = corner,
                    )
                }
            }
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = SettingsDimensions.SegmentedItemPaddingHorizontal),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (activeNodes.isEmpty()) {
                item(key = "idle") {
                    val idleBg = MaterialTheme.colorScheme.surfaceContainerHighest
                    val idleBorder = lerp(idleBg, MaterialTheme.colorScheme.outline, 0.4f).copy(alpha = 1f)
                    val idleFg = if (tokens.pixelCornersEnabled) {
                        rememberYumaPixelOnColor(idleBg)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val idleModifier = if (tokens.pixelCornersEnabled) {
                        Modifier.yumaPixelSurface(
                            backgroundColor = idleBg,
                            borderColor = idleBorder,
                            borderWidth = tokens.borderWidthDp.dp,
                            cornerRadiusDp = 10f,
                            tokens = tokens,
                        )
                    } else {
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(idleBg.copy(alpha = 0.65f))
                    }
                    Box(
                        modifier = idleModifier
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.audio_lab_chain_idle),
                            style = MaterialTheme.typography.labelSmall,
                            color = idleFg,
                        )
                    }
                }
            } else {
                items(items = activeNodes, key = { it.id }) { node ->
                    val nodePixelBg = if (bypassed) {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    }
                    val nodePixelBorder = lerp(
                        nodePixelBg,
                        if (bypassed) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                        0.45f,
                    ).copy(alpha = 1f)
                    val nodeBg = if (bypassed) {
                        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
                    }
                    val nodeFg = if (tokens.pixelCornersEnabled) {
                        rememberYumaPixelOnColor(nodePixelBg)
                    } else if (bypassed) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                    val nodeModifier = if (tokens.pixelCornersEnabled) {
                        Modifier
                            .yumaClickable(onClick = node.onClick)
                            .yumaPixelSurface(
                                backgroundColor = nodePixelBg,
                                borderColor = nodePixelBorder,
                                borderWidth = tokens.borderWidthDp.dp,
                                cornerRadiusDp = 10f,
                                tokens = tokens,
                            )
                    } else {
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .yumaClickable(onClick = node.onClick)
                            .background(nodeBg)
                    }
                    Box(
                        modifier = nodeModifier
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = stringResource(node.labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = nodeFg,
                        )
                    }
                }
            }
        }
    }
}
