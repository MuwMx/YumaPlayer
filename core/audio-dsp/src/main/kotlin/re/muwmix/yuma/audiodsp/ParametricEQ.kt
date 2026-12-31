/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.audiodsp

enum class EqChannel { STEREO, LEFT, RIGHT }

data class ParametricEQBand(
    val frequency: Double,
    val gain: Double,
    val q: Double = 1.41,
    val filterType: FilterType = FilterType.PK,
    val enabled: Boolean = true,
    val channel: EqChannel = EqChannel.STEREO,
)

data class ParametricEQ(
    val preamp: Double,
    val bands: List<ParametricEQBand>,
    val metadata: Map<String, String> = emptyMap(),
    val outputGain: Double = 0.0,
    val autoPreamp: Boolean = false,
    val filterMode: EqFilterMode = EqFilterMode.RBJ,
) {
    companion object {
        const val MAX_BANDS = 20
        const val EDITOR_MIN_FREQUENCY_HZ = 20.0
        const val EDITOR_MAX_FREQUENCY_HZ = 20_000.0
        const val EDITOR_MIN_GAIN_DB = -12.0
        const val EDITOR_MAX_GAIN_DB = 12.0
        const val EDITOR_MIN_Q = 0.1
        const val EDITOR_MAX_Q = 15.0
    }
}
