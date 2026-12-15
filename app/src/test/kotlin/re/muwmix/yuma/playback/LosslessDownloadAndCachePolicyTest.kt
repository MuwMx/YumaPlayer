/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback

import androidx.media3.common.C
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheSpan
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import re.muwmix.yuma.constants.AudioQuality
import re.muwmix.yuma.constants.FlacQuality
import re.muwmix.yuma.constants.PlaybackSource
import re.muwmix.yuma.constants.SongCacheQuality
import re.muwmix.yuma.db.entities.FormatEntity
import re.muwmix.yuma.download.DownloadUtil
import re.muwmix.yuma.playback.engine.flacCacheKey
import re.muwmix.yuma.playback.engine.flacStreamCacheKey
import re.muwmix.yuma.playback.engine.playerCacheEvictionKeys
import re.muwmix.yuma.playback.engine.validateLegacyCacheKeyAcrossCaches
import re.muwmix.yuma.playback.engine.validateLegacyHeader
import re.muwmix.yuma.playback.engine.ytStreamCacheKey
import re.muwmix.yuma.playback.resolvers.resolvePlaybackSourcePlan
import re.muwmix.yuma.ui.isLosslessFormatLabel
import re.muwmix.yuma.ui.resolveDisplayedCodecInfo
import re.muwmix.yuma.ui.utils.resolveMediaInfoFormat
import re.muwmix.yuma.utils.hasConfiguredLosslessBackend
import java.io.File
import java.util.TreeSet

class LosslessDownloadAndCachePolicyTest {
    @Test
    fun songCacheQualityMappingsCoverAllEntries() {
        assertNull(SongCacheQuality.SAME_AS_STREAMING.toFlacQualityOrNull())
        assertNull(SongCacheQuality.SAME_AS_STREAMING.toAudioQualityOrNull())
        assertNull(SongCacheQuality.SAME_AS_STREAMING.preferredPlaybackSource())

        assertNull(SongCacheQuality.LOW.toFlacQualityOrNull())
        assertEquals(AudioQuality.LOW, SongCacheQuality.LOW.toAudioQualityOrNull())
        assertEquals(PlaybackSource.YT_MUSIC, SongCacheQuality.LOW.preferredPlaybackSource())

        assertNull(SongCacheQuality.HIGH.toFlacQualityOrNull())
        assertEquals(AudioQuality.HIGH, SongCacheQuality.HIGH.toAudioQualityOrNull())
        assertEquals(PlaybackSource.YT_MUSIC, SongCacheQuality.HIGH.preferredPlaybackSource())

        assertNull(SongCacheQuality.HIGHEST.toFlacQualityOrNull())
        assertEquals(AudioQuality.HIGHEST, SongCacheQuality.HIGHEST.toAudioQualityOrNull())
        assertEquals(PlaybackSource.YT_MUSIC, SongCacheQuality.HIGHEST.preferredPlaybackSource())

        assertEquals(FlacQuality.CD, SongCacheQuality.FLAC_CD.toFlacQualityOrNull())
        assertNull(SongCacheQuality.FLAC_CD.toAudioQualityOrNull())
        assertEquals(PlaybackSource.FLAC, SongCacheQuality.FLAC_CD.preferredPlaybackSource())

        assertEquals(FlacQuality.HI_RES, SongCacheQuality.FLAC_HI_RES.toFlacQualityOrNull())
        assertNull(SongCacheQuality.FLAC_HI_RES.toAudioQualityOrNull())
        assertEquals(PlaybackSource.FLAC, SongCacheQuality.FLAC_HI_RES.preferredPlaybackSource())

        assertEquals(FlacQuality.MAX, SongCacheQuality.FLAC_MAX.toFlacQualityOrNull())
        assertNull(SongCacheQuality.FLAC_MAX.toAudioQualityOrNull())
        assertEquals(PlaybackSource.FLAC, SongCacheQuality.FLAC_MAX.preferredPlaybackSource())
    }

    @Test
    fun evictionKeysMatchMusicServiceCacheSpec() {
        val mediaId = "track_123"
        val keys = playerCacheEvictionKeys(mediaId)
        assertEquals(
            listOf(
                ytStreamCacheKey(mediaId),
                flacStreamCacheKey(mediaId),
                flacCacheKey(mediaId),
                mediaId,
            ),
            keys,
        )
        assertFalse(keys.any { it.contains(":") })
    }

    @Test
    fun monochromeHostMatchingRequiresExactOrSubdomain() {
        assertTrue(DownloadUtil.isMonochromeHost("monochrome.st"))
        assertTrue(DownloadUtil.isMonochromeHost("api.monochrome.st"))
        assertTrue(DownloadUtil.isMonochromeHost("CDN.MONOCHROME.ST"))
        assertFalse(DownloadUtil.isMonochromeHost("evilmonochrome.st"))
        assertFalse(DownloadUtil.isMonochromeHost("monochrome.st.evil.com"))
        assertFalse(DownloadUtil.isMonochromeHost(""))
    }

