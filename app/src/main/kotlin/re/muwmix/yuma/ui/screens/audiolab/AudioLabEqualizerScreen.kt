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
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import re.muwmix.yuma.R
import re.muwmix.yuma.audiodsp.AudioLabEqPreset
import re.muwmix.yuma.audiodsp.AudioLabEqPresets
import re.muwmix.yuma.audiodsp.AudioLabEqSettings
import re.muwmix.yuma.audiodsp.EqMath
import re.muwmix.yuma.audiodsp.EqMode
import re.muwmix.yuma.audiodsp.FilterType
import re.muwmix.yuma.audiodsp.ParametricEQ
import re.muwmix.yuma.audiodsp.ParametricEQBand
import re.muwmix.yuma.audiodsp.ResponseCurve
import re.muwmix.yuma.audiodsp.StandardEq15Frequencies
import re.muwmix.yuma.audiodsp.StandardEq31Frequencies
import re.muwmix.yuma.audiodsp.StandardEqFrequencies
import re.muwmix.yuma.audiodsp.ToneParams
import re.muwmix.yuma.playback.EqProfilesPayload
import re.muwmix.yuma.playback.toEqProfile
import re.muwmix.yuma.ui.component.TextFieldDialog
import re.muwmix.yuma.ui.component.YumaChip
import re.muwmix.yuma.ui.component.PreferenceGroup
import re.muwmix.yuma.ui.component.SwitchPreference
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.ui.screens.settings.components.YumaSettingsScaffold
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.viewmodels.AudioLabViewModel
import java.util.Locale
import kotlin.math.abs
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
private val ModeBandCounts = listOf(10, 15, 31)
private const val ToneShelfQ = 0.707

