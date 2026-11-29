/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.player.player_0

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import java.util.Locale
import kotlin.math.abs
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.AudioPassMode
import moe.rukamori.archivetune.playback.audio.AudioSignalPathState
import moe.rukamori.archivetune.playback.audio.pass.AudioPass
import moe.rukamori.archivetune.ui.settings.SettingsDimensions

@Composable
fun AudioSignalPathOverlay(
    visible: Boolean,
    signalPath: AudioSignalPathState,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    hazeState: HazeState? = null,
    blurEnabled: Boolean = false,
    blurRadius: Float = SettingsDimensions.BlurRadiusDefault,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = visible, onBack = onDismiss)

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.52f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(tween(260)) { -it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(200)) { -it } + fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            SignalPathSheetCard(
                signalPath = signalPath,
                accentColor = accentColor,
                hazeState = hazeState,
                blurEnabled = blurEnabled,
                blurRadius = blurRadius,
                onDismiss = onDismiss,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalHazeApi::class)
@Composable
private fun SignalPathSheetCard(
    signalPath: AudioSignalPathState,
    accentColor: Color,
    hazeState: HazeState?,
    blurEnabled: Boolean,
    blurRadius: Float,
    onDismiss: () -> Unit,
) {
    val isBitPerfect = signalPath.output.isBitPerfect
    val resolvedAccent = if (accentColor == Color.Transparent) {
        MaterialTheme.colorScheme.primary
    } else {
        accentColor
    }
    val tintedSurface = remember(resolvedAccent) {
        lerp(Color(0xFF101014), resolvedAccent, 0.14f)
    }
    val isHazeActive = blurEnabled && hazeState != null
    val hazeModifier = if (isHazeActive) {
        val blurStyle = remember(tintedSurface, blurRadius) {
            val tintEffect = HazeColorEffect.tint(tintedSurface.copy(alpha = 0.78f))
            HazeBlurStyle {
                backgroundColor(tintedSurface.copy(alpha = 0.88f))
                colorEffects(listOf(tintEffect))
                fallbackColorEffect(tintEffect)
                blurRadius(blurRadius.dp)
                noiseFactor(SettingsDimensions.HazeNoiseFactor)
            }
        }
        Modifier.hazeBlur(
            input = HazeInput.Sources(hazeState),
            style = blurStyle,
            performanceMode = HazePerformanceMode.Fixed(SettingsDimensions.HazeQualityFraction),
        )
    } else {
        Modifier
    }
    val borderColor = if (isBitPerfect) {
        resolvedAccent.copy(alpha = 0.6f)
    } else {
        Color.White.copy(alpha = 0.12f)
    }
    val cardShape = RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge)
    var cumulativeDrag by remember { mutableFloatStateOf(0f) }

    val flowTransition = rememberInfiniteTransition(label = "SignalFlow")
    val flowProgress by flowTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "SignalFlowProgress",
    )

    Column(
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .clip(cardShape)
            .then(hazeModifier)
            .background(if (isHazeActive) Color.Transparent else tintedSurface)
            .border(
                width = SettingsDimensions.GlassBorderThickness,
                color = borderColor,
                shape = cardShape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .pointerInput(onDismiss) {
                detectVerticalDragGestures(
                    onDragStart = { cumulativeDrag = 0f },
                    onDragEnd = {
                        if (cumulativeDrag < -72f) onDismiss()
                        cumulativeDrag = 0f
                    },
                    onDragCancel = { cumulativeDrag = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        cumulativeDrag += dragAmount
                    },
                )
            }
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.signal_path_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                val badgeBg = if (isBitPerfect) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
                }
                val badgeFg = if (isBitPerfect) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(SettingsDimensions.SegmentedBadgeCornerPercent))
                        .background(badgeBg)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = if (isBitPerfect) {
                            stringResource(R.string.signal_path_bit_perfect)
                        } else {
                            formatOutputModeLabel(signalPath.output.passStatus)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeFg,
                    )
                }

                Spacer(Modifier.width(4.dp))

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.close),
                        contentDescription = stringResource(R.string.signal_path_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        val source = signalPath.source
        val sourcePrimary = buildList {
            if (source.codec.isNotBlank()) add(source.codec)
            if (source.sampleRateHz > 0) add(formatKhz(source.sampleRateHz))
            if (source.bitsPerSample > 0) add("${source.bitsPerSample}-bit")
            else if (source.bitrateBps > 0) add("${source.bitrateBps / 1000} kbps")
        }.joinToString(" · ").ifBlank { stringResource(R.string.signal_path_unknown) }
        val sourceTags = buildList {
            add(
                if (source.isLossless) {
                    stringResource(R.string.signal_path_lossless)
                } else {
                    stringResource(R.string.signal_path_lossy)
                },
            )
            formatChannelCount(source.channels)?.let(::add)
        }

        val decoder = signalPath.decoder
        val decoderPrimary = buildList {
            if (decoder.sampleRateHz > 0) add(formatKhz(decoder.sampleRateHz))
            add(formatPcmLabel(decoder.bitDepth, decoder.isFloat))
        }.joinToString(" · ")
        val decoderTags = listOfNotNull(formatChannelCount(decoder.channels))

        val resampler = signalPath.resampler
        val resamplerPrimary = if (resampler.isActive && resampler.inputSampleRateHz > 0 && resampler.outputSampleRateHz > 0) {
            "${formatKhz(resampler.inputSampleRateHz)} → ${formatKhz(resampler.outputSampleRateHz)}"
        } else {
            stringResource(R.string.signal_path_bypass)
        }
        val resamplerTags = buildList {
            when (resampler.resamplerType) {
                AudioSignalPathState.ResamplerType.SINC -> add(stringResource(R.string.signal_path_resampler_sinc))
                AudioSignalPathState.ResamplerType.ANDROID_MIXER -> add(stringResource(R.string.signal_path_resampler_android))
                AudioSignalPathState.ResamplerType.NONE -> {}
            }
            if (resampler.isActive && resampler.isDithered) {
                add(stringResource(R.string.signal_path_dithered))
            }
            if (resampler.isActive || resampler.isFloatOutput) {
                add(
                    if (resampler.isFloatOutput) {
                        stringResource(R.string.signal_path_float32)
                    } else {
                        stringResource(R.string.signal_path_pcm16)
                    },
                )
            }
        }

        val dsp = signalPath.dsp
        val dspPrimary = if (dsp.activeProcessors.isEmpty()) {
            stringResource(R.string.signal_path_bypass_bit_perfect)
        } else {
            dsp.activeProcessors.map { processorLabel(it) }.joinToString(" · ")
        }

        val output = signalPath.output
        val outputDeviceType = when (output.deviceKind) {
            AudioSignalPathState.OutputDeviceKind.USB_DAC -> stringResource(R.string.signal_path_device_usb)
            AudioSignalPathState.OutputDeviceKind.WIRED -> stringResource(R.string.signal_path_device_wired)
            AudioSignalPathState.OutputDeviceKind.BLUETOOTH -> stringResource(R.string.signal_path_device_bluetooth)
            AudioSignalPathState.OutputDeviceKind.HDMI -> stringResource(R.string.signal_path_device_hdmi)
            AudioSignalPathState.OutputDeviceKind.SPEAKER -> stringResource(R.string.signal_path_device_speaker)
        }
        val outputPrimary = buildList {
            add(output.deviceName.ifBlank { outputDeviceType })
            if (output.sampleRateHz > 0) add(formatKhz(output.sampleRateHz))
            if (output.bitDepth > 0 || output.isFloat) add(formatPcmLabel(output.bitDepth, output.isFloat))
        }.joinToString(" · ")
        val outputTags = buildList {
            if (output.deviceName.isNotBlank()) add(outputDeviceType)
            add(formatOutputModeLabel(output.passStatus))
        }

        SignalStageRow(
            stageTitle = stringResource(R.string.signal_path_stage_source),
            primaryText = sourcePrimary,
            tags = sourceTags,
            highlighted = source.isLossless,
            showConnector = true,
            stageIndex = 0,
            totalStages = 5,
            flowProgress = flowProgress,
            accentColor = resolvedAccent,
        )
        SignalStageRow(
            stageTitle = stringResource(R.string.signal_path_stage_decoder),
            primaryText = decoderPrimary,
            tags = decoderTags,
            highlighted = decoder.isFloat || decoder.bitDepth >= 24,
            showConnector = true,
            stageIndex = 1,
            totalStages = 5,
            flowProgress = flowProgress,
            accentColor = resolvedAccent,
        )
        SignalStageRow(
            stageTitle = stringResource(R.string.signal_path_stage_resampler),
            primaryText = resamplerPrimary,
            tags = resamplerTags,
            highlighted = resampler.resamplerType == AudioSignalPathState.ResamplerType.SINC || !resampler.isActive,
            showConnector = true,
            stageIndex = 2,
            totalStages = 5,
            flowProgress = flowProgress,
            accentColor = resolvedAccent,
        )
        SignalStageRow(
            stageTitle = stringResource(R.string.signal_path_stage_dsp),
            primaryText = dspPrimary,
            tags = emptyList(),
            highlighted = dsp.activeProcessors.isEmpty(),
            showConnector = true,
            stageIndex = 3,
            totalStages = 5,
            flowProgress = flowProgress,
            accentColor = resolvedAccent,
        )
        SignalStageRow(
            stageTitle = stringResource(R.string.signal_path_stage_output),
            primaryText = outputPrimary,
            tags = outputTags,
            highlighted = output.isBitPerfect,
            showConnector = false,
            stageIndex = 4,
            totalStages = 5,
            flowProgress = flowProgress,
            accentColor = resolvedAccent,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SignalStageRow(
    stageTitle: String,
    primaryText: String,
    tags: List<String>,
    highlighted: Boolean,
    showConnector: Boolean,
    stageIndex: Int,
    totalStages: Int,
    flowProgress: Float,
    accentColor: Color,
) {
    val stagePos = stageIndex.toFloat() / (totalStages - 1).coerceAtLeast(1)
    val dotPulse = (1f - abs(flowProgress - stagePos) / 0.2f).coerceIn(0f, 1f)
    val baseDotColor = if (highlighted) {
        accentColor
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    }
    val dotColor = lerp(baseDotColor, accentColor, dotPulse * 0.9f)
    val lineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(18.dp)
                .fillMaxHeight(),
        ) {
            Spacer(Modifier.height(5.dp))
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .graphicsLayer {
                        val scale = 1f + 0.25f * dotPulse
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(CircleShape)
                    .background(dotColor),
            )
            if (showConnector) {
                val segStart = stagePos
                val segEnd = (stageIndex + 1).toFloat() / (totalStages - 1).coerceAtLeast(1)
                Box(
                    modifier = Modifier
                        .width(1.5.dp)
                        .weight(1f)
                        .padding(vertical = 3.dp)
                        .drawBehind {
                            drawRect(color = lineColor)
                            val localT = (flowProgress - segStart) / (segEnd - segStart)
                            if (localT in -0.35f..1.35f) {
                                val centerY = localT * size.height
                                val halfSpan = size.height * 0.45f
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            accentColor.copy(alpha = 0.9f),
                                            Color.Transparent,
                                        ),
                                        startY = centerY - halfSpan,
                                        endY = centerY + halfSpan,
                                    ),
                                )
                            }
                        },
                )
            }
        }

        Spacer(Modifier.width(10.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (showConnector) 10.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = stageTitle.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = primaryText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    tags.forEach { tag ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun formatPcmLabel(bitDepth: Int, isFloat: Boolean): String = when {
    isFloat -> stringResource(R.string.signal_path_float32)
    bitDepth >= 32 -> stringResource(R.string.signal_path_pcm32)
    bitDepth == 24 -> stringResource(R.string.signal_path_pcm24)
    else -> stringResource(R.string.signal_path_pcm16)
}

@Composable
private fun formatOutputModeLabel(status: AudioPass.Status): String = when (status) {
    is AudioPass.Status.Playing -> when (status.mode) {
        AudioPassMode.DIRECT_USB -> stringResource(R.string.signal_path_mode_direct_usb)
        else -> stringResource(R.string.signal_path_mode_exclusive)
    }
    else -> stringResource(R.string.signal_path_mode_mixer)
}

@Composable
private fun formatChannelCount(channels: Int): String? = when {
    channels == 1 -> stringResource(R.string.signal_path_channels_mono)
    channels == 2 -> stringResource(R.string.signal_path_channels_stereo)
    channels > 2 -> stringResource(R.string.signal_path_channels_multi, channels)
    else -> null
}

@Composable
private fun processorLabel(processor: AudioSignalPathState.DspProcessor): String = when (processor) {
    AudioSignalPathState.DspProcessor.CUSTOM_EQ -> stringResource(R.string.signal_path_dsp_eq)
    AudioSignalPathState.DspProcessor.STAGE -> stringResource(R.string.signal_path_dsp_stage)
    AudioSignalPathState.DspProcessor.SPATIAL -> stringResource(R.string.signal_path_dsp_spatial)
    AudioSignalPathState.DspProcessor.REVERB -> stringResource(R.string.signal_path_dsp_reverb)
    AudioSignalPathState.DspProcessor.LOUDNESS -> stringResource(R.string.signal_path_dsp_loudness)
    AudioSignalPathState.DspProcessor.EIGHT_D -> stringResource(R.string.signal_path_dsp_eight_d)
    AudioSignalPathState.DspProcessor.CROSSMIX -> stringResource(R.string.signal_path_dsp_crossmix)
    AudioSignalPathState.DspProcessor.NORMALIZATION -> stringResource(R.string.signal_path_dsp_normalization)
}

private fun formatKhz(sampleRateHz: Int): String {
    val khz = sampleRateHz / 1000.0
    val formatted = if (sampleRateHz % 1000 == 0) {
        (sampleRateHz / 1000).toString()
    } else {
        String.format(Locale.US, "%.1f", khz)
    }
    return "$formatted kHz"
}
