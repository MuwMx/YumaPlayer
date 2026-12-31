/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.audiolab

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import re.muwmix.yuma.R
import re.muwmix.yuma.audiodsp.AudioLabEqPreset
import re.muwmix.yuma.audiodsp.AudioLabEqSettings
import re.muwmix.yuma.audiodsp.EqMode
import re.muwmix.yuma.audiodsp.ParametricEQ
import re.muwmix.yuma.audiodsp.ParametricEQBand
import re.muwmix.yuma.audiodsp.StandardEq15Frequencies
import re.muwmix.yuma.audiodsp.StandardEq31Frequencies
import re.muwmix.yuma.audiodsp.StandardEqFrequencies
import re.muwmix.yuma.ui.component.PreferenceEntry
import re.muwmix.yuma.ui.component.PreferenceGroup
import re.muwmix.yuma.ui.component.YumaElasticSlider
import re.muwmix.yuma.ui.component.YumaGooSwitch
import re.muwmix.yuma.ui.haptics.LocalYumaHaptics
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val EqBandWidth = 44.dp
private val EqBandSpacing = 6.dp
private val EqFaderColumnWidth = 52.dp
private val EqScaleColumnWidth = 26.dp
private val EqGainReadoutHeight = 16.dp
private val EqFaderTrackPad = 12.dp
private val EqFaderHeight = 220.dp
private val EqFaderLabelSpacing = 4.dp
private val EqFreqLabelHeight = 14.dp
private val EqFaderTotalHeight = EqGainReadoutHeight + EqFaderLabelSpacing + EqFaderHeight +
    EqFaderLabelSpacing + EqFreqLabelHeight

private val EqCurveDbLabels = listOf("+12", "+6", "0", "-6", "-12")
private val EqCurveDbValues = listOf(12f, 6f, 0f, -6f, -12f)
private const val EqZeroDetentDb = 0.4f
private const val EqGainMinDb = -12f
private const val EqGainMaxDb = 12f
private const val EqGainSpanDb = 24f

