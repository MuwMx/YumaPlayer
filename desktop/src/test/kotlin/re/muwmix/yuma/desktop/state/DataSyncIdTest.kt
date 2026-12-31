/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import re.muwmix.yuma.innertube.network.PlaybackAuthState

class DataSyncIdTest {
    @Test
    fun dropsLegacyChannelScopedDataSyncId() {
        val state = PlaybackAuthState(
            cookie = "SAPISID=abc",
            visitorData = "visitor",
            dataSyncId = "V476823b4",
        ).sanitizedDataSyncId()

        assertNull(state.dataSyncId)
        assertEquals("SAPISID=abc", state.cookie)
        assertEquals("visitor", state.visitorData)
    }

    @Test
    fun keepsNumericGaiaDataSyncId() {
        val state = PlaybackAuthState(
            cookie = "SAPISID=abc",
            dataSyncId = "111309335279338621214||",
        ).sanitizedDataSyncId()

        assertEquals("111309335279338621214", state.dataSyncId)
    }

    @Test
    fun keepsAlreadyNormalizedNumericDataSyncId() {
        val state = PlaybackAuthState(dataSyncId = "111309335279338621214").sanitizedDataSyncId()
        assertEquals("111309335279338621214", state.dataSyncId)
    }
}