private data class CurveDot(
    val frequency: Double,
    val gainDb: Float,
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
    val bypassed by viewModel.bypassed.collectAsStateWithLifecycle()
    val eqPresetLabel = resolveEqPresetLabel(
        presetId = state.eq.presetId,
        customPresets = state.customEqPresets,
        customLabel = stringResource(R.string.custom),
        fallbackLabel = stringResource(R.string.eq_presets),
    )
    val playerConnection = LocalPlayerConnection.current
    val isPlaying = playerConnection?.isPlaying?.collectAsStateWithLifecycle()?.value ?: false

    ListenToAudioTap(active = isPlaying)

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var showSaveProfileDialog by rememberSaveable { mutableStateOf(false) }
    var showPresetsSheet by rememberSaveable { mutableStateOf(false) }
    var editingBandIndex by rememberSaveable { mutableStateOf(-1) }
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
    val autoEqLauncher = rememberAudioLabAutoEqImportLauncher(
        coroutineScope = coroutineScope,
        context = context,
        onImported = viewModel::importAutoEqText,
    )
    val systemEqLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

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
        opaqueHeaderBackdrop = true,
    ) {
        EqResponseCurveCard(
            eq = state.eq,
            tone = state.tone,
            previewState = livePreviewState,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
        )

        Spacer(Modifier.height(SettingsDimensions.SpaceS))

        PreferenceGroup {
            item {
                EqMasterSwitchRow(
                    eqEnabled = state.eq.enabled,
                    anyDspActive = viewModel.isAnyDspActive(state, bypassed),
                    subtitle = when (state.eq.mode) {
                        EqMode.GRAPHIC -> stringResource(
                            R.string.audio_lab_eq_preset_summary_graphic,
                            state.eq.graphicBandCount,
                        )
                        EqMode.PARAMETRIC -> stringResource(
                            R.string.audio_lab_eq_preset_summary_parametric,
                            state.eq.parametricBands.size,
                        )
                    },
                    onToggleEq = viewModel::setEqEnabled,
                )
            }
        }

        Spacer(Modifier.height(SettingsDimensions.SpaceS))

        EqControlChips(
            limiterEnabled = state.limiter.enabled,
            autoPreampEnabled = state.eq.autoPreamp,
            mode = state.eq.mode,
            graphicBandCount = state.eq.graphicBandCount,
            presetLabel = eqPresetLabel,
            onToggleLimiter = {
                viewModel.updateLimiter(state.limiter.copy(enabled = !state.limiter.enabled))
            },
            onToggleAutoPreamp = { viewModel.setEqAutoPreamp(!state.eq.autoPreamp) },
            onModeSelected = viewModel::setEqMode,
            onBandCountSelected = viewModel::setGraphicBandCount,
            onPresetsClick = { showPresetsSheet = true },
            onResetClick = viewModel::resetEq,
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(SettingsAnimations.resizeSpring())
                .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
        )

        Spacer(Modifier.height(SettingsDimensions.SpaceS))

        if (state.eq.mode == EqMode.GRAPHIC) {
            PreferenceGroup(
                modifier = Modifier.animateContentSize(SettingsAnimations.resizeSpring()),
            ) {
                item {
                    EqBandsCard(
                        eq = state.eq,
                        onPreampChange = viewModel::setEqPreamp,
                        onBandGainChange = viewModel::setEqBandGain,
                        onPreampPreview = livePreviewState::previewPreamp,
                        onBandGainPreview = { index, value ->
                            livePreviewState.previewBandGain(index, value, state.eq.activeBandGains)
                        },
                    )
                }
            }
        } else {
            ParametricBandsCard(
                bands = state.eq.parametricBands,
                onBandEnabledChange = { index, enabled ->
                    state.eq.parametricBands.getOrNull(index)?.let { band ->
                        viewModel.updateParametricBand(index, band.copy(enabled = enabled))
                    }
                },
                onBandClick = { index -> editingBandIndex = index },
                onAddBand = {
                    val newIndex = state.eq.parametricBands.size
                    if (viewModel.addParametricBand(ParametricEQBand(frequency = 1000.0, gain = 0.0, q = 1.41))) {
                        editingBandIndex = newIndex
                    }
                },
            )
        }

        Spacer(Modifier.height(SettingsDimensions.SectionSpacing))

        PreferenceGroup(
            title = stringResource(R.string.audio_lab_tone_title),
            modifier = Modifier.animateContentSize(SettingsAnimations.resizeSpring()),
        ) {
            item {
                EqSliderEntry(
                    title = stringResource(R.string.audio_lab_tone_bass),
                    value = state.tone.bassDb,
                    range = -12f..12f,
                    valueText = { formatEqDbWithUnit(it) },
                    onValueChangeFinished = { value ->
                        val clamped = value.coerceIn(-12f, 12f)
                        val updated = state.tone.copy(bassDb = clamped)
                        viewModel.updateTone(updated.copy(enabled = updated.bassDb != 0f || updated.trebleDb != 0f))
                    },
                    detent = 0f,
                    bipolar = true,
                )
            }
            item {
                EqSliderEntry(
                    title = stringResource(R.string.audio_lab_tone_treble),
                    value = state.tone.trebleDb,
                    range = -12f..12f,
                    valueText = { formatEqDbWithUnit(it) },
                    onValueChangeFinished = { value ->
                        val clamped = value.coerceIn(-12f, 12f)
                        val updated = state.tone.copy(trebleDb = clamped)
                        viewModel.updateTone(updated.copy(enabled = updated.bassDb != 0f || updated.trebleDb != 0f))
                    },
                    detent = 0f,
                    bipolar = true,
                )
            }
            item {
                EqSliderEntry(
                    title = stringResource(R.string.eq_output_gain),
                    value = state.eq.outputGainDb,
                    range = -12f..12f,
                    valueText = { formatEqDbWithUnit(it) },
                    onValueChangeFinished = viewModel::setEqOutputGain,
                    detent = 0f,
                    bipolar = true,
                )
            }
        }

        Spacer(Modifier.height(SettingsDimensions.SectionSpacing))

        AudioLabLimiterSection(
            limiter = state.limiter,
            isPlaying = isPlaying,
            reductionDbProvider = { viewModel.limiterReductionDb },
            onUpdate = viewModel::updateLimiter,
        )

        Spacer(Modifier.height(SettingsDimensions.SectionSpacing))

        AudioLabBalanceStereoSection(
            balance = state.balance,
            stereoWidth = state.stereoWidth,
            onBalanceChange = viewModel::setBalance,
            onUpdateStereoWidth = viewModel::updateStereoWidth,
        )

        Spacer(Modifier.height(SettingsDimensions.SectionSpacing))

        AudioLabEngineSection(
            filterMode = state.eq.filterMode,
            onFilterModeChange = viewModel::setEqFilterMode,
            onOpenSystemEqualizer = {
                try {
                    val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                        playerConnection?.localPlayer?.audioSessionId?.let { sessionId ->
                            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                        }
                        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                    }
                    if (intent.resolveActivity(context.packageManager) != null) {
                        systemEqLauncher.launch(intent)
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
        )
    }

    val editingBand = state.eq.parametricBands.getOrNull(editingBandIndex)
    AudioLabParametricBandSheet(
        visible = editingBandIndex >= 0 && editingBand != null,
        band = editingBand,
        onUpdate = { updated ->
            if (editingBandIndex >= 0) {
                viewModel.updateParametricBand(editingBandIndex, updated)
            }
        },
        onDelete = {
            if (editingBandIndex >= 0) {
                viewModel.removeParametricBand(editingBandIndex)
            }
            editingBandIndex = -1
        },
        onDismiss = { editingBandIndex = -1 },
    )

    AudioLabEqPresetsSheet(
        visible = showPresetsSheet,
        activePresetId = state.eq.presetId,
        customPresets = state.customEqPresets,
        onSelectPreset = { preset ->
            viewModel.applyEqPreset(preset)
            viewModel.setEqEnabled(true)
            showPresetsSheet = false
        },
        onSelectCustomPreset = { preset ->
            viewModel.applyCustomEqPreset(preset)
            showPresetsSheet = false
        },
        onDeleteCustomPreset = viewModel::deleteCustomEqPreset,
        onSaveClick = {
            showPresetsSheet = false
            showSaveProfileDialog = true
        },
        onExportClick = {
            val activeName = state.customEqPresets.firstOrNull { it.id == state.eq.presetId }?.name
                ?: AudioLabEqPresets.byId(state.eq.presetId)?.name
                ?: state.eq.presetId.ifBlank { "Custom" }
            val profile = state.eq.toEqProfile(
                id = state.eq.presetId.ifBlank { "custom" },
                name = activeName,
            )
            pendingExportJson = encodeEqProfilesPayload(EqProfilesPayload(listOf(profile)))
            showPresetsSheet = false
            exportLauncher.launch("equalizer-eq.json")
        },
        onImportClick = {
            showPresetsSheet = false
            importLauncher.launch(arrayOf("application/json"))
        },
        onImportAutoEqClick = {
            showPresetsSheet = false
            autoEqLauncher.launch(arrayOf("text/plain", "*/*"))
        },
        onDismiss = { showPresetsSheet = false },
    )
}

private fun resolveEqPresetLabel(
    presetId: String,
    customPresets: List<AudioLabEqPreset>,
    customLabel: String,
    fallbackLabel: String,
): String {
    if (presetId == "custom") return customLabel
    val resolvedName = customPresets.firstOrNull { it.id == presetId }?.name
        ?: AudioLabEqPresets.byId(presetId)?.name
    return resolvedName?.takeIf { it.isNotBlank() } ?: fallbackLabel
}

@Composable
private fun EqMasterSwitchRow(
    eqEnabled: Boolean,
    anyDspActive: Boolean,
    subtitle: String,
    onToggleEq: (Boolean) -> Unit,
) {
    SwitchPreference(
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.BadgeSpacing),
            ) {
                Text(
                    text = stringResource(R.string.audio_lab_eq_enabled),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                StatusBadgePill(
                    label = stringResource(
                        if (anyDspActive) {
                            R.string.audio_lab_eq_status_dsp_active
                        } else {
                            R.string.audio_lab_eq_status_system_active
                        },
                    ),
                    active = anyDspActive,
                )
            }
        },
        description = subtitle,
        checked = eqEnabled,
        onCheckedChange = onToggleEq,
    )
}