@Composable
internal fun EqBandsCard(
    eq: AudioLabEqSettings,
    onPreampChange: (Float) -> Unit,
    onBandGainChange: (Int, Float) -> Unit,
    onPreampPreview: (Float) -> Unit,
    onBandGainPreview: (Int, Float) -> Unit,
) {
    val frequencies = when (eq.graphicBandCount) {
        15 -> StandardEq15Frequencies
        31 -> StandardEq31Frequencies
        else -> StandardEqFrequencies
    }
    val bandGainsDb = when (eq.graphicBandCount) {
        15 -> eq.graphic15Db
        31 -> eq.graphic31Db
        else -> eq.bandGainsDb
    }
    val scrollState = rememberScrollState()
    val colorScheme = MaterialTheme.colorScheme
    val gridColor = colorScheme.onSurfaceVariant.copy(alpha = 0.12f)
    val zeroLineColor = colorScheme.onSurfaceVariant.copy(alpha = 0.30f)
    val dividerColor = colorScheme.outlineVariant.copy(alpha = 0.45f)
    val canScrollBackward = scrollState.canScrollBackward
    val canScrollForward = scrollState.canScrollForward
    val preampLabel = stringResource(R.string.audio_lab_eq_preamp)

    PreferenceEntry(
        title = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = SettingsDimensions.RowTextSpacing)
                    .height(EqFaderTotalHeight),
                verticalAlignment = Alignment.Top,
            ) {
                EqFaderColumn(
                    value = eq.preampDb.coerceIn(EqGainMinDb, EqGainMaxDb),
                    onPreviewChange = onPreampPreview,
                    onValueChangeFinished = onPreampChange,
                    label = preampLabel,
                    isPreamp = true,
                    width = EqFaderColumnWidth,
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .width(1.dp)
                        .height(EqFaderTotalHeight)
                        .background(dividerColor),
                )
                EqScaleColumn()
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(EqFaderTotalHeight)
                        .clipToBounds()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            val fadePx = 20.dp.toPx()
                            if (canScrollBackward) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color.Black, Color.Transparent),
                                        startX = 0f,
                                        endX = fadePx,
                                    ),
                                    size = Size(fadePx, size.height),
                                    blendMode = BlendMode.DstOut,
                                )
                            }
                            if (canScrollForward) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color.Transparent, Color.Black),
                                        startX = size.width - fadePx,
                                        endX = size.width,
                                    ),
                                    topLeft = Offset(size.width - fadePx, 0f),
                                    size = Size(fadePx, size.height),
                                    blendMode = BlendMode.DstOut,
                                )
                            }
                        },
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val faderTop = EqGainReadoutHeight.toPx() + EqFaderLabelSpacing.toPx()
                        val trackTop = faderTop + EqFaderTrackPad.toPx()
                        val trackBottom = faderTop + EqFaderHeight.toPx() - EqFaderTrackPad.toPx()
                        val usable = (trackBottom - trackTop).coerceAtLeast(1f)
                        EqCurveDbValues.forEach { db ->
                            val norm = ((db - EqGainMinDb) / EqGainSpanDb).coerceIn(0f, 1f)
                            val y = trackBottom - norm * usable
                            drawLine(
                                color = if (db == 0f) zeroLineColor else gridColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = if (db == 0f) 1.2.dp.toPx() else 1.dp.toPx(),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(scrollState)
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(EqBandSpacing),
                    ) {
                        frequencies.forEachIndexed { index, freq ->
                            val gain = bandGainsDb.getOrElse(index) { 0f }
                                .coerceIn(EqGainMinDb, EqGainMaxDb)
                            EqFaderColumn(
                                value = gain,
                                onPreviewChange = { value -> onBandGainPreview(index, value) },
                                onValueChangeFinished = { value -> onBandGainChange(index, value) },
                                label = eqBandFrequencyLabel(freq),
                                isPreamp = false,
                                width = EqBandWidth,
                            )
                        }
                    }
                }
            }
        },
    )
}

private fun eqBandFrequencyLabel(freqHz: Int): String =
    if (freqHz >= 1000) {
        val khz = freqHz / 1000.0
        if (freqHz % 1000 == 0) {
            String.format(Locale.US, "%.0fk", khz)
        } else {
            String.format(Locale.US, "%.1fk", khz)
        }
    } else {
        freqHz.toString()
    }

