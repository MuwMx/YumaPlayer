// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.playback

import re.muwmix.yuma.constants.TransitionMode

internal fun parseTransitionMode(raw: String?): TransitionMode? =
    raw?.let { runCatching { TransitionMode.valueOf(it) }.getOrNull() }

internal fun isOffloadBlockedByTransition(
    transitionMode: TransitionMode?,
    crossfadePrefEnabled: Boolean,
): Boolean =
    when (transitionMode) {
        TransitionMode.CROSSMIX,
        TransitionMode.CROSSFADE,
        TransitionMode.AUTOMIX,
        -> true
        TransitionMode.OFF -> false
        null -> crossfadePrefEnabled
    }
