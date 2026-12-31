/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioEffectRebindActionTest {

    @Test
    fun sameSessionWithoutForceIsNoOp() {
        assertEquals(
            AudioEffectRebindAction.NoOp,
            resolveAudioEffectRebindAction(oldSessionId = 42, newSessionId = 42, forceReopen = false),
        )
    }

    @Test
    fun sameSessionWithForceIsReopen() {
        assertEquals(
            AudioEffectRebindAction.Reopen,
            resolveAudioEffectRebindAction(oldSessionId = 42, newSessionId = 42, forceReopen = true),
        )
    }

    @Test
    fun nullOldToValidIsCloseAndOpen() {
        assertEquals(
            AudioEffectRebindAction.CloseAndOpen,
            resolveAudioEffectRebindAction(oldSessionId = null, newSessionId = 42, forceReopen = false),
        )
    }

    @Test
    fun oldToNewIsCloseAndOpen() {
        assertEquals(
            AudioEffectRebindAction.CloseAndOpen,
            resolveAudioEffectRebindAction(oldSessionId = 42, newSessionId = 43, forceReopen = false),
        )
    }

    @Test
    fun validOldToInvalidNewIsClose() {
        assertEquals(
            AudioEffectRebindAction.Close,
            resolveAudioEffectRebindAction(oldSessionId = 42, newSessionId = null, forceReopen = false),
        )
        assertEquals(
            AudioEffectRebindAction.Close,
            resolveAudioEffectRebindAction(oldSessionId = 42, newSessionId = 0, forceReopen = false),
        )
        assertEquals(
            AudioEffectRebindAction.Close,
            resolveAudioEffectRebindAction(oldSessionId = 42, newSessionId = -1, forceReopen = false),
        )
    }

    @Test
    fun nullOldToInvalidNewIsNoOp() {
        assertEquals(
            AudioEffectRebindAction.NoOp,
            resolveAudioEffectRebindAction(oldSessionId = null, newSessionId = null, forceReopen = false),
        )
        assertEquals(
            AudioEffectRebindAction.NoOp,
            resolveAudioEffectRebindAction(oldSessionId = null, newSessionId = 0, forceReopen = false),
        )
    }
}
