/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.playback.audio

import re.muwmix.yuma.audiodsp.AudioFxConfigProvider
import re.muwmix.yuma.audiodsp.EightDParams
import re.muwmix.yuma.audiodsp.EqFilterMode
import re.muwmix.yuma.audiodsp.LimiterParams
import re.muwmix.yuma.audiodsp.LoudnessParams
import re.muwmix.yuma.audiodsp.ReverbParams
import re.muwmix.yuma.audiodsp.SpatialParams
import re.muwmix.yuma.audiodsp.StageParams
import re.muwmix.yuma.audiodsp.StereoWidthParams
import re.muwmix.yuma.audiodsp.ToneParams
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioFxService @Inject constructor() : AudioFxConfigProvider {
    @Volatile
    override var reverb: ReverbParams = ReverbParams()

    @Volatile
    override var loudness: LoudnessParams = LoudnessParams()

    @Volatile
    override var spatial: SpatialParams = SpatialParams()

    @Volatile
    override var eightD: EightDParams = EightDParams()

    @Volatile
    override var stage: StageParams = StageParams.Off

    override val stageLevels: FloatArray = FloatArray(6)

    @Volatile
    override var loudnessReductionDb: Float = 0f

    @Volatile
    override var limiter: LimiterParams = LimiterParams()

    @Volatile
    override var limiterReductionDb: Float = 0f

    @Volatile
    override var tone: ToneParams = ToneParams()

    @Volatile
    override var balance: Float = 0f

    @Volatile
    override var stereoWidth: StereoWidthParams = StereoWidthParams()

    @Volatile
    override var eqFilterMode: EqFilterMode = EqFilterMode.RBJ
}
