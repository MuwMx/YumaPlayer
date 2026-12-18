/* YumaPlayer (2026) | Original work by MuwMix | GPL-3.0 License */

package re.muwmix.yuma.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import re.muwmix.yuma.LocalAnimationsDisabled

object YumaMotion {
    const val SpatialSnappyDamping = 0.62f
    const val SpatialSnappyStiffness = 700f

    const val SpatialStandardDamping = 0.78f
    const val SpatialStandardStiffness = 380f

    const val SpatialGentleDamping = 0.88f
    const val SpatialGentleStiffness = 260f

    const val EffectsShortMs = 120
    const val EffectsMediumMs = 180

    private const val SNAPPY_DAMPING = 0.65f
    private const val SNAPPY_STIFFNESS = 420f

    private const val GOO_DAMPING = 0.52f
    private const val GOO_STIFFNESS = 220f

    private const val LIQUID_TAB_DAMPING = 0.72f
    private const val LIQUID_TAB_STIFFNESS = 340f

    private const val MORPH_DAMPING = 0.76f
    private const val MORPH_STIFFNESS = 260f

    private const val NAV_BAR_DAMPING = 0.80f
    private const val NAV_BAR_STIFFNESS = 320f

    val SnappySpring: SpringSpec<Float> = spring(
        dampingRatio = SNAPPY_DAMPING,
        stiffness = SNAPPY_STIFFNESS,
    )

    val GooSpring: SpringSpec<Float> = spring(
        dampingRatio = GOO_DAMPING,
        stiffness = GOO_STIFFNESS,
    )

    val LiquidTabSpring: SpringSpec<Float> = spring(
        dampingRatio = LIQUID_TAB_DAMPING,
        stiffness = LIQUID_TAB_STIFFNESS,
    )

    val MorphSpring: SpringSpec<Float> = spring(
        dampingRatio = MORPH_DAMPING,
        stiffness = MORPH_STIFFNESS,
    )

    val NavBarSpring: SpringSpec<Float> = spring(
        dampingRatio = NAV_BAR_DAMPING,
        stiffness = NAV_BAR_STIFFNESS,
    )

    @Composable
    fun <T> snappySpec(): FiniteAnimationSpec<T> =
        if (LocalDisableAnimations.current) snap() else spring(SNAPPY_DAMPING, SNAPPY_STIFFNESS)

    @Composable
    fun <T> gooSpec(): FiniteAnimationSpec<T> =
        if (LocalDisableAnimations.current) snap() else spring(GOO_DAMPING, GOO_STIFFNESS)

    @Composable
    fun <T> liquidTabSpec(): FiniteAnimationSpec<T> =
        if (LocalDisableAnimations.current) snap() else spring(LIQUID_TAB_DAMPING, LIQUID_TAB_STIFFNESS)

    @Composable
    fun <T> morphSpec(): FiniteAnimationSpec<T> =
        if (LocalDisableAnimations.current) snap() else spring(MORPH_DAMPING, MORPH_STIFFNESS)

    @Composable
    fun <T> navBarSpec(): FiniteAnimationSpec<T> =
        if (LocalDisableAnimations.current) snap() else spring(NAV_BAR_DAMPING, NAV_BAR_STIFFNESS)

    fun <T> spatialSnappy(): SpringSpec<T> = spring(
        dampingRatio = SpatialSnappyDamping,
        stiffness = SpatialSnappyStiffness,
    )

    fun <T> spatialStandard(): SpringSpec<T> = spring(
        dampingRatio = SpatialStandardDamping,
        stiffness = SpatialStandardStiffness,
    )

    fun <T> spatialGentle(): SpringSpec<T> = spring(
        dampingRatio = SpatialGentleDamping,
        stiffness = SpatialGentleStiffness,
    )

    @Composable
    fun <T> spatialSnappySpec(): FiniteAnimationSpec<T> =
        if (LocalAnimationsDisabled.current) snap() else spatialSnappy()

    @Composable
    fun <T> spatialStandardSpec(): FiniteAnimationSpec<T> =
        if (LocalAnimationsDisabled.current) snap() else spatialStandard()

    @Composable
    fun <T> spatialGentleSpec(): FiniteAnimationSpec<T> =
        if (LocalAnimationsDisabled.current) snap() else spatialGentle()

    @Composable
    fun <T> effectsShortSpec(): FiniteAnimationSpec<T> =
        if (LocalAnimationsDisabled.current) snap() else tween(durationMillis = EffectsShortMs)

    @Composable
    fun <T> effectsMediumSpec(): FiniteAnimationSpec<T> =
        if (LocalAnimationsDisabled.current) snap() else tween(durationMillis = EffectsMediumMs)
}
