/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.lossless

import android.content.Context
import re.muwmix.yuma.constants.EnableMonochromeKey
import re.muwmix.yuma.constants.LosslessProviderOrderKey
import re.muwmix.yuma.constants.MonochromeServersKey
import re.muwmix.yuma.flaccore.monochrome.MonochromeConfig
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.getAsync

class MonochromeConfigImpl(private val context: Context) : MonochromeConfig {
    override suspend fun monochromeEnabled(): Boolean {
        return context.dataStore.getAsync(EnableMonochromeKey, true)
    }

    override suspend fun customServers(): List<String> {
        val raw = context.dataStore.getAsync(MonochromeServersKey, "")
        if (raw.isBlank()) return emptyList()
        return raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
    }

    override suspend fun providerOrder(): List<String> {
        val raw = context.dataStore.getAsync(LosslessProviderOrderKey, "monochrome,qbdlx")
        if (raw.isBlank()) return listOf("monochrome", "qbdlx")
        return raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
    }
}
