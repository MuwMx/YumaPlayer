/* YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License */

package re.muwmix.yuma.ui.component.mascot

import androidx.annotation.DrawableRes
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import re.muwmix.yuma.constants.PixelMascotPosXFractionKey
import re.muwmix.yuma.constants.PixelMascotPosYFractionKey
import re.muwmix.yuma.constants.PixelMascotRestingOnFloorKey
import re.muwmix.yuma.designsystem.R
import re.muwmix.yuma.utils.PreferenceStore
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

object YumaMascotDismissStore {
    private val dismissDuration = 5.minutes
    private val _dismissedUntilMs = MutableStateFlow(0L)
    val dismissedUntilMs: StateFlow<Long> = _dismissedUntilMs.asStateFlow()

    fun dismissForFiveMinutes(nowMs: Long = System.currentTimeMillis()) {
        _dismissedUntilMs.value = nowMs + dismissDuration.inWholeMilliseconds
    }

    fun restoreNow() {
        _dismissedUntilMs.value = 0L
    }

    fun isDismissed(nowMs: Long = System.currentTimeMillis()): Boolean =
        _dismissedUntilMs.value > nowMs
}

object YumaMascotPositionStore {
    private const val MIN_FRACTION = 0f
    private const val MAX_FRACTION = 1f

    var savedXFraction: Float? = null
    var savedYFraction: Float? = null
    var isRestingOnFloor: Boolean = true

    @Volatile
    private var hydrated: Boolean = false

    fun hydrateIfNeeded(): Boolean {
        if (hydrated) return true
        val persistedX = PreferenceStore.get(PixelMascotPosXFractionKey)?.toValidFraction()
        val persistedY = PreferenceStore.get(PixelMascotPosYFractionKey)?.toValidFraction()
        val persistedResting = PreferenceStore.get(PixelMascotRestingOnFloorKey)
        // Wait until DataStore emits at least one persisted key before locking hydration.
        if (persistedX == null && persistedY == null && persistedResting == null) {
            return false
        }
        savedXFraction = persistedX
        savedYFraction = persistedY
        isRestingOnFloor = persistedResting ?: true
        hydrated = true
        return true
    }

    fun hydrateFrom(prefs: Preferences): Boolean {
        if (hydrated) return false
        val persistedX = prefs[PixelMascotPosXFractionKey]?.toValidFraction()
        val persistedY = prefs[PixelMascotPosYFractionKey]?.toValidFraction()
        val persistedResting = prefs[PixelMascotRestingOnFloorKey]
        if (persistedX == null && persistedY == null && persistedResting == null) {
            return false
        }
        savedXFraction = persistedX
        savedYFraction = persistedY
        isRestingOnFloor = persistedResting ?: true
        hydrated = true
        return true
    }

    fun saveNormalized(
        dataStore: DataStore<Preferences>,
        x: Float,
        y: Float,
        minX: Float,
        maxX: Float,
        minY: Float,
        floorY: Float,
        restingOnFloor: Boolean,
    ) {
        val xFraction = normalize(x, minX, maxX)
        val yFraction = if (restingOnFloor) MAX_FRACTION else normalize(y, minY, floorY)
        val nextX = xFraction ?: savedXFraction
        val nextY = yFraction ?: savedYFraction
        savedXFraction = nextX
        savedYFraction = nextY
        isRestingOnFloor = restingOnFloor
        hydrated = true

        PreferenceStore.launchEdit(dataStore) {
            if (nextX != null) {
                this[PixelMascotPosXFractionKey] = nextX
            }
            if (nextY != null) {
                this[PixelMascotPosYFractionKey] = nextY
            }
            this[PixelMascotRestingOnFloorKey] = restingOnFloor
        }
    }

    fun restoreX(minX: Float, maxX: Float): Float {
        val fraction = savedXFraction?.toValidFraction()
        return if (fraction != null && minX.isFinite() && maxX.isFinite() && maxX > 0f && maxX > minX) {
            (minX + (maxX - minX) * fraction).coerceIn(minX, maxX)
        } else {
            maxX
        }
    }

    fun restoreY(minY: Float, floorY: Float, restingOnFloor: Boolean): Float {
        if (restingOnFloor) return floorY
        val fraction = savedYFraction?.toValidFraction()
        return if (fraction != null && minY.isFinite() && floorY.isFinite() && floorY > 0f && floorY > minY) {
            (minY + (floorY - minY) * fraction).coerceIn(minY, floorY)
        } else {
            floorY
        }
    }

