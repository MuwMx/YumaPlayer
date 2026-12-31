/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.together

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TogetherLocalNetworkPermissionTest {
    @Test
    fun sdkBelow37AlwaysProceeds() {
        assertEquals(
            LocalNetworkPermissionAction.PROCEED,
            resolveLocalNetworkPermissionAction(
                sdkInt = 36,
                isLanMode = true,
                isGranted = false,
                hasRequestedOnce = false,
            ),
        )
        assertEquals(
            LocalNetworkPermissionAction.PROCEED,
            resolveLocalNetworkPermissionAction(
                sdkInt = 36,
                isLanMode = true,
                isGranted = false,
                hasRequestedOnce = true,
            ),
        )
    }

    @Test
    fun onlineModeProceeds() {
        assertEquals(
            LocalNetworkPermissionAction.PROCEED,
            resolveLocalNetworkPermissionAction(
                sdkInt = 37,
                isLanMode = false,
                isGranted = false,
                hasRequestedOnce = false,
            ),
        )
        assertEquals(
            LocalNetworkPermissionAction.PROCEED,
            resolveLocalNetworkPermissionAction(
                sdkInt = 37,
                isLanMode = false,
                isGranted = false,
                hasRequestedOnce = true,
            ),
        )
    }

    @Test
    fun sdk37GrantedProceeds() {
        assertEquals(
            LocalNetworkPermissionAction.PROCEED,
            resolveLocalNetworkPermissionAction(
                sdkInt = 37,
                isLanMode = true,
                isGranted = true,
                hasRequestedOnce = false,
            ),
        )
    }

    @Test
    fun sdk37DeniedFirstAttemptRequestsPermission() {
        assertEquals(
            LocalNetworkPermissionAction.REQUEST_PERMISSION,
            resolveLocalNetworkPermissionAction(
                sdkInt = 37,
                isLanMode = true,
                isGranted = false,
                hasRequestedOnce = false,
            ),
        )
    }

    @Test
    fun sdk37DeniedAfterRequestShowsDeniedError() {
        assertEquals(
            LocalNetworkPermissionAction.SHOW_DENIED_ERROR,
            resolveLocalNetworkPermissionAction(
                sdkInt = 37,
                isLanMode = true,
                isGranted = false,
                hasRequestedOnce = true,
            ),
        )
    }

    @Test
    fun lanJoinInputsAreDetected() {
        assertTrue(isLanJoinInput("archivetune://together?host=192.168.1.5&port=42117&sid=abc&key=def"))
        assertTrue(isLanJoinInput("yumaplayer://together?host=192.168.1.5&port=42117&sid=abc&key=def"))
        assertTrue(isLanJoinInput("ws://192.168.1.5:42117/together?sid=abc&key=def"))
        assertTrue(isLanJoinInput("192.168.1.5:42117"))
        assertTrue(isLanJoinInput("192.168.1.5"))
        assertTrue(isLanJoinInput("host.local|42117|abc|def"))
    }

    @Test
    fun onlineRoomCodesAndBlankInputsAreNotLan() {
        assertFalse(isLanJoinInput(""))
        assertFalse(isLanJoinInput("   "))
        assertFalse(isLanJoinInput("ABC123"))
        assertFalse(isLanJoinInput("room-code"))
    }
}