@Composable
private fun EqControlChips(
    limiterEnabled: Boolean,
    autoPreampEnabled: Boolean,
    mode: EqMode,
    graphicBandCount: Int,
    presetLabel: String,
    onToggleLimiter: () -> Unit,
    onToggleAutoPreamp: () -> Unit,
    onModeSelected: (EqMode) -> Unit,
    onBandCountSelected: (Int) -> Unit,
    onPresetsClick: () -> Unit,
    onResetClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceXS),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            YumaChip(
                label = stringResource(R.string.audio_lab_eq_pill_limiter),
                selected = limiterEnabled,
                onClick = onToggleLimiter,
                modifier = Modifier.weight(1f),
            )
            YumaChip(
                label = stringResource(R.string.audio_lab_eq_pill_auto_preamp),
                selected = autoPreampEnabled,
                onClick = onToggleAutoPreamp,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            YumaChip(
                label = stringResource(R.string.audio_lab_eq_mode_graphic),
                selected = mode == EqMode.GRAPHIC,
                onClick = { onModeSelected(EqMode.GRAPHIC) },
                modifier = Modifier.weight(1f),
            )
            YumaChip(
                label = stringResource(R.string.audio_lab_eq_mode_parametric),
                selected = mode == EqMode.PARAMETRIC,
                onClick = { onModeSelected(EqMode.PARAMETRIC) },
                modifier = Modifier.weight(1f),
            )
            YumaChip(
                label = presetLabel,
                selected = false,
                onClick = onPresetsClick,
                modifier = Modifier.weight(1f),
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.tune),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (mode == EqMode.GRAPHIC) {
                ModeBandCounts.forEach { count ->
                    YumaChip(
                        label = count.toString(),
                        selected = graphicBandCount == count,
                        onClick = { onBandCountSelected(count) },
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            YumaChip(
                label = stringResource(R.string.reset),
                selected = false,
                onClick = onResetClick,
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.replay),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
            )
        }
    }
}