    private fun normalize(value: Float, min: Float, max: Float): Float? {
        if (!value.isFinite() || !min.isFinite() || !max.isFinite() || max <= 0f || max <= min) {
            return null
        }
        return ((value - min) / (max - min)).toValidFraction()
    }

    private fun Float.toValidFraction(): Float? =
        if (isFinite()) coerceIn(MIN_FRACTION, MAX_FRACTION) else null
}

enum class YumaMascotActionState {
    DRAG,
    FALLING,
    LANDING,
    MIXING,
    LISTENING,
    PAUSED,
    SLEEP,
    WAKE,
    LIKE,
    DOUBLE_TAP,
}

internal data class YumaMascotSpriteSpec(
    @DrawableRes val spriteRes: Int,
    val columns: Int,
    val rows: Int,
    val frameCount: Int,
    val frameSequence: List<Int>? = null,
    val startFrameIndex: Int = 0,
    val fixedFrameIndex: Int? = null,
    val frameDuration: Duration = 250.milliseconds,
    val holdFrameIndex: Int = -1,
    val holdFrameDuration: Duration = 0.milliseconds,
    val loop: Boolean = true,
)

internal fun YumaMascotActionState.toSpriteSpec(): YumaMascotSpriteSpec = when (this) {
    YumaMascotActionState.DRAG -> YumaMascotSpriteSpec(
        spriteRes = R.drawable.yuma_drag,
        columns = 2,
        rows = 2,
        frameCount = 4,
        frameDuration = 210.milliseconds,
        holdFrameIndex = 3,
        holdFrameDuration = 550.milliseconds,
        loop = true,
    )

    YumaMascotActionState.FALLING -> YumaMascotSpriteSpec(
        spriteRes = R.drawable.yuma_drop,
        columns = 2,
        rows = 2,
        frameCount = 4,
        fixedFrameIndex = 0,
        loop = false,
    )

    YumaMascotActionState.LANDING -> YumaMascotSpriteSpec(
        spriteRes = R.drawable.yuma_drop,
        columns = 2,
        rows = 2,
        frameCount = 4,
        startFrameIndex = 1,
        frameDuration = 180.milliseconds,
        holdFrameIndex = 3,
        holdFrameDuration = 520.milliseconds,
        loop = false,
    )

    YumaMascotActionState.MIXING -> YumaMascotSpriteSpec(
        spriteRes = R.drawable.yuma_dj,
        columns = 3,
        rows = 3,
        frameCount = 9,
        frameDuration = 250.milliseconds,
        holdFrameIndex = 4,
        holdFrameDuration = 550.milliseconds,
        loop = true,
    )

    YumaMascotActionState.LISTENING -> YumaMascotSpriteSpec(
        spriteRes = R.drawable.yuma_listen,
        columns = 3,
        rows = 3,
        frameCount = 8,
        frameDuration = 250.milliseconds,
        holdFrameIndex = -1,
        loop = true,
    )

    YumaMascotActionState.PAUSED -> YumaMascotSpriteSpec(
        spriteRes = R.drawable.yuma_pause,
        columns = 2,
        rows = 2,
        frameCount = 4,
        frameDuration = 320.milliseconds,
        holdFrameIndex = 0,
        holdFrameDuration = 1400.milliseconds,
        loop = true,
    )

    YumaMascotActionState.SLEEP -> YumaMascotSpriteSpec(
        spriteRes = R.drawable.yuma_sleep,
        columns = 2,
        rows = 2,
        frameCount = 4,
        frameSequence = listOf(0, 1, 2),
        frameDuration = 500.milliseconds,
        holdFrameIndex = 2,
        holdFrameDuration = 1200.milliseconds,
        loop = true,
    )

    YumaMascotActionState.WAKE -> YumaMascotSpriteSpec(
        spriteRes = R.drawable.yuma_sleep,
        columns = 2,
        rows = 2,
        frameCount = 4,
        frameSequence = listOf(3),
        frameDuration = 550.milliseconds,
        loop = false,
    )

    YumaMascotActionState.LIKE -> YumaMascotSpriteSpec(
        spriteRes = R.drawable.yuma_like,
        columns = 2,
        rows = 2,
        frameCount = 4,
        frameDuration = 450.milliseconds,
        loop = false,
    )

    YumaMascotActionState.DOUBLE_TAP -> YumaMascotSpriteSpec(
        spriteRes = R.drawable.yuma_tap,
        columns = 2,
        rows = 2,
        frameCount = 4,
        frameDuration = 550.milliseconds,
        loop = false,
    )
}
