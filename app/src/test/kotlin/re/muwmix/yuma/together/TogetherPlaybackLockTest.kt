/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.together

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.serialization.encodeToString

class TogetherPlaybackLockTest {

    @Test
    fun roomSettingsJsonDefaultsLockPlaybackSpeedToTrueWhenMissing() {
        val decoded = TogetherJson.json.decodeFromString(TogetherRoomSettings.serializer(), "{}")

        assertTrue(decoded.lockPlaybackSpeed)
    }

    @Test
    fun roomSettingsJsonIgnoresUnknownKeys() {
        val json = """{"allowGuestsToControlPlayback":true,"unknownField":"value"}"""

        val decoded = TogetherJson.json.decodeFromString(TogetherRoomSettings.serializer(), json)

        assertTrue(decoded.allowGuestsToControlPlayback)
        assertTrue(decoded.lockPlaybackSpeed)
    }

    @Test
    fun roomSettingsJsonRoundTripsLockPlaybackSpeed() {
        val locked = TogetherRoomSettings(lockPlaybackSpeed = true)
        val unlocked = TogetherRoomSettings(lockPlaybackSpeed = false)

        val decodedLocked =
            TogetherJson.json.decodeFromString(
                TogetherRoomSettings.serializer(),
                TogetherJson.json.encodeToString(locked),
            )
        val decodedUnlocked =
            TogetherJson.json.decodeFromString(
                TogetherRoomSettings.serializer(),
                TogetherJson.json.encodeToString(unlocked),
            )

        assertEquals(locked, decodedLocked)
        assertTrue(decodedLocked.lockPlaybackSpeed)
        assertEquals(unlocked, decodedUnlocked)
        assertFalse(decodedUnlocked.lockPlaybackSpeed)
    }

    @Test
    fun idleSessionIsUnlocked() {
        assertEquals(
            TogetherPlaybackSpeedLockState.Unlocked,
            resolveTogetherPlaybackSpeedLock(TogetherSessionState.Idle),
        )
        assertFalse(resolveTogetherPlaybackSpeedLock(TogetherSessionState.Idle).isLocked)
    }

    @Test
    fun joinedHostIsLockedWhenLockEnabled() {
        val state = joinedSession(TogetherRole.Host, lockPlaybackSpeed = true)

        val resolved = resolveTogetherPlaybackSpeedLock(state)

        assertEquals(TogetherPlaybackSpeedLockState.LockedAsHost, resolved)
        assertTrue(resolved.isLocked)
    }

    @Test
    fun joinedHostIsUnlockedWhenLockDisabled() {
        val state = joinedSession(TogetherRole.Host, lockPlaybackSpeed = false)

        val resolved = resolveTogetherPlaybackSpeedLock(state)

        assertEquals(TogetherPlaybackSpeedLockState.Unlocked, resolved)
        assertFalse(resolved.isLocked)
    }

    @Test
    fun joinedGuestIsLockedWhenLockEnabled() {
        val state = joinedSession(TogetherRole.Guest, lockPlaybackSpeed = true)

        val resolved = resolveTogetherPlaybackSpeedLock(state)

        assertEquals(TogetherPlaybackSpeedLockState.LockedAsGuest, resolved)
        assertTrue(resolved.isLocked)
    }

    @Test
    fun joinedGuestIsUnlockedWhenLockDisabled() {
        val state = joinedSession(TogetherRole.Guest, lockPlaybackSpeed = false)

        val resolved = resolveTogetherPlaybackSpeedLock(state)

        assertEquals(TogetherPlaybackSpeedLockState.Unlocked, resolved)
        assertFalse(resolved.isLocked)
    }

    private fun joinedSession(
        role: TogetherRole,
        lockPlaybackSpeed: Boolean,
    ): TogetherSessionState.Joined =
        TogetherSessionState.Joined(
            role = role,
            sessionId = "session-1",
            selfParticipantId = "participant-1",
            roomState =
                TogetherRoomState(
                    sessionId = "session-1",
                    hostId = "host-1",
                    settings = TogetherRoomSettings(lockPlaybackSpeed = lockPlaybackSpeed),
                ),
        )
}
