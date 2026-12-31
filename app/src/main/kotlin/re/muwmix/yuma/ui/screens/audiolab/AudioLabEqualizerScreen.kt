/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3Api::class)

package re.muwmix.yuma.ui.screens.audiolab

import android.content.Intent
import android.media.audiofx.AudioEffect
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import re.muwmix.yuma.R
import re.muwmix.yuma.audiodsp.AudioLabEqSettings
import re.muwmix.yuma.audiodsp.EqMath
import re.muwmix.yuma.audiodsp.ResponseCurve
import re.muwmix.yuma.audiodsp.StandardEqFrequencies
import re.muwmix.yuma.playback.EqProfilesPayload
import re.muwmix.yuma.playback.toEqProfile
import re.muwmix.yuma.ui.component.TextFieldDialog
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.ui.screens.settings.components.YumaSettingsScaffold
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.viewmodels.AudioLabViewModel
import kotlin.math.ln

private val CurveDbLabels = listOf("+12", "+6", "0", "-6", "-12")
private val CurveDbValues = listOf(12f, 6f, 0f, -6f, -12f)
private val CurveFrequencyPoints = listOf(
    31.0 to "31",
    125.0 to "125",
    500.0 to "500",
    2000.0 to "2k",
    8000.0 to "8k",
    16000.0 to "16k",
)

@Stable
internal class EqLivePreviewState {
    var preampDb by mutableStateOf<Float?>(null)
        private set
    var bandGainsDb by mutableStateOf<List<Float>?>(null)
        private set

    fun previewPreamp(value: Float) {
        preampDb = value
    }

    fun previewBandGain(index: Int, value: Float, baseGains: List<Float>) {
        val source = bandGainsDb ?: baseGains
        if (index !in source.indices) return
        bandGainsDb = source.toMutableList().also { it[index] = value }
    }

    fun clear() {
        if (preampDb != null) preampDb = null
        if (bandGainsDb != null) bandGainsDb = null
    }
}

