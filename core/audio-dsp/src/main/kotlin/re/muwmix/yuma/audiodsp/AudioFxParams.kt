/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.audiodsp

enum class SpatialMode { Crossfeed, Speakers }

data class SpatialParams(
    val enabled: Boolean = false,
    val mode: SpatialMode = SpatialMode.Crossfeed,
    val cutoffHz: Float = 700f,
    val feedDb: Float = 4.5f,
    val speakerAngle: Float = 30f,
    val amount: Float = 1f,
    val surround: Boolean = false,
    val mono: Boolean = false,
)

data class ReverbParams(
    val enabled: Boolean = false,
    val mix: Float = 0.5f,
    val roomSize: Float = 0.55f,
    val damping: Float = 0.45f,
    val wet: Float = 0.6f,
    val dry: Float = 1f,
    val width: Float = 1f,
    val preDelayMs: Float = 12f,
    val lowCutHz: Float = 180f,
)

data class LoudnessParams(
    val enabled: Boolean = false,
    val boostDb: Float = 4f,
    val compression: Float = 0.3f,
    val thresholdDb: Float = -16f,
    val ratio: Float = 3f,
    val attackMs: Float = 8f,
    val releaseMs: Float = 180f,
    val kneeDb: Float = 4f,
    val makeupDb: Float = 0f,
    val sidechainHz: Float = 120f,
)

data class EightDParams(
    val enabled: Boolean = false,
    val rotationSpeedHz: Float = 0.15f,
    val depth: Float = 0.85f,
    val reverbLevel: Float = 0.4f,
)

interface AudioFxConfigProvider {
    val reverb: ReverbParams
    val loudness: LoudnessParams
    val spatial: SpatialParams
    val eightD: EightDParams
    val stage: StageParams
    val stageLevels: FloatArray
    var loudnessReductionDb: Float
    val limiter: LimiterParams get() = LimiterParams()
    var limiterReductionDb: Float
        get() = 0f
        set(_) {}
    val tone: ToneParams get() = ToneParams()
    val balance: Float get() = 0f
    val stereoWidth: StereoWidthParams get() = StereoWidthParams()
    val eqFilterMode: EqFilterMode get() = EqFilterMode.RBJ
}
