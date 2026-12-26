/* YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License */

package re.muwmix.yuma.ui.component.mascot

import androidx.annotation.DrawableRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import re.muwmix.yuma.designsystem.R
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
    var savedX: Float? = null
    var savedY: Float? = null
    var isRestingOnFloor: Boolean = true

    fun save(x: Float, y: Float, restingOnFloor: Boolean) {
        savedX = x
        savedY = y
        isRestingOnFloor = restingOnFloor
    }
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
