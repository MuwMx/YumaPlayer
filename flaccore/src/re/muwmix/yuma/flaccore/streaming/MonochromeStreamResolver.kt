/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.flaccore.streaming

import re.muwmix.yuma.flaccore.FlacLogger
import re.muwmix.yuma.flaccore.model.TrackQuery
import re.muwmix.yuma.flaccore.monochrome.MonochromeConfig
import re.muwmix.yuma.flaccore.monochrome.MonochromeResolveResult
import re.muwmix.yuma.flaccore.monochrome.MonochromeSource

class MonochromeStreamResolver(
    private val source: MonochromeSource,
    private val config: MonochromeConfig,
) {
    private val logger = FlacLogger(TAG)

    suspend fun resolve(query: TrackQuery, requestedQuality: Int): FlacStreamUrl? {
        if (!config.monochromeEnabled()) {
            logger.i("resolve skipped: monochrome disabled in config for '${query.title}'")
            return null
        }
        logger.i("resolve start for '${query.title}' by '${query.artist}' quality=$requestedQuality")
        val result = source.resolve(query)
        return when (result) {
            is MonochromeResolveResult.Found -> {
                val now = System.currentTimeMillis()
                val expiresAtMs = now + DEFAULT_TTL_MS
                logger.i(
                    "stream opened origin=$ORIGIN for '${query.title}' " +
                        "matched='${result.matched.title}' by '${result.matched.artist}' " +
                        "expiresInSec=${DEFAULT_TTL_MS / 1000}"
                )
                FlacStreamUrl(
                    url = result.url,
                    expiresAtMs = expiresAtMs,
                    codec = "FLAC",
                    bitsPerSample = result.flacInfo.bitsPerSample,
                    sampleRateHz = result.flacInfo.sampleRateHz,
                    bitrateKbps = null,
                    coverArtUrl = null,
                    origin = ORIGIN,
                )
            }
            is MonochromeResolveResult.NotFound -> {
                logger.w("no match for '${query.title}': ${result.reason}")
                null
            }
            is MonochromeResolveResult.Unavailable -> {
                logger.w("unavailable: ${result.reason}")
                null
            }
        }
    }

    companion object {
        const val ORIGIN = "monochrome"
        private const val TAG = "MonochromeResolver"
        private const val DEFAULT_TTL_MS = 30L * 60 * 1000
    }
}