@Composable
private fun EqResponseCurveCard(
    eq: AudioLabEqSettings,
    tone: ToneParams,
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
    val effectiveBandGainsDb = previewState.bandGainsDb

    val graphicFrequencies = remember(eq.graphicBandCount) {
        when (eq.graphicBandCount) {
            15 -> StandardEq15Frequencies
            31 -> StandardEq31Frequencies
            else -> StandardEqFrequencies
        }
    }
    val eqBands: List<ParametricEQBand> = remember(eq, effectiveBandGainsDb, graphicFrequencies) {
        if (!eq.enabled) {
            emptyList()
        } else {
            when (eq.mode) {
                EqMode.PARAMETRIC -> eq.parametricBands.take(ParametricEQ.MAX_BANDS)
                EqMode.GRAPHIC -> {
                    val gains = effectiveBandGainsDb ?: eq.activeBandGains
                    val q = EqMath.graphicPeakQ(graphicFrequencies.size)
                    graphicFrequencies.mapIndexed { index, freq ->
                        ParametricEQBand(
                            frequency = freq.toDouble(),
                            gain = gains.getOrElse(index) { 0f }.toDouble(),
                            q = q,
                            filterType = FilterType.PK,
                            enabled = true,
                        )
                    }
                }
            }
        }
    }
    val curveBands = remember(eqBands, tone) {
        val bands = ArrayList<ParametricEQBand>(eqBands.size + 2)
        bands.addAll(eqBands)
        if (tone.enabled) {
            if (abs(tone.bassDb) >= 0.04f) {
                bands.add(
                    ParametricEQBand(
                        frequency = tone.bassHz.toDouble(),
                        gain = tone.bassDb.toDouble(),
                        q = ToneShelfQ,
                        filterType = FilterType.LSC,
                        enabled = true,
                    ),
                )
            }
            if (abs(tone.trebleDb) >= 0.04f) {
                bands.add(
                    ParametricEQBand(
                        frequency = tone.trebleHz.toDouble(),
                        gain = tone.trebleDb.toDouble(),
                        q = ToneShelfQ,
                        filterType = FilterType.HSC,
                        enabled = true,
                    ),
                )
            }
        }
        bands
    }
    val autoPreampCutDb = remember(eq, eqBands, effectivePreampDb) {
        if (eq.enabled && eq.autoPreamp) {
            EqMath.computeAutoPreampCutDb(
                bands = eqBands,
                preampDb = effectivePreampDb.toDouble(),
                outputBoostDb = 0.0,
                filterMode = eq.filterMode,
            )
        } else {
            0.0
        }
    }
    val preampOffsetDb = remember(eq.enabled, effectivePreampDb, autoPreampCutDb, eq.outputGainDb) {
        if (eq.enabled) {
            effectivePreampDb.toDouble() - autoPreampCutDb + eq.outputGainDb.toDouble()
        } else {
            0.0
        }
    }
    val curveFrequencies = remember { ResponseCurve.logSpaced(128) }
    val magnitudes = remember(eq, curveBands, preampOffsetDb) {
        EqMath.computeResponseCurve(
            bands = curveBands,
            preampDb = preampOffsetDb,
            points = curveFrequencies.size,
            filterMode = eq.filterMode,
        )
    }
    val curveDots = remember(eq, effectiveBandGainsDb, graphicFrequencies) {
        if (eq.mode == EqMode.PARAMETRIC) {
            eq.parametricBands
                .filter { it.enabled }
                .map { band ->
                    CurveDot(
                        frequency = band.frequency,
                        gainDb = if (eq.enabled) band.gain.toFloat() else 0f,
                    )
                }
        } else {
            val gains = effectiveBandGainsDb ?: eq.activeBandGains
            graphicFrequencies.mapIndexed { index, freq ->
                CurveDot(
                    frequency = freq.toDouble(),
                    gainDb = if (eq.enabled) gains.getOrElse(index) { 0f } else 0f,
                )
            }
        }
    }
    val curveActive = eq.enabled || tone.enabled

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
            .height(148.dp)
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
                    val minLog = ln(ParametricEQ.EDITOR_MIN_FREQUENCY_HZ)
                    val maxLog = ln(ParametricEQ.EDITOR_MAX_FREQUENCY_HZ)
                    val gridLineColor = onSurfaceVariant.copy(alpha = 0.14f)
                    val zeroLineColor = onSurfaceVariant.copy(alpha = 0.32f)
                    val strokeColor = if (curveActive) primary else onSurfaceVariant.copy(alpha = 0.45f)
                    val strokeWidth = 2.4.dp.toPx()
                    val dotRadius = (if (eq.mode == EqMode.GRAPHIC && eq.graphicBandCount == 31) {
                        2.4.dp
                    } else {
                        3.5.dp
                    }).toPx()
                    val dotRing = 1.2.dp.toPx()
                    val gridStroke = 1.dp.toPx()
                    val labelGap = 6.dp.toPx()
                    val freqLabelTopGap = 3.dp.toPx()

                    fun xForFreq(freq: Double): Float {
                        val t = (
                            (ln(
                                freq.coerceIn(
                                    ParametricEQ.EDITOR_MIN_FREQUENCY_HZ,
                                    ParametricEQ.EDITOR_MAX_FREQUENCY_HZ,
                                ),
                            ) - minLog) / (maxLog - minLog)
                            ).toFloat()
                        return plotLeft + t * plotW
                    }

                    fun yForDb(db: Float): Float {
                        val norm = (db / 15f).coerceIn(-1f, 1f)
                        return midY - norm * (plotH * 0.5f)
                    }

                    val linePath = Path().apply {
                        curveFrequencies.forEachIndexed { index, freq ->
                            val x = xForFreq(freq)
                            val db = if (curveActive) magnitudes[index].toFloat() else 0f
                            val y = yForDb(db)
                            if (index == 0) moveTo(x, y) else lineTo(x, y)
                        }
                    }
                    val fillPath = Path().apply {
                        curveFrequencies.forEachIndexed { index, freq ->
                            val x = xForFreq(freq)
                            val db = if (curveActive) magnitudes[index].toFloat() else 0f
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
                    val dotCenters = curveDots.map { dot ->
                        val gain = dot.gainDb.coerceIn(
                            ParametricEQ.EDITOR_MIN_GAIN_DB.toFloat(),
                            ParametricEQ.EDITOR_MAX_GAIN_DB.toFloat(),
                        )
                        Offset(xForFreq(dot.frequency), yForDb(gain))
                    }
                    val preampLineVisible = abs(preampOffsetDb.toFloat()) >= 0.05f
                    val preampLineY = yForDb(preampOffsetDb.toFloat())
                    val preampLineColor = strokeColor.copy(alpha = 0.45f)
                    val preampLineStroke = 1.1.dp.toPx()
                    val preampLineDash = PathEffect.dashPathEffect(
                        floatArrayOf(4.dp.toPx(), 3.dp.toPx()),
                        0f,
                    )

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
                        if (preampLineVisible) {
                            drawLine(
                                color = preampLineColor,
                                start = Offset(plotLeft, preampLineY),
                                end = Offset(plotRight, preampLineY),
                                strokeWidth = preampLineStroke,
                                pathEffect = preampLineDash,
                            )
                        }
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
        if (eq.enabled && eq.autoPreamp && autoPreampCutDb >= 0.05) {
            Text(
                text = stringResource(
                    R.string.audio_lab_eq_auto_preamp_cut,
                    String.format(Locale.US, "%.1f", autoPreampCutDb),
                ),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Medium,
                ),
                color = onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 5.dp, end = 12.dp)
                    .background(
                        color = surface.copy(alpha = 0.86f),
                        shape = RoundedCornerShape(4.dp),
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}