@Composable
fun AudioLabEqualizerScreen(
    navController: NavController,
    viewModel: AudioLabViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playerConnection = LocalPlayerConnection.current
    val isPlaying = playerConnection?.isPlaying?.collectAsStateWithLifecycle()?.value ?: false

    ListenToAudioTap(active = isPlaying)

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var showSaveProfileDialog by rememberSaveable { mutableStateOf(false) }
    var pendingExportJson by rememberSaveable { mutableStateOf<String?>(null) }
    val livePreviewState = remember { EqLivePreviewState() }

    LaunchedEffect(state.eq) {
        livePreviewState.clear()
    }

    val exportLauncher = rememberAudioLabEqExportLauncher(
        pendingJsonProvider = { pendingExportJson },
        onClearPendingJson = { pendingExportJson = null },
        coroutineScope = coroutineScope,
        context = context,
    )
    val importLauncher = rememberAudioLabEqImportLauncher(
        coroutineScope = coroutineScope,
        context = context,
        existingIdsProvider = { state.customEqPresets.map { it.id }.toSet() },
        onImported = { profiles -> viewModel.importEqPresets(profiles) },
    )

    if (showSaveProfileDialog) {
        TextFieldDialog(
            title = { Text(text = stringResource(R.string.eq_save_profile)) },
            placeholder = { Text(text = stringResource(R.string.eq_profile_name)) },
            onDone = { name ->
                viewModel.saveCustomEqPreset(name)
            },
            onDismiss = { showSaveProfileDialog = false },
        )
    }

    YumaSettingsScaffold(
        title = { Text(stringResource(R.string.audio_lab_eq_title)) },
        onBackClick = { navController.navigateUp() },
    ) {
        EqResponseCurveCard(
            eq = state.eq,
            previewState = livePreviewState,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
        )

        Spacer(Modifier.height(SettingsDimensions.SectionSpacing))

        AudioLabEqSection(
            eq = state.eq,
            onEnabledChange = viewModel::setEqEnabled,
            onPresetSelected = viewModel::applyEqPreset,
            onPreampChange = viewModel::setEqPreamp,
            onBandGainChange = viewModel::setEqBandGain,
            onPreampPreview = livePreviewState::previewPreamp,
            onBandGainPreview = { index, value ->
                livePreviewState.previewBandGain(index, value, state.eq.bandGainsDb)
            },
            onReset = viewModel::resetEq,
            customPresets = state.customEqPresets,
            onCustomPresetSelected = viewModel::applyCustomEqPreset,
            onSaveProfileClick = { showSaveProfileDialog = true },
            onExportClick = {
                val activeName = state.customEqPresets.firstOrNull { it.id == state.eq.presetId }?.name
                    ?: state.eq.presetId.ifBlank { "Custom" }
                val profile = state.eq.toEqProfile(id = state.eq.presetId.ifBlank { "custom" }, name = activeName)
                pendingExportJson = encodeEqProfilesPayload(EqProfilesPayload(listOf(profile)))
                exportLauncher.launch("equalizer-eq.json")
            },
            onImportClick = { importLauncher.launch(arrayOf("application/json")) },
        )

        Spacer(Modifier.height(SettingsDimensions.SectionSpacing))

        val activityResultLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

        YumaButton(
            onClick = {
                try {
                    val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                        playerConnection?.localPlayer?.audioSessionId?.let { sessionId ->
                            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                        }
                        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                    }
                    if (intent.resolveActivity(context.packageManager) != null) {
                        activityResultLauncher.launch(intent)
                    } else {
                        Toast.makeText(
                            context,
                            context.getString(R.string.system_equalizer_not_found),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                } catch (_: Exception) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.system_equalizer_not_found),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            variant = YumaButtonVariant.Secondary,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
        ) {
            Text(stringResource(R.string.eq_open_system_equalizer))
        }
    }
}

@Composable
private fun EqResponseCurveCard(
    eq: AudioLabEqSettings,
    previewState: EqLivePreviewState,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.hardShadowEnabled) 3.dp else 0.dp
    val shape = rememberYumaCardShape(
        tokens = tokens,
        radiusOverrideDp = SettingsDimensions.SegmentedCornerLarge.value,
    )
    val primary = MaterialTheme.colorScheme.primary
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val surface = LocalYumaSurfaceColor.current
        .takeOrElse { MaterialTheme.colorScheme.surface }
        .copy(alpha = 1f)
    val textMeasurer = rememberTextMeasurer()

    val effectivePreampDb = previewState.preampDb ?: eq.preampDb
    val effectiveBandGainsDb = previewState.bandGainsDb ?: eq.bandGainsDb

    val curveFrequencies = remember { ResponseCurve.logSpaced(128) }
    val magnitudes = remember(eq, effectivePreampDb, effectiveBandGainsDb) {
        val bands = eq.copy(
            preampDb = effectivePreampDb,
            bandGainsDb = effectiveBandGainsDb,
        ).toParametricEq().bands
        EqMath.computeResponseCurve(
            bands = bands,
            preampDb = effectivePreampDb.toDouble(),
            points = curveFrequencies.size,
            filterMode = eq.filterMode,
        )
    }

    val axisTextStyle = MaterialTheme.typography.labelSmall.copy(
        color = onSurfaceVariant.copy(alpha = 0.72f),
        fontSize = 9.sp,
        lineHeight = 10.sp,
        fontFeatureSettings = "tnum",
        fontWeight = FontWeight.Medium,
    )
    val dbLayouts = remember(textMeasurer, axisTextStyle) {
        CurveDbLabels.map { label -> textMeasurer.measure(label, style = axisTextStyle) }
    }
    val freqLayouts = remember(textMeasurer, axisTextStyle) {
        CurveFrequencyPoints.map { (_, label) -> textMeasurer.measure(label, style = axisTextStyle) }
    }

    Box(
        modifier = modifier
            .padding(end = shadowPad, bottom = shadowPad)
            .height(180.dp)
            .yumaHardShadow(
                shape = shape,
                enabled = tokens.hardShadowEnabled,
                offsetX = 2.dp,
                offsetY = 2.dp,
            )
            .yumaGlassCard(shape = shape)
            .clip(shape),
    ) {
        Spacer(
            modifier = Modifier
                .matchParentSize()
                .drawWithCache {
                    val plotLeft = 34.dp.toPx()
                    val plotRight = size.width - 16.dp.toPx()
                    val plotTop = 12.dp.toPx()
                    val plotBottom = size.height - 20.dp.toPx()
                    val plotW = (plotRight - plotLeft).coerceAtLeast(1f)
                    val plotH = (plotBottom - plotTop).coerceAtLeast(1f)
                    val midY = (plotTop + plotBottom) * 0.5f
                    val minLog = ln(20.0)
                    val maxLog = ln(20_000.0)
                    val gridLineColor = onSurfaceVariant.copy(alpha = 0.14f)
                    val zeroLineColor = onSurfaceVariant.copy(alpha = 0.32f)
                    val strokeColor = if (eq.enabled) primary else onSurfaceVariant.copy(alpha = 0.45f)
                    val strokeWidth = 2.4.dp.toPx()
                    val dotRadius = 3.5.dp.toPx()
                    val dotRing = 1.2.dp.toPx()
                    val gridStroke = 1.dp.toPx()
                    val labelGap = 6.dp.toPx()
                    val freqLabelTopGap = 3.dp.toPx()

                    fun xForFreq(freq: Double): Float {
                        val t = ((ln(freq.coerceIn(20.0, 20_000.0)) - minLog) / (maxLog - minLog)).toFloat()
                        return plotLeft + t * plotW
                    }

                    fun yForDb(db: Float): Float {
                        val norm = (db / 15f).coerceIn(-1f, 1f)
                        return midY - norm * (plotH * 0.5f)
                    }

                    val linePath = Path().apply {
                        curveFrequencies.forEachIndexed { index, freq ->
                            val x = xForFreq(freq)
                            val db = if (eq.enabled) magnitudes[index].toFloat() else 0f
                            val y = yForDb(db)
                            if (index == 0) moveTo(x, y) else lineTo(x, y)
                        }
                    }
                    val fillPath = Path().apply {
                        curveFrequencies.forEachIndexed { index, freq ->
                            val x = xForFreq(freq)
                            val db = if (eq.enabled) magnitudes[index].toFloat() else 0f
                            val y = yForDb(db)
                            if (index == 0) {
                                moveTo(x, midY)
                                lineTo(x, y)
                            } else {
                                lineTo(x, y)
                            }
                        }
                        lineTo(xForFreq(curveFrequencies.last()), midY)
                        close()
                    }
                    val fillBrush = Brush.verticalGradient(
                        colors = listOf(strokeColor.copy(alpha = 0.28f), Color.Transparent),
                        startY = plotTop,
                        endY = plotBottom,
                    )
                    val dotCenters = StandardEqFrequencies.mapIndexed { index, freq ->
                        val gain = if (eq.enabled) {
                            effectiveBandGainsDb.getOrElse(index) { 0f }.coerceIn(-12f, 12f)
                        } else {
                            0f
                        }
                        Offset(xForFreq(freq.toDouble()), yForDb(gain))
                    }

                    onDrawBehind {
                        CurveDbValues.forEachIndexed { index, db ->
                            val y = yForDb(db)
                            drawLine(
                                color = if (db == 0f) zeroLineColor else gridLineColor,
                                start = Offset(plotLeft, y),
                                end = Offset(plotRight, y),
                                strokeWidth = if (db == 0f) 1.2.dp.toPx() else gridStroke,
                            )
                            val layout = dbLayouts[index]
                            drawText(
                                layout,
                                topLeft = Offset(
                                    plotLeft - labelGap - layout.size.width.toFloat(),
                                    y - layout.size.height / 2f,
                                ),
                            )
                        }

                        CurveFrequencyPoints.forEachIndexed { index, (freq, _) ->
                            val x = xForFreq(freq)
                            drawLine(
                                color = gridLineColor,
                                start = Offset(x, plotTop),
                                end = Offset(x, plotBottom),
                                strokeWidth = gridStroke,
                            )
                            val layout = freqLayouts[index]
                            drawText(
                                layout,
                                topLeft = Offset(
                                    x - layout.size.width / 2f,
                                    plotBottom + freqLabelTopGap,
                                ),
                            )
                        }

                        drawPath(path = fillPath, brush = fillBrush)
                        drawPath(
                            path = linePath,
                            color = strokeColor,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )

                        dotCenters.forEach { center ->
                            drawCircle(color = surface, radius = dotRadius + dotRing, center = center)
                            drawCircle(color = strokeColor, radius = dotRadius, center = center)
                        }
                    }
                },
        )
    }
}
