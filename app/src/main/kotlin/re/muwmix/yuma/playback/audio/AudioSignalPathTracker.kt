// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.playback.audio

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import re.muwmix.yuma.audiodsp.AudioLabState
import re.muwmix.yuma.constants.AudioNormalizationKey
import re.muwmix.yuma.db.entities.FormatEntity
import re.muwmix.yuma.db.entities.codecLabel
import re.muwmix.yuma.extensions.collect
import re.muwmix.yuma.playback.audio.pass.AudioPass
import java.util.concurrent.ConcurrentHashMap

internal class AudioSignalPathTracker(
    private val isActivePlayer: (ExoPlayer?) -> Boolean,
    private val audioOutputsProvider: () -> AudioOutputs,
) {
    internal data class StreamProcessingSnapshot(
        val isResampling: Boolean = false,
        val inRate: Int = 0,
        val outRate: Int = 0,
        val dithered: Boolean = false,
    )

    internal data class PlayerStreamTelemetry(
        val sourceFormat: Format? = null,
        val sinkFormat: Format? = null,
        val processing: StreamProcessingSnapshot = StreamProcessingSnapshot(),
    )

    internal inner class DeckStreamInspector : StreamInspector {
        @Volatile
        var owner: ExoPlayer? = null

        @Volatile
        var snapshot = PlayerStreamTelemetry()

        override fun onSourceFormatChanged(format: Format?) {
            snapshot = snapshot.copy(sourceFormat = format)
            if (isActivePlayer(owner)) {
                streamSourceFormatFlow.value = format
            }
        }

        override fun onSinkConfigured(format: Format) {
            snapshot = snapshot.copy(sinkFormat = format)
            if (isActivePlayer(owner)) {
                streamSinkFormatFlow.value = format
            }
        }

        override fun onProcessing(resampler: SincResampler?, dithered: Boolean) {
            val proc = StreamProcessingSnapshot(
                isResampling = resampler != null,
                inRate = resampler?.inRate ?: 0,
                outRate = resampler?.outRate ?: 0,
                dithered = dithered,
            )
            snapshot = snapshot.copy(processing = proc)
            if (isActivePlayer(owner)) {
                streamProcessingFlow.value = proc
            }
        }
    }

    private val streamSourceFormatFlow = MutableStateFlow<Format?>(null)
    private val streamSinkFormatFlow = MutableStateFlow<Format?>(null)
    private val streamProcessingFlow = MutableStateFlow(StreamProcessingSnapshot())
    private val streamInspectorsByPlayer = ConcurrentHashMap<ExoPlayer, DeckStreamInspector>()

    private val _audioSignalPath = MutableStateFlow(AudioSignalPathState())
    val audioSignalPath: StateFlow<AudioSignalPathState> = _audioSignalPath.asStateFlow()

    internal fun createDeckStreamInspector(): DeckStreamInspector = DeckStreamInspector()

    internal fun registerStreamInspector(player: ExoPlayer, inspector: DeckStreamInspector) {
        inspector.owner = player
        streamInspectorsByPlayer[player] = inspector
    }

    internal fun unregisterStreamInspector(player: ExoPlayer) {
        streamInspectorsByPlayer.remove(player)?.owner = null
    }

    internal fun publishStreamTelemetry(player: ExoPlayer) {
        val snapshot = streamInspectorsByPlayer[player]?.snapshot ?: PlayerStreamTelemetry()
        streamSourceFormatFlow.value = snapshot.sourceFormat
        streamSinkFormatFlow.value = snapshot.sinkFormat
        streamProcessingFlow.value = snapshot.processing
    }

    internal fun observe(
        scope: CoroutineScope,
        dataStore: DataStore<Preferences>,
        currentFormat: Flow<FormatEntity?>,
        audioPass: AudioPass,
        audioOutputs: AudioOutputs,
        audioLabStore: AudioLabStore,
        isMixing: Flow<Boolean>,
    ) = observe(
        scope = scope,
        currentFormat = currentFormat,
        audioPassStatus = audioPass.status,
        devices = audioOutputs.devices,
        mixer = audioOutputs.mixer,
        labState = audioLabStore.state,
        bypassed = audioLabStore.bypassed,
        normalizeAudio = dataStore.data.map { it[AudioNormalizationKey] ?: true }.distinctUntilChanged(),
        isMixing = isMixing,
    )

    internal fun observe(
        scope: CoroutineScope,
        currentFormat: Flow<FormatEntity?>,
        audioPassStatus: Flow<AudioPass.Status>,
        devices: Flow<List<AudioOutputs.Device>>,
        mixer: Flow<AudioOutputs.Mixer?>,
        labState: Flow<AudioLabState>,
        bypassed: Flow<Boolean>,
        normalizeAudio: Flow<Boolean>,
        isMixing: Flow<Boolean>,
    ) {
        val streamFlow = combine(
            streamSourceFormatFlow,
            streamSinkFormatFlow,
            streamProcessingFlow,
            currentFormat,
        ) { sourceFmt, sinkFmt, proc, dbFmt ->
            SignalStreamTelemetry(sourceFmt, sinkFmt, proc, dbFmt)
        }
        val routeFlow = combine(
            audioPassStatus,
            devices,
            mixer,
        ) { status, devList, mix ->
            SignalRouteTelemetry(status, devList, mix)
        }
        val dspFlow = combine(
            labState,
            bypassed,
            normalizeAudio,
            isMixing,
        ) { lab, isBypassed, normalize, mixing ->
            SignalDspTelemetry(lab, isBypassed, normalize, mixing)
        }

        combine(streamFlow, routeFlow, dspFlow) { stream, route, dsp ->
            buildAudioSignalPathState(stream, route, dsp)
        }.collect(scope) { state ->
            _audioSignalPath.value = state
        }
    }

    private fun buildAudioSignalPathState(
        stream: SignalStreamTelemetry,
        route: SignalRouteTelemetry,
        dsp: SignalDspTelemetry,
    ): AudioSignalPathState {
        val audioOutputs = audioOutputsProvider()
        val dbFormat = stream.dbFormat
        val sourceFmt = stream.sourceFormat
        val sinkFmt = stream.sinkFormat
        val proc = stream.processing

        val liveMimeType = sourceFmt?.sampleMimeType?.takeIf { it.isNotBlank() }
        val liveCodec = when {
            liveMimeType?.contains("flac", ignoreCase = true) == true -> "FLAC"
            liveMimeType?.contains("alac", ignoreCase = true) == true -> "ALAC"
            liveMimeType?.contains("opus", ignoreCase = true) == true -> "OPUS"
            !sourceFmt?.codecs.isNullOrBlank() -> sourceFmt?.codecs?.substringBefore(".")?.uppercase()
            liveMimeType != null -> liveMimeType.substringAfter("/").uppercase()
            else -> null
        }
        val dbMatchesLive = liveMimeType == null || dbFormat == null ||
            (liveMimeType.contains("flac", ignoreCase = true) == dbFormat.mimeType.contains("flac", ignoreCase = true))
        val matchedDbFormat = if (dbMatchesLive) dbFormat else null

        val codec = liveCodec
            ?: matchedDbFormat?.codecLabel()?.takeIf { it.isNotBlank() }
            ?: ""
        val mimeType = liveMimeType
            ?: matchedDbFormat?.mimeType?.takeIf { it.isNotBlank() }
            ?: ""
        val bitrateBps = matchedDbFormat?.bitrate?.takeIf { it > 0 }
            ?: sourceFmt?.bitrate?.takeIf { it > 0 }
            ?: 0
        val sourceRate = sourceFmt?.sampleRate?.takeIf { it > 0 }
            ?: matchedDbFormat?.sampleRate?.takeIf { it > 0 }
            ?: sinkFmt?.sampleRate?.takeIf { it > 0 }
            ?: 0
        val sourceBits = bitDepthOfPcmEncoding(sourceFmt?.pcmEncoding).takeIf { it > 0 }
            ?: matchedDbFormat?.bitsPerSample?.takeIf { it > 0 }
            ?: 0
        val sourceChannels = sourceFmt?.channelCount?.takeIf { it > 0 }
            ?: sinkFmt?.channelCount?.takeIf { it > 0 }
            ?: 0
        val isLossless = codec in LosslessCodecs ||
            mimeType.contains("flac", ignoreCase = true) ||
            mimeType.contains("alac", ignoreCase = true)

        val sourceStage = AudioSignalPathState.SourceStage(
            codec = codec,
            mimeType = mimeType,
            bitrateBps = bitrateBps,
            sampleRateHz = sourceRate,
            bitsPerSample = sourceBits,
            channels = sourceChannels,
            isLossless = isLossless,
        )

        val decoderRate = sinkFmt?.sampleRate?.takeIf { it > 0 } ?: sourceRate
        val decoderFloat = sinkFmt?.pcmEncoding == C.ENCODING_PCM_FLOAT
        val decoderBits = bitDepthOfPcmEncoding(sinkFmt?.pcmEncoding).takeIf { it > 0 } ?: 16
        val decoderChannels = sinkFmt?.channelCount?.takeIf { it > 0 } ?: sourceChannels
        val decoderStage = AudioSignalPathState.DecoderStage(
            sampleRateHz = decoderRate,
            bitDepth = decoderBits,
            isFloat = decoderFloat,
            channels = decoderChannels,
        )

        val passStatus = route.status
        val mixer = route.mixer
        val resamplerStage = when {
            passStatus is AudioPass.Status.Playing -> AudioSignalPathState.ResamplerStage(
                isActive = false,
                inputSampleRateHz = decoderRate,
                outputSampleRateHz = passStatus.sampleRate,
                resamplerType = AudioSignalPathState.ResamplerType.NONE,
                isDithered = false,
                isFloatOutput = decoderFloat,
            )
            proc.isResampling -> AudioSignalPathState.ResamplerStage(
                isActive = true,
                inputSampleRateHz = proc.inRate,
                outputSampleRateHz = proc.outRate,
                resamplerType = AudioSignalPathState.ResamplerType.SINC,
                isDithered = proc.dithered,
                isFloatOutput = !proc.dithered && (decoderFloat || audioOutputs.floatAllowed),
            )
            else -> {
                val mixerRate = mixer?.sampleRate ?: audioOutputs.fixedOutputRate ?: 0
                val androidResampling = mixerRate > 0 && decoderRate > 0 && mixerRate != decoderRate
                AudioSignalPathState.ResamplerStage(
                    isActive = androidResampling,
                    inputSampleRateHz = decoderRate,
                    outputSampleRateHz = if (mixerRate > 0) mixerRate else decoderRate,
                    resamplerType = if (androidResampling) {
                        AudioSignalPathState.ResamplerType.ANDROID_MIXER
                    } else {
                        AudioSignalPathState.ResamplerType.NONE
                    },
                    isDithered = proc.dithered,
                    isFloatOutput = decoderFloat,
                )
            }
        }

        val activeProcessors = buildList {
            if (!dsp.bypassed) {
                if (dsp.labState.eq.enabled) add(AudioSignalPathState.DspProcessor.CUSTOM_EQ)
                if (dsp.labState.stage.enabled) add(AudioSignalPathState.DspProcessor.STAGE)
                if (dsp.labState.spatial.enabled) add(AudioSignalPathState.DspProcessor.SPATIAL)
                if (dsp.labState.reverb.enabled) add(AudioSignalPathState.DspProcessor.REVERB)
                if (dsp.labState.loudness.enabled) add(AudioSignalPathState.DspProcessor.LOUDNESS)
                if (dsp.labState.eightD.enabled) add(AudioSignalPathState.DspProcessor.EIGHT_D)
            }
            if (dsp.mixing) add(AudioSignalPathState.DspProcessor.CROSSMIX)
            if (dsp.normalizeAudio && !dsp.bypassed && passStatus !is AudioPass.Status.Playing) {
                add(AudioSignalPathState.DspProcessor.NORMALIZATION)
            }
        }
        val dspStage = AudioSignalPathState.DspStage(
            activeProcessors = activeProcessors,
            isBitPerfect = activeProcessors.isEmpty() && passStatus is AudioPass.Status.Playing && passStatus.exact,
        )

        val activeDevice = route.devices.firstOrNull { it.isActive }
        val deviceKind = when (activeDevice?.kind) {
            AudioOutputs.Kind.USB -> AudioSignalPathState.OutputDeviceKind.USB_DAC
            AudioOutputs.Kind.WIRED -> AudioSignalPathState.OutputDeviceKind.WIRED
            AudioOutputs.Kind.BLUETOOTH -> AudioSignalPathState.OutputDeviceKind.BLUETOOTH
            AudioOutputs.Kind.HDMI -> AudioSignalPathState.OutputDeviceKind.HDMI
            AudioOutputs.Kind.PHONE, null -> AudioSignalPathState.OutputDeviceKind.SPEAKER
        }
        val deviceName = when (passStatus) {
            is AudioPass.Status.Playing -> passStatus.device
            else -> activeDevice?.name?.takeIf { it.isNotBlank() } ?: mixer?.deviceName.orEmpty()
        }
        val outputRate = when (passStatus) {
            is AudioPass.Status.Playing -> passStatus.sampleRate
            else -> mixer?.sampleRate ?: resamplerStage.outputSampleRateHz
        }
        val outputBits = when (passStatus) {
            is AudioPass.Status.Playing -> passStatus.bits
            else -> bitDepthOfPcmEncoding(mixer?.encoding).takeIf { it > 0 }
                ?: if (resamplerStage.isFloatOutput) 32 else decoderBits
        }
        val outputFloat = passStatus !is AudioPass.Status.Playing &&
            (mixer?.encoding == C.ENCODING_PCM_FLOAT || resamplerStage.isFloatOutput)
        val outputBitPerfect = (passStatus is AudioPass.Status.Playing && passStatus.exact) ||
            (mixer?.bitPerfect == true)

        val outputStage = AudioSignalPathState.OutputDeviceStage(
            deviceName = deviceName,
            deviceKind = deviceKind,
            passStatus = passStatus,
            sampleRateHz = outputRate,
            bitDepth = outputBits,
            isFloat = outputFloat,
            isBitPerfect = outputBitPerfect,
        )

        return AudioSignalPathState(
            source = sourceStage,
            decoder = decoderStage,
            resampler = resamplerStage,
            dsp = dspStage,
            output = outputStage,
        )
    }

    private fun bitDepthOfPcmEncoding(encoding: Int?): Int = when (encoding) {
        C.ENCODING_PCM_8BIT -> 8
        C.ENCODING_PCM_16BIT -> 16
        C.ENCODING_PCM_24BIT -> 24
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 32
        else -> 0
    }

    private data class SignalStreamTelemetry(
        val sourceFormat: Format?,
        val sinkFormat: Format?,
        val processing: StreamProcessingSnapshot,
        val dbFormat: FormatEntity?,
    )

    private data class SignalRouteTelemetry(
        val status: AudioPass.Status,
        val devices: List<AudioOutputs.Device>,
        val mixer: AudioOutputs.Mixer?,
    )

    private data class SignalDspTelemetry(
        val labState: AudioLabState,
        val bypassed: Boolean,
        val normalizeAudio: Boolean,
        val mixing: Boolean,
    )

    private companion object {
        val LosslessCodecs = setOf("FLAC", "ALAC", "WAV", "PCM", "AIFF")
    }
}