    @Test
    fun validateLegacyCacheKeyAcrossCachesIsPureAndDoesNotMutatePlayerCache() {
        val flacFile = File.createTempFile("pure_valid_flac", ".bin").apply {
            deleteOnExit()
            writeBytes(byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte()))
        }
        val lossyFile = File.createTempFile("pure_lossy_ogg", ".bin").apply {
            deleteOnExit()
            writeBytes(byteArrayOf('O'.code.toByte(), 'g'.code.toByte(), 'g'.code.toByte(), 'S'.code.toByte()))
        }
        val key = "track_pure"
        val dCache = mockk<Cache>(relaxed = true)
        val pCache = mockk<Cache>(relaxed = true)

        every { dCache.getCachedSpans(key) } returns TreeSet(listOf(CacheSpan(key, 0L, 4L, C.TIME_UNSET, flacFile)))
        every { pCache.getCachedSpans(key) } returns TreeSet(listOf(CacheSpan(key, 0L, 4L, C.TIME_UNSET, lossyFile)))

        assertTrue(validateLegacyCacheKeyAcrossCaches(dCache, pCache, key, PlaybackSource.FLAC))
        verify(exactly = 0) { pCache.removeResource(any()) }
        verify(exactly = 0) { dCache.removeResource(any()) }
    }

    @Test
    fun effectiveSourceMatrixDoesNotLetSongCacheQualityOverrideStreamingSource() {
        // Streaming FLAC with YT cache quality must still stream FLAC (not flip to YT_MUSIC)
        val flacWithLowCache =
            resolvePlaybackSourcePlan(
                currentSource = PlaybackSource.FLAC,
                shouldBypassFlac = false,
                isFlacFullyCached = false,
                maxSongCacheSize = 1024,
                lowDataEnabled = false,
                songCacheQuality = SongCacheQuality.LOW,
            )
        assertEquals(PlaybackSource.FLAC, flacWithLowCache.effectiveSource)
        assertNull(flacWithLowCache.flacQualityOverride)
        assertNull(flacWithLowCache.ytQualityOverride)

        // Streaming YT_MUSIC with FLAC cache quality must still stream YT_MUSIC
        val ytWithFlacCache =
            resolvePlaybackSourcePlan(
                currentSource = PlaybackSource.YT_MUSIC,
                shouldBypassFlac = false,
                isFlacFullyCached = false,
                maxSongCacheSize = 1024,
                lowDataEnabled = false,
                songCacheQuality = SongCacheQuality.FLAC_MAX,
            )
        assertEquals(PlaybackSource.YT_MUSIC, ytWithFlacCache.effectiveSource)
        assertNull(ytWithFlacCache.flacQualityOverride)
        assertNull(ytWithFlacCache.ytQualityOverride)

        // Matching FLAC tier applies when caching is active and not low-data
        val flacWithCdCache =
            resolvePlaybackSourcePlan(
                currentSource = PlaybackSource.FLAC,
                shouldBypassFlac = false,
                isFlacFullyCached = false,
                maxSongCacheSize = 1024,
                lowDataEnabled = false,
                songCacheQuality = SongCacheQuality.FLAC_CD,
            )
        assertEquals(PlaybackSource.FLAC, flacWithCdCache.effectiveSource)
        assertEquals(FlacQuality.CD, flacWithCdCache.flacQualityOverride)
        assertNull(flacWithCdCache.ytQualityOverride)

        // Low-data mode disables SongCacheQuality overrides
        val lowDataPlan =
            resolvePlaybackSourcePlan(
                currentSource = PlaybackSource.YT_MUSIC,
                shouldBypassFlac = false,
                isFlacFullyCached = false,
                maxSongCacheSize = 1024,
                lowDataEnabled = true,
                songCacheQuality = SongCacheQuality.HIGHEST,
            )
        assertEquals(PlaybackSource.YT_MUSIC, lowDataPlan.effectiveSource)
        assertNull(lowDataPlan.ytQualityOverride)

        // Disabled song cache (maxSongCacheSize == 0) disables SongCacheQuality overrides
        val disabledCachePlan =
            resolvePlaybackSourcePlan(
                currentSource = PlaybackSource.FLAC,
                shouldBypassFlac = false,
                isFlacFullyCached = false,
                maxSongCacheSize = 0,
                lowDataEnabled = false,
                songCacheQuality = SongCacheQuality.FLAC_HI_RES,
            )
        assertEquals(PlaybackSource.FLAC, disabledCachePlan.effectiveSource)
        assertNull(disabledCachePlan.flacQualityOverride)

        // Bypass FLAC falls back to YT_MUSIC when not cached, and ignores HIGHEST override
        val bypassedUncached =
            resolvePlaybackSourcePlan(
                currentSource = PlaybackSource.FLAC,
                shouldBypassFlac = true,
                isFlacFullyCached = false,
                maxSongCacheSize = 1024,
                lowDataEnabled = false,
                songCacheQuality = SongCacheQuality.HIGHEST,
            )
        assertEquals(PlaybackSource.YT_MUSIC, bypassedUncached.effectiveSource)
        assertNull(bypassedUncached.ytQualityOverride)

        // Bypass FLAC still uses FLAC when already fully cached
        val bypassedCached =
            resolvePlaybackSourcePlan(
                currentSource = PlaybackSource.FLAC,
                shouldBypassFlac = true,
                isFlacFullyCached = true,
                maxSongCacheSize = 1024,
                lowDataEnabled = false,
                songCacheQuality = SongCacheQuality.SAME_AS_STREAMING,
            )
        assertEquals(PlaybackSource.FLAC, bypassedCached.effectiveSource)
    }

    @Test
    fun flacHeaderCheckAcceptsOnlyFlacMagicBytes() {
        val flacMagic = byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte(), 0x00)
        val ebmlMagic = byteArrayOf(0x1A.toByte(), 0x45.toByte(), 0xDF.toByte(), 0xA3.toByte())
        val mp4Magic = byteArrayOf(0, 0, 0, 0x20, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())
        val shortBytes = byteArrayOf('f'.code.toByte(), 'L'.code.toByte())

        assertTrue(validateLegacyHeader(flacMagic, PlaybackSource.FLAC))
        assertFalse(validateLegacyHeader(ebmlMagic, PlaybackSource.FLAC))
        assertFalse(validateLegacyHeader(mp4Magic, PlaybackSource.FLAC))
        assertFalse(validateLegacyHeader(shortBytes, PlaybackSource.FLAC))
    }

    @Test
    fun liveVsDbFormatPriorityHandlesMimeLabelsAndLossyFallback() {
        assertTrue(isLosslessFormatLabel("FLAC | 24-bit / 96 kHz"))
        assertTrue(isLosslessFormatLabel("audio/flac | 44.1 kHz"))
        assertTrue(isLosslessFormatLabel("audio/x-flac"))
        assertTrue(isLosslessFormatLabel("ALAC | 16-bit / 44.1 kHz"))
        assertTrue(isLosslessFormatLabel("audio/alac | 48 kHz"))
        assertFalse(isLosslessFormatLabel("OPUS | 128 kbps"))
        assertFalse(isLosslessFormatLabel("UNKNOWN"))
        assertFalse(isLosslessFormatLabel(null))

        val lossyDb =
            FormatEntity(
                id = "t1",
                itag = 251,
                mimeType = "audio/webm",
                codecs = "opus",
                bitrate = 128_000,
                sampleRate = 48000,
                contentLength = 4_000_000L,
                loudnessDb = null,
                playbackUrl = null,
            )
        val flacDb =
            FormatEntity(
                id = "t1_FLAC",
                itag = 0,
                mimeType = "audio/flac",
                codecs = "flac",
                bitrate = 1411_000,
                sampleRate = 96000,
                contentLength = 40_000_000L,
                loudnessDb = null,
                playbackUrl = null,
                bitsPerSample = 24,
            )

        // Live audio/flac must beat stale lossy DB format
        assertEquals(
            "audio/flac | 44.1 kHz",
            resolveDisplayedCodecInfo(dbFormat = lossyDb, liveFormat = "audio/flac | 44.1 kHz"),
        )
        // Rich FLAC DB format wins when both live and DB are lossless
        assertEquals(
            "FLAC | 24-bit / 96.0 kHz",
            resolveDisplayedCodecInfo(dbFormat = flacDb, liveFormat = "audio/flac | 96.0 kHz"),
        )
        // ShowMediaInfo must not show stale flacDbFormat when live playing track fell back to lossy
        assertEquals(
            lossyDb,
            resolveMediaInfoFormat(
                isCurrentTrack = true,
                selectedSource = PlaybackSource.FLAC,
                currentPlayingFormat = lossyDb,
                flacDbFormat = flacDb,
                fallbackDbFormat = lossyDb,
            ),
        )
        // When live format is unavailable, fall back to preferred DB format
        assertEquals(
            flacDb,
            resolveMediaInfoFormat(
                isCurrentTrack = true,
                selectedSource = PlaybackSource.FLAC,
                currentPlayingFormat = null,
                flacDbFormat = flacDb,
                fallbackDbFormat = lossyDb,
            ),
        )
        // For non-playing tracks, use preferred DB format for selectedSource
        assertEquals(
            lossyDb,
            resolveMediaInfoFormat(
                isCurrentTrack = false,
                selectedSource = PlaybackSource.YT_MUSIC,
                currentPlayingFormat = flacDb,
                flacDbFormat = flacDb,
                fallbackDbFormat = lossyDb,
            ),
        )
    }

    @Test
    fun losslessBackendCheckRequiresMonochromeOrConfiguredQobuz() {
        assertFalse(hasConfiguredLosslessBackend(false, false, "", "", "", ""))
        assertFalse(hasConfiguredLosslessBackend(false, true, "", "", "", ""))
        assertTrue(hasConfiguredLosslessBackend(true, false, "", "", "", ""))
        assertTrue(hasConfiguredLosslessBackend(false, true, "", "", "", "user@example.com"))
        assertTrue(hasConfiguredLosslessBackend(false, true, "appId", "secret", "token", ""))
    }
}
