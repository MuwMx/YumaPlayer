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
    }
}
