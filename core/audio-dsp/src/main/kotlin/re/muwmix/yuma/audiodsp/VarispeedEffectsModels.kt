/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.audiodsp

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

data class VarispeedEffect(
    val speed: Float = 1.0f,
    val reverb: Float = 0.0f,
) {
    fun sanitized(): VarispeedEffect = VarispeedEffect(
        speed = if (speed.isFinite()) speed.coerceIn(MIN_SPEED, MAX_SPEED) else 1.0f,
        reverb = if (reverb.isFinite()) reverb.coerceIn(MIN_REVERB, MAX_REVERB) else 0.0f,
    )

    val isPlain: Boolean
        get() = abs(speed - 1.0f) < 1e-6f && abs(reverb) < 1e-6f

    companion object {
        const val MIN_SPEED = 0.5f
        const val MAX_SPEED = 1.5f
        const val MIN_REVERB = 0.0f
        const val MAX_REVERB = 1.0f
    }
}

data class VarispeedPreset(
    val id: String,
    val label: String,
    val effect: VarispeedEffect,
)

object VarispeedPresets {
    val Original = VarispeedPreset("original", "Original", VarispeedEffect(1.0f, 0.0f))
    val ReverbOnly = VarispeedPreset("reverb_only", "Reverb only", VarispeedEffect(1.0f, 0.45f))
    val SpedUp = VarispeedPreset("sped_up", "Sped up", VarispeedEffect(1.2f, 0.0f))
    val SpedUpReverb = VarispeedPreset("sped_up_reverb", "Sped up + reverb", VarispeedEffect(1.2f, 0.35f))
    val Slowed = VarispeedPreset("slowed", "Slowed", VarispeedEffect(0.86f, 0.0f))
    val SlowedReverb = VarispeedPreset("slowed_reverb", "Slowed + reverb", VarispeedEffect(0.86f, 0.5f))

    val All: List<VarispeedPreset> = listOf(
        Original,
        ReverbOnly,
        SpedUp,
        SpedUpReverb,
        Slowed,
        SlowedReverb,
    )

    fun matching(effect: VarispeedEffect): VarispeedPreset? {
        val target = effect.sanitized()
        return All.firstOrNull { preset ->
            abs(preset.effect.speed - target.speed) < 1e-4f &&
                abs(preset.effect.reverb - target.reverb) < 1e-4f
        }
    }
}

object VarispeedEffectsState {
    private val lock = Any()
    private val _state = MutableStateFlow(VarispeedEffect())
    private val _scopedMediaId = MutableStateFlow<String?>(null)
    private val _sessionLocked = MutableStateFlow(false)

    @Volatile
    private var globalEffect: VarispeedEffect = VarispeedEffect()

    @Volatile
    private var activeEffect: VarispeedEffect = VarispeedEffect()

    @Volatile
    private var sessionLockedFlag: Boolean = false

    var current: VarispeedEffect
        get() = if (sessionLockedFlag) VarispeedEffect() else activeEffect
        set(value) {
            synchronized(lock) {
                if (sessionLockedFlag) return
                val sanitized = value.sanitized()
                activeEffect = sanitized
                _state.value = sanitized
                if (_scopedMediaId.value == null) {
                    globalEffect = sanitized
                }
            }
        }

    @Volatile
    var outputVolume: Float = 1.0f

    val state: StateFlow<VarispeedEffect> = _state.asStateFlow()

    val scopedMediaId: StateFlow<String?> = _scopedMediaId.asStateFlow()

    val sessionLocked: StateFlow<Boolean> = _sessionLocked.asStateFlow()

    val isSessionLocked: Boolean
        get() = sessionLockedFlag

    val isCurrentTrackOnly: Boolean
        get() = _scopedMediaId.value != null

    fun setSessionLocked(locked: Boolean) {
        synchronized(lock) {
            sessionLockedFlag = locked
            _sessionLocked.value = locked
            _state.value = if (locked) VarispeedEffect() else activeEffect
        }
    }

    fun setEffect(effect: VarispeedEffect) {
        synchronized(lock) {
            if (sessionLockedFlag) return
            current = effect
        }
    }

    fun applyPreset(preset: VarispeedPreset) {
        synchronized(lock) {
            if (sessionLockedFlag) return
            current = preset.effect
        }
    }

    fun setTrackScope(mediaId: String?, enabled: Boolean) {
        synchronized(lock) {
            if (sessionLockedFlag) return
            if (enabled && !mediaId.isNullOrBlank()) {
                _scopedMediaId.value = mediaId
                // Track-only mode must reset to Original on exit even if a preset was active before.
                globalEffect = VarispeedEffect()
            } else {
                _scopedMediaId.value = null
                val sanitized = globalEffect.sanitized()
                activeEffect = sanitized
                _state.value = sanitized
            }
        }
    }

    fun onTrackChanged(mediaId: String?) {
        synchronized(lock) {
            val scoped = _scopedMediaId.value ?: return
            // Unknown media id is not evidence of a track change; keep the active scope.
            if (mediaId != null && mediaId != scoped) {
                _scopedMediaId.value = null
                val sanitized = globalEffect.sanitized()
                activeEffect = sanitized
                _state.value = if (sessionLockedFlag) VarispeedEffect() else sanitized
            }
        }
    }

    fun reset() {
        synchronized(lock) {
            if (sessionLockedFlag) return
            _scopedMediaId.value = null
            val plain = VarispeedEffect()
            globalEffect = plain
            activeEffect = plain
            _state.value = plain
            outputVolume = 1.0f
        }
    }
}