@Composable
private fun EqScaleColumn(modifier: Modifier = Modifier) {
    val colorScheme = MaterialTheme.colorScheme
    val textMeasurer = rememberTextMeasurer()
    val textStyle = MaterialTheme.typography.labelSmall.copy(
        color = colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
        fontSize = 8.sp,
        lineHeight = 9.sp,
        fontFeatureSettings = "tnum",
        fontWeight = FontWeight.Medium,
    )
    val dbLayouts = remember(textMeasurer, textStyle) {
        EqCurveDbLabels.map { label -> textMeasurer.measure(label, style = textStyle) }
    }
    val unitLayout = remember(textMeasurer, textStyle) {
        textMeasurer.measure("dB", style = textStyle)
    }
    Canvas(
        modifier = modifier
            .width(EqScaleColumnWidth)
            .height(EqFaderTotalHeight),
    ) {
        val faderTop = EqGainReadoutHeight.toPx() + EqFaderLabelSpacing.toPx()
        val trackTop = faderTop + EqFaderTrackPad.toPx()
        val trackBottom = faderTop + EqFaderHeight.toPx() - EqFaderTrackPad.toPx()
        val usable = (trackBottom - trackTop).coerceAtLeast(1f)
        val labelLeft = 2.dp.toPx()
        drawText(
            unitLayout,
            topLeft = Offset(
                labelLeft,
                (EqGainReadoutHeight.toPx() - unitLayout.size.height) / 2f,
            ),
        )
        EqCurveDbValues.forEachIndexed { index, db ->
            val norm = ((db - EqGainMinDb) / EqGainSpanDb).coerceIn(0f, 1f)
            val y = trackBottom - norm * usable
            val layout = dbLayouts[index]
            drawText(
                layout,
                topLeft = Offset(labelLeft, y - layout.size.height / 2f),
            )
            val tickX = size.width - 6.dp.toPx()
            drawLine(
                color = colorScheme.onSurfaceVariant.copy(alpha = if (db == 0f) 0.85f else 0.55f),
                start = Offset(tickX, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx(),
            )
        }
    }
}

@Composable
private fun EqFaderColumn(
    value: Float,
    onPreviewChange: (Float) -> Unit,
    onValueChangeFinished: (Float) -> Unit,
    label: String,
    isPreamp: Boolean,
    modifier: Modifier = Modifier,
    width: Dp = EqBandWidth,
) {
    val haptics = LocalYumaHaptics.current
    val tokens = LocalYumaDesignTokens.current
    val pixelCorners = tokens.pixelCornersEnabled
    val colorScheme = MaterialTheme.colorScheme
    val surfaceColor = LocalYumaSurfaceColor.current
        .takeOrElse { colorScheme.surface }
        .copy(alpha = 1f)
    val positiveColor = colorScheme.primary
    val negativeColor = colorScheme.error
    val trackColor = colorScheme.onSurfaceVariant.copy(alpha = 0.22f)
    val shadowColor = colorScheme.scrim.copy(alpha = 0.35f)

    var dragValue by remember { mutableStateOf<Float?>(null) }
    val displayValue = (dragValue ?: value).coerceIn(EqGainMinDb, EqGainMaxDb)
    val valueText = formatEqGainDb(displayValue)
    val a11yLabel = if (isPreamp) {
        stringResource(R.string.audio_lab_eq_preamp_a11y, valueText)
    } else {
        stringResource(R.string.audio_lab_eq_band_a11y, label, valueText)
    }
    val resetActionLabel = stringResource(R.string.audio_lab_eq_reset_to_zero)

    val currentPreview by rememberUpdatedState(onPreviewChange)
    val currentCommit by rememberUpdatedState(onValueChangeFinished)
    val currentDisplayValue by rememberUpdatedState(displayValue)
    val currentHaptics by rememberUpdatedState(haptics)

    LaunchedEffect(value) {
        if (dragValue != null) dragValue = null
    }

    Column(
        modifier = modifier.width(width),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.height(EqGainReadoutHeight),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                ),
                color = when {
                    displayValue > 0f -> positiveColor
                    displayValue < 0f -> negativeColor
                    else -> colorScheme.onSurfaceVariant
                },
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(EqFaderLabelSpacing))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(EqFaderHeight)
                .pointerInput(Unit) {
                    val trackPadPx = EqFaderTrackPad.toPx()

                    fun snapValue(raw: Float): Float =
                        if (abs(raw) <= EqZeroDetentDb) 0f else raw.coerceIn(EqGainMinDb, EqGainMaxDb)

                    fun valueAtY(y: Float, heightPx: Float): Float {
                        val top = trackPadPx
                        val bottom = (heightPx - trackPadPx).coerceAtLeast(top + 1f)
                        val norm = ((bottom - y) / (bottom - top)).coerceIn(0f, 1f)
                        return EqGainMinDb + norm * EqGainSpanDb
                    }

                    var lastTapUpTime = 0L
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val heightPx = size.height.toFloat()
                        val trackTop = trackPadPx
                        val trackBottom = heightPx - trackPadPx
                        if (trackBottom <= trackTop) {
                            return@awaitEachGesture
                        }

                        val dragStart = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ ->
                            change.consume()
                        }
                        if (dragStart != null) {
                            var prev = currentDisplayValue
                            fun applyValue(y: Float) {
                                val snapped = snapValue(valueAtY(y, heightPx))
                                val crossedZero = (prev > 0f && snapped < 0f) || (prev < 0f && snapped > 0f)
                                val snappedIntoZero = snapped == 0f && prev != 0f
                                if (crossedZero || snappedIntoZero) currentHaptics.segmentTick()
                                prev = snapped
                                dragValue = snapped
                                currentPreview(snapped)
                            }
                            applyValue(dragStart.position.y)
                            verticalDrag(dragStart.id) { change ->
                                change.consume()
                                applyValue(change.position.y)
                            }
                            currentCommit(prev)
                            lastTapUpTime = 0L
                            return@awaitEachGesture
                        }

                        val up = currentEvent.changes.firstOrNull { it.id == down.id }
                        if (up != null && !up.pressed && !up.isConsumed) {
                            up.consume()
                            val upTime = up.uptimeMillis
                            val isDoubleTap = lastTapUpTime != 0L &&
                                upTime - lastTapUpTime in 0..viewConfiguration.doubleTapTimeoutMillis
                            if (isDoubleTap) {
                                dragValue = 0f
                                currentPreview(0f)
                                currentHaptics.confirm()
                                currentCommit(0f)
                                lastTapUpTime = 0L
                            } else {
                                val snapped = snapValue(valueAtY(up.position.y, heightPx))
                                if (snapped == 0f && currentDisplayValue != 0f) {
                                    currentHaptics.segmentTick()
                                }
                                dragValue = snapped
                                currentPreview(snapped)
                                currentCommit(snapped)
                                lastTapUpTime = upTime
                            }
                        }
                    }
                }
                .semantics {
                    contentDescription = a11yLabel
                    stateDescription = valueText
                    progressBarRangeInfo = ProgressBarRangeInfo(displayValue, EqGainMinDb..EqGainMaxDb)
                    setProgress { target ->
                        val snapped = if (abs(target) <= EqZeroDetentDb) {
                            0f
                        } else {
                            target.coerceIn(EqGainMinDb, EqGainMaxDb)
                        }
                        dragValue = snapped
                        currentPreview(snapped)
                        currentCommit(snapped)
                        true
                    }
                    onClick(label = resetActionLabel) {
                        dragValue = 0f
                        currentPreview(0f)
                        currentHaptics.confirm()
                        currentCommit(0f)
                        true
                    }
                },
        ) {
            val cx = size.width * 0.5f
            val trackTop = EqFaderTrackPad.toPx()
            val trackBottom = size.height - EqFaderTrackPad.toPx()
            val usable = (trackBottom - trackTop).coerceAtLeast(1f)
            val midY = (trackTop + trackBottom) * 0.5f
            val norm = ((displayValue - EqGainMinDb) / EqGainSpanDb).coerceIn(0f, 1f)
            val thumbY = trackBottom - norm * usable
            val accent = when {
                displayValue > 0f -> positiveColor
                displayValue < 0f -> negativeColor
                else -> colorScheme.onSurfaceVariant
            }
            val trackWidthPx = 6.dp.toPx()

            if (pixelCorners) {
                val trackLeft = cx - trackWidthPx * 0.5f
                drawRect(
                    color = trackColor,
                    topLeft = Offset(trackLeft, trackTop),
                    size = Size(trackWidthPx, usable),
                )
                if (abs(thumbY - midY) > 0.5f) {
                    val fillTop = minOf(midY, thumbY)
                    drawRect(
                        color = accent,
                        topLeft = Offset(trackLeft, fillTop),
                        size = Size(trackWidthPx, abs(thumbY - midY)),
                    )
                }
                val thumbSize = 18.dp.toPx()
                val thumbLeft = cx - thumbSize * 0.5f
                val thumbTop = thumbY - thumbSize * 0.5f
                if (tokens.hardShadowEnabled) {
                    val shadowOffset = 2.dp.toPx()
                    drawRect(
                        color = shadowColor,
                        topLeft = Offset(thumbLeft + shadowOffset, thumbTop + shadowOffset),
                        size = Size(thumbSize, thumbSize),
                    )
                }
                drawRect(
                    color = surfaceColor,
                    topLeft = Offset(thumbLeft, thumbTop),
                    size = Size(thumbSize, thumbSize),
                )
                val border = 2.dp.toPx()
                drawRect(
                    color = accent,
                    topLeft = Offset(thumbLeft + border, thumbTop + border),
                    size = Size(thumbSize - border * 2f, thumbSize - border * 2f),
                )
            } else {
                drawLine(
                    color = trackColor,
                    start = Offset(cx, trackTop),
                    end = Offset(cx, trackBottom),
                    strokeWidth = trackWidthPx,
                    cap = StrokeCap.Round,
                )
                if (abs(thumbY - midY) > 0.5f) {
                    drawLine(
                        color = accent,
                        start = Offset(cx, midY),
                        end = Offset(cx, thumbY),
                        strokeWidth = trackWidthPx,
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(
                    color = surfaceColor,
                    radius = 10.dp.toPx(),
                    center = Offset(cx, thumbY),
                )
                drawCircle(
                    color = accent,
                    radius = 7.dp.toPx(),
                    center = Offset(cx, thumbY),
                )
            }
        }
        Spacer(Modifier.height(EqFaderLabelSpacing))
        Box(
            modifier = Modifier.height(EqFreqLabelHeight),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                ),
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun ParametricBandsCard(
    bands: List<ParametricEQBand>,
    onBandEnabledChange: (Int, Boolean) -> Unit,
    onBandClick: (Int) -> Unit,
    onAddBand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val canAdd = bands.size < ParametricEQ.MAX_BANDS
    PreferenceGroup(
        modifier = modifier.animateContentSize(SettingsAnimations.resizeSpring()),
    ) {
        if (bands.isEmpty()) {
            item {
                PreferenceEntry(
                    title = { Text(stringResource(R.string.audio_lab_eq_no_bands)) },
                    description = stringResource(R.string.audio_lab_eq_no_bands_hint),
                )
            }
        }
        bands.forEachIndexed { index, band ->
            item {
                val gainColor = when {
                    band.gain > 0.0 -> MaterialTheme.colorScheme.primary
                    band.gain < 0.0 -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val description = buildString {
                    append(band.filterType.name)
                    append(" · Q ")
                    append(formatEqQ(band.q))
                    append(" · ")
                    append(band.channel.name)
                }
                PreferenceEntry(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
                        ) {
                            Text(formatEqFrequency(band.frequency))
                            Text(
                                text = "${formatEqGainDb(band.gain.toFloat())} dB",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = gainColor,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    },
                    description = description,
                    trailingContent = {
                        YumaGooSwitch(
                            checked = band.enabled,
                            onCheckedChange = { enabled -> onBandEnabledChange(index, enabled) },
                        )
                    },
                    onClick = { onBandClick(index) },
                )
            }
        }
        item {
            PreferenceEntry(
                title = { Text(stringResource(R.string.audio_lab_eq_add_band)) },
                description = if (canAdd) null else stringResource(R.string.audio_lab_eq_band_limit_reached),
                icon = { Icon(painterResource(R.drawable.add), null) },
                isEnabled = canAdd,
                onClick = onAddBand,
            )
        }
    }
}

@Composable
internal fun EqSliderEntry(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: (Float) -> String,
    onValueChangeFinished: (Float) -> Unit,
    modifier: Modifier = Modifier,
    detent: Float? = null,
    detentThreshold: Float = 0.4f,
    steps: Int = 0,
) {
    val haptics = LocalYumaHaptics.current
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val currentValue = (dragValue ?: value).coerceIn(range)
    val valueLabel = valueText(currentValue)

    LaunchedEffect(value) {
        val drag = dragValue
        if (drag != null && abs(value - drag) > 0.001f) dragValue = null
    }

    PreferenceEntry(
        modifier = modifier,
        title = { Text(title) },
        trailingContent = {
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.widthIn(min = 64.dp),
            )
        },
        content = {
            YumaElasticSlider(
                value = currentValue,
                valueRange = range,
                steps = steps,
                onValueChange = { raw ->
                    val snapped = if (detent != null && abs(raw - detent) <= detentThreshold) {
                        detent
                    } else {
                        raw.coerceIn(range)
                    }
                    val previous = dragValue ?: value
                    if (detent != null && snapped == detent && previous != detent) {
                        haptics.segmentTick()
                    }
                    dragValue = snapped
                },
                onValueChangeFinished = {
                    val committed = (dragValue ?: value).coerceIn(range)
                    onValueChangeFinished(committed)
                },
            )
        },
    )
}

internal fun formatEqGainDb(value: Float): String {
    val clean = if (abs(value) < 0.05f) 0f else value
    return if (clean == 0f) "0.0" else String.format(Locale.US, "%+.1f", clean)
}

internal fun formatEqDbWithUnit(value: Float): String {
    val clean = if (abs(value) < 0.05f) 0f else value
    return if (clean == 0f) "0.0 dB" else String.format(Locale.US, "%+.1f dB", clean)
}

internal fun formatEqFrequency(frequencyHz: Double): String {
    if (!frequencyHz.isFinite() || frequencyHz <= 0.0) return "0 Hz"
    return if (frequencyHz >= 1000.0) {
        val khz = frequencyHz / 1000.0
        if (abs(khz - khz.roundToInt()) < 0.005f) {
            String.format(Locale.US, "%.0f kHz", khz)
        } else {
            String.format(Locale.US, "%.2f kHz", khz)
        }
    } else {
        "${frequencyHz.roundToInt()} Hz"
    }
}

internal fun formatEqQ(q: Double): String =
    if (!q.isFinite()) "0.00" else String.format(Locale.US, "%.2f", q)

@Composable
internal fun eqPresetLabel(preset: AudioLabEqPreset): String = when (preset.id) {
    "flat" -> stringResource(R.string.audio_lab_preset_flat)
    "bass_boost" -> stringResource(R.string.audio_lab_preset_bass_boost)
    "vocal" -> stringResource(R.string.audio_lab_preset_vocal)
    "treble_boost" -> stringResource(R.string.audio_lab_preset_treble_boost)
    "warm" -> stringResource(R.string.audio_lab_preset_warm)
    "studio" -> stringResource(R.string.audio_lab_preset_studio)
    "club" -> stringResource(R.string.audio_lab_preset_club)
    "acoustic" -> stringResource(R.string.audio_lab_preset_acoustic)
    "rock" -> stringResource(R.string.audio_lab_preset_rock)
    "pop" -> stringResource(R.string.audio_lab_preset_pop)
    "electronic" -> stringResource(R.string.audio_lab_preset_electronic)
    "classical" -> stringResource(R.string.audio_lab_preset_classical)
    "jazz" -> stringResource(R.string.audio_lab_preset_jazz)
    "hip_hop" -> stringResource(R.string.audio_lab_preset_hip_hop)
    "podcast" -> stringResource(R.string.audio_lab_preset_podcast)
    "deep_bass" -> stringResource(R.string.audio_lab_preset_deep_bass)
    else -> preset.name
}

@Composable
internal fun eqPresetSummary(preset: AudioLabEqPreset): String {
    val bandCount = if (preset.mode == EqMode.PARAMETRIC) {
        preset.parametricBands.size
    } else {
        val explicit = preset.graphicBandCount.takeIf { it == 10 || it == 15 || it == 31 }
        val fromGains = preset.gainsDb.size.takeIf { it == 10 || it == 15 || it == 31 }
        explicit ?: fromGains ?: 10
    }
    return when (preset.mode) {
        EqMode.PARAMETRIC ->
            stringResource(R.string.audio_lab_eq_preset_summary_parametric, bandCount)
        EqMode.GRAPHIC ->
            stringResource(R.string.audio_lab_eq_preset_summary_graphic, bandCount)
    }
}