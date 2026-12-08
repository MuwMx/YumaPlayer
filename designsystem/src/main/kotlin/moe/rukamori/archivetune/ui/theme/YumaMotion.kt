/* YumaPlayer (2026) | Original work by MuwMix | GPL-3.0 License */

package moe.rukamori.archivetune.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable

object YumaMotion {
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
}
