/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.playback

import re.muwmix.yuma.playback.engine.*
import re.muwmix.yuma.playback.service.resolvePlaybackDataSpec

import android.net.Uri
import android.os.SystemClock
import androidx.core.net.toUri
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheSpan
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import re.muwmix.yuma.constants.PlaybackSource
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.db.entities.FormatEntity
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.response.PlayerResponse
import re.muwmix.yuma.playback.crossfade.isSourceFullyCached
import re.muwmix.yuma.playback.engine.PlayerEngineHolder
import re.muwmix.yuma.playback.resolvers.StreamUrl
import re.muwmix.yuma.playback.resolvers.buildResolvedFlacDataSpec
import re.muwmix.yuma.playback.resolvers.getOrResolveContentLength
import re.muwmix.yuma.playback.resolvers.persistPlaybackFormat
import re.muwmix.yuma.playback.resolvers.resolveFlacPlaybackDataSpec
import re.muwmix.yuma.playback.resolvers.resolveFromMemoryUrlPolicy
import re.muwmix.yuma.playback.resolvers.resolveTargetDataKey
import re.muwmix.yuma.playback.resolvers.resolveYtPlaybackResponse
import re.muwmix.yuma.utils.StreamUrlCache
import re.muwmix.yuma.utils.YTPlayerUtils
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.Collections
import java.util.TreeSet
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SourceIsolatedPolicyTest {

    private lateinit var service: MusicService
    private lateinit var downloadCache: Cache
    private lateinit var playerCache: Cache
    private lateinit var database: MusicDatabase
    private lateinit var engineHolder: PlayerEngineHolder

    private val mediaId = "trackABC"
    private val flacKey = flacCacheKey(mediaId)

    @Before
    fun setup() {
        mockkStatic(android.util.Log::class)
        every { android.util.Log.getStackTraceString(any()) } answers { firstArg<Throwable>().stackTraceToString() }
        StreamUrlCache.clearPlaybackAuthCaches()
        mockkStatic(Uri::class)
        mockkStatic(SystemClock::class)
        every { SystemClock.elapsedRealtime() } returns 1000L
        mockkObject(YouTube)
        every { YouTube.currentPlaybackAuthState() } returns mockk { every { fingerprint } returns "auth_fp" }
        mockkStatic("re.muwmix.yuma.playback.resolvers.YtPlaybackResolverKt")
        mockkStatic("re.muwmix.yuma.playback.resolvers.FlacPlaybackResolverKt")
        every { Uri.parse(any()) } answers {
            val str = firstArg<String>()
            val uri = mockk<Uri>(relaxed = true)
            every { uri.toString() } returns str
            every { uri.scheme } returns when {
                str.startsWith("http://") -> "http"
                str.startsWith("https://") -> "https"
                else -> null
            }
            uri
        }

        service = mockk(relaxed = true)
        downloadCache = mockk(relaxed = true)
        playerCache = mockk(relaxed = true)
        database = mockk(relaxed = true)
        engineHolder = PlayerEngineHolder()

        every { service.downloadCache } returns downloadCache
        every { service.playerCache } returns playerCache
        every { service.database } returns database
        every { service.playerEngineHolder } returns engineHolder
        every { service.configCollector.enableMemoryCache } returns true
        // A relaxed mock would hand back an Object here and the persist coroutine would die with a ClassCastException.
        every { service.currentMediaMetadata } returns
            kotlinx.coroutines.flow.MutableStateFlow<re.muwmix.yuma.models.MediaMetadata?>(null)
        every { service.scope } returns kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined)
    }

    @After
    fun teardown() {
        StreamUrlCache.clearPlaybackAuthCaches()
        unmockkAll()
    }

    private fun createPlaybackData(contentLength: Long, bitrate: Int): YTPlayerUtils.PlaybackData {
        val format = mockk<PlayerResponse.StreamingData.Format>(relaxed = true) {
            every { this@mockk.contentLength } returns contentLength
            every { this@mockk.itag } returns 140
            every { this@mockk.mimeType } returns "audio/mp4; codecs=\"mp4a.40.2\""
            every { this@mockk.bitrate } returns bitrate
            every { this@mockk.audioSampleRate } returns 44100
        }
        return YTPlayerUtils.PlaybackData(
            audioConfig = null, videoDetails = null, playbackTracking = null,
            format = format, streamUrl = "https://yt.example/stream.mp4",
            streamExpiresInSeconds = 3600, authFingerprint = "auth_fp",
        )
    }

    @Test
    fun testNewWritesUseVersionedKeys() {
        val flacStream = StreamUrl("https://qobuz.example/song.flac", System.currentTimeMillis() + 600_000L, origin = "qobuz")
        val baseSpec = DataSpec.Builder().setUri("https://example.com/item".toUri()).setKey(mediaId).build()

        val flacSpec = service.buildResolvedFlacDataSpec(
            dataSpec = baseSpec,
            mediaId = mediaId,
            streamUrl = flacStream,
        )
        assertEquals(flacStreamCacheKey(mediaId), flacSpec.key)

        val ytData = createPlaybackData(contentLength = 4_000_000L, bitrate = 128_000)
        val ytSpec = service.persistPlaybackFormat(
            dataSpec = baseSpec,
            mediaId = mediaId,
            networkCacheKey = "${mediaId}_YT_MUSIC",
            knownContentLength = null,
            playbackData = ytData,
        )
        assertEquals(ytStreamCacheKey(mediaId), ytSpec.key)
    }

    @Test
    fun testFlacYtFlacKeepsIndependentUrlContentLengthFormatEntityIds() {
        val savedFormats = Collections.synchronizedList(mutableListOf<FormatEntity>())
        val flacSavedLatch = CountDownLatch(1)
        val handleDbBlock: (MusicDatabase.() -> Unit) -> Unit = { block ->
            val dbScope = mockk<MusicDatabase>(relaxed = true)
            every { dbScope.upsert(any<FormatEntity>()) } answers {
                val entity = firstArg<FormatEntity>()
                savedFormats.add(entity)
                if (entity.id.endsWith(PlaybackSource.FLAC.name)) {
                    flacSavedLatch.countDown()
                }
            }
            dbScope.block()
        }
        every { database.query(any<MusicDatabase.() -> Unit>()) } answers {
            handleDbBlock(firstArg())
        }
        every { database.transaction(any<MusicDatabase.() -> Unit>()) } answers {
            handleDbBlock(firstArg())
        }

        val flacStream = StreamUrl("https://qobuz.example/song.flac", System.currentTimeMillis() + 600_000L, origin = "qobuz")
        val baseSpec = DataSpec.Builder().setUri("https://example.com/item".toUri()).setKey(mediaId).build()

        val flacSpec = service.buildResolvedFlacDataSpec(
            dataSpec = baseSpec,
            mediaId = mediaId,
            streamUrl = flacStream,
        )
        assertEquals(flacStreamCacheKey(mediaId), flacSpec.key)
        assertTrue("Timed out waiting for FLAC FormatEntity write", flacSavedLatch.await(5, TimeUnit.SECONDS))
        val savedFlac = savedFormats.lastOrNull { it.id.endsWith(PlaybackSource.FLAC.name) }
        assertNotNull(savedFlac)
        assertEquals("${mediaId}_FLAC", savedFlac?.id)

        engineHolder.losslessUrlCache.put("${mediaId}_FLAC", flacStream)

        val ytData = createPlaybackData(contentLength = 4_500_000L, bitrate = 128_000)
        val ytSpec = service.persistPlaybackFormat(
            dataSpec = baseSpec,
            mediaId = mediaId,
            networkCacheKey = "${mediaId}_YT_MUSIC",
            knownContentLength = null,
            playbackData = ytData,
        )
        assertEquals(ytStreamCacheKey(mediaId), ytSpec.key)
        val savedYt = savedFormats.lastOrNull { it.id.endsWith(PlaybackSource.YT_MUSIC.name) }
        assertNotNull(savedYt)
        assertEquals("${mediaId}_YT_MUSIC", savedYt?.id)

        val flacResolved = service.resolveFromMemoryUrlPolicy(
            dataSpec = baseSpec,
            mediaId = mediaId,
            authFingerprint = "auth_fp",
            effectiveSource = PlaybackSource.FLAC,
            knownContentLength = null,
            storedFormat = savedFlac,
        )
        assertNotNull(flacResolved)
        assertEquals(flacStreamCacheKey(mediaId), flacResolved?.key)

        val ytResolved = service.resolveFromMemoryUrlPolicy(
            dataSpec = baseSpec,
            mediaId = mediaId,
            authFingerprint = "auth_fp",
            effectiveSource = PlaybackSource.YT_MUSIC,
            knownContentLength = 4_500_000L,
            storedFormat = savedYt,
        )
        assertNotNull(ytResolved)
        assertEquals(ytStreamCacheKey(mediaId), ytResolved?.key)
    }

    @Test
    fun testNoCrossCodecCopyOrMirroring() {
        val ytData = createPlaybackData(contentLength = 5_000_000L, bitrate = 128_000)
        val baseSpec = DataSpec.Builder().setUri("https://example.com/item".toUri()).setKey(mediaId).build()

        service.persistPlaybackFormat(
            dataSpec = baseSpec,
            mediaId = mediaId,
            networkCacheKey = "${mediaId}_YT_MUSIC",
            knownContentLength = null,
            playbackData = ytData,
        )

        assertEquals(5_000_000L, engineHolder.contentLengthCache[ytStreamCacheKey(mediaId)])
        assertNull(engineHolder.contentLengthCache[mediaId])
        assertNull(engineHolder.contentLengthCache[flacStreamCacheKey(mediaId)])

        val ytFormat = FormatEntity(
            id = "${mediaId}_YT_MUSIC",
            itag = 140,
            mimeType = "audio/mp4",
            codecs = "mp4a.40.2",
            bitrate = 128_000,
            sampleRate = 44100,
            contentLength = 5_000_000L,
            loudnessDb = null,
            playbackUrl = null,
        )
        val resolvedFlacLength = service.getOrResolveContentLength(flacStreamCacheKey(mediaId), mediaId, storedFormat = ytFormat)
        assertNull(resolvedFlacLength)

        val legacyFlacFormat = ytFormat.copy(
            id = mediaId,
            itag = 0,
            mimeType = "audio/flac",
            codecs = "flac",
            contentLength = 30_000_000L,
        )
        val resolvedYtLength = service.getOrResolveContentLength(mediaId, mediaId, storedFormat = legacyFlacFormat)
        assertNull(resolvedYtLength)
    }

    @Test
    fun testValidatedLegacySpanContinuesUnderLegacyKey() {
        val flacHeader = byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte())
        val tempFile = File.createTempFile("legacy_flac_span", ".bin").apply {
            deleteOnExit()
            writeBytes(flacHeader)
        }

        val span = CacheSpan(flacKey, 0L, 4L, androidx.media3.common.C.TIME_UNSET, tempFile)
        every { downloadCache.getCachedSpans(flacStreamCacheKey(mediaId)) } returns TreeSet()
        every { playerCache.getCachedSpans(flacStreamCacheKey(mediaId)) } returns TreeSet()
        every { downloadCache.getCachedSpans(flacKey) } returns TreeSet(listOf(span))
        every { playerCache.getCachedSpans(flacKey) } returns TreeSet()

        val targetKey = service.resolveTargetDataKey(mediaId, PlaybackSource.FLAC)
        assertEquals(flacKey, targetKey)
    }

    @Test
    fun testSourceSpecificPrefetchNoSuppression() {
        val v2Yt = ytStreamCacheKey(mediaId)
        val v2Flac = flacStreamCacheKey(mediaId)

        every { downloadCache.getContentMetadata(v2Yt) } returns mockk { every { get(any<String>(), any<Long>()) } returns 20_000L }
        every { downloadCache.isCached(v2Yt, 0L, 20_000L) } returns true
        every { downloadCache.getCachedSpans(v2Yt) } returns TreeSet(listOf(CacheSpan(v2Yt, 0L, 20_000L, androidx.media3.common.C.TIME_UNSET, null)))

        every { downloadCache.getCachedSpans(v2Flac) } returns TreeSet()
        every { playerCache.getCachedSpans(v2Flac) } returns TreeSet()
        every { downloadCache.getCachedSpans(flacKey) } returns TreeSet()
        every { playerCache.getCachedSpans(flacKey) } returns TreeSet()

        assertTrue(service.isSourceFullyCached(mediaId, PlaybackSource.YT_MUSIC))
        assertFalse(service.isSourceFullyCached(mediaId, PlaybackSource.FLAC))
    }

    @Test
    fun testYtResolveWithoutFlacCacheProbes() {
        val connectivityManager = mockk<android.net.ConnectivityManager>(relaxed = true)
        every { service.connectivityManager } returns connectivityManager
        every { service.currentPlaybackSource } returns PlaybackSource.YT_MUSIC
        every { service.audioPolicyHolder.audioNormalizationFactorCache } returns ConcurrentHashMap()

        val ytData = createPlaybackData(contentLength = 4_000_000L, bitrate = 128_000)
        every { service.resolveYtPlaybackResponse(mediaId, any(), any()) } returns ytData

        val baseSpec = DataSpec.Builder().setUri(mediaId.toUri()).setKey(mediaId).build()
        val result = service.resolvePlaybackDataSpec(baseSpec, allowCacheShortCircuit = false)

        assertNotNull(result)
        assertEquals(ytStreamCacheKey(mediaId), result.key)
        verify(exactly = 0) { downloadCache.getContentMetadata(flacStreamCacheKey(mediaId)) }
        verify(exactly = 0) { playerCache.getContentMetadata(flacStreamCacheKey(mediaId)) }
        verify(exactly = 0) { downloadCache.getContentMetadata(flacCacheKey(mediaId)) }
        verify(exactly = 0) { playerCache.getContentMetadata(flacCacheKey(mediaId)) }
    }

    @Test
    fun testFlacUnavailableFallsBackToYouTube() {
        val connectivityManager = mockk<android.net.ConnectivityManager>(relaxed = true)
        every { service.connectivityManager } returns connectivityManager
        every { service.currentPlaybackSource } returns PlaybackSource.FLAC
        every { service.audioPolicyHolder.audioNormalizationFactorCache } returns ConcurrentHashMap()

        every { downloadCache.getContentMetadata(flacStreamCacheKey(mediaId)) } returns mockk { every { get(any<String>(), any<Long>()) } returns -1L }
        every { playerCache.getContentMetadata(flacStreamCacheKey(mediaId)) } returns mockk { every { get(any<String>(), any<Long>()) } returns -1L }
        every { downloadCache.getContentMetadata(flacCacheKey(mediaId)) } returns mockk { every { get(any<String>(), any<Long>()) } returns -1L }
        every { playerCache.getContentMetadata(flacCacheKey(mediaId)) } returns mockk { every { get(any<String>(), any<Long>()) } returns -1L }

        every { service.resolveFlacPlaybackDataSpec(any(), mediaId, any(), any(), any(), any()) } returns null

        val ytData = createPlaybackData(contentLength = 3_500_000L, bitrate = 128_000)
        every { service.resolveYtPlaybackResponse(mediaId, any(), any()) } returns ytData

        val savedFormats = mutableListOf<FormatEntity>()
        every { database.query(any<MusicDatabase.() -> Unit>()) } answers {
            val block = firstArg<MusicDatabase.() -> Unit>()
            val dbScope = mockk<MusicDatabase>(relaxed = true)
            every { dbScope.upsert(any<FormatEntity>()) } answers { savedFormats.add(firstArg()) }
            dbScope.block()
        }

        val baseSpec = DataSpec.Builder().setUri(mediaId.toUri()).setKey(mediaId).build()
        val result = service.resolvePlaybackDataSpec(baseSpec, allowCacheShortCircuit = false)

        assertNotNull(result)
        assertEquals(ytStreamCacheKey(mediaId), result.key)
        verify { service.setActualPlaybackSource(mediaId, PlaybackSource.YT_MUSIC) }
        val savedYt = savedFormats.lastOrNull { it.id == "${mediaId}_YT_MUSIC" }
        assertNotNull(savedYt)
        assertEquals("${mediaId}_YT_MUSIC", savedYt?.id)
    }

    @Test
    fun testMemoryPlaybackPolicyMatchingItagHits() {
        StreamUrlCache.clearPlaybackAuthCaches()
        StreamUrlCache.putCachedStreamUrl(
            mediaId = mediaId,
            url = "https://yt.example/stream.webm",
            itag = 251,
            expiresInSeconds = 300,
            authFingerprint = "auth_fp",
        )
        val matchingFormat = FormatEntity(
            id = "${mediaId}_YT_MUSIC",
            itag = 251,
            mimeType = "audio/webm",
            codecs = "opus",
            bitrate = 160_000,
            sampleRate = 48000,
            contentLength = 4_000_000L,
            loudnessDb = null,
            playbackUrl = null,
        )
        every { database.getFormatById("${mediaId}_YT_MUSIC") } returns matchingFormat

        val baseSpec = DataSpec.Builder().setUri(mediaId.toUri()).setKey(mediaId).build()
        val hit = service.resolveFromMemoryUrlPolicy(
            dataSpec = baseSpec,
            mediaId = mediaId,
            authFingerprint = "auth_fp",
            effectiveSource = PlaybackSource.YT_MUSIC,
            knownContentLength = null,
            storedFormat = null,
        )
        assertNotNull(hit)
        assertEquals("https://yt.example/stream.webm", hit?.uri?.toString())
        assertEquals(ytStreamCacheKey(mediaId), hit?.key)
    }

    @Test
    fun testMemoryPlaybackPolicyMismatchedItagDoesNotUseStaleFormatLength() {
        StreamUrlCache.clearPlaybackAuthCaches()
        StreamUrlCache.putCachedStreamUrl(
            mediaId = mediaId,
            url = "https://yt.example/stream.webm",
            itag = 251,
            expiresInSeconds = 300,
            authFingerprint = "auth_fp",
        )
        val staleFormat = FormatEntity(
            id = "${mediaId}_YT_MUSIC",
            itag = 140,
            mimeType = "audio/mp4",
            codecs = "mp4a.40.2",
            bitrate = 128_000,
            sampleRate = 44100,
            contentLength = 3_000_000L,
            loudnessDb = null,
            playbackUrl = null,
        )
        every { database.getFormatById("${mediaId}_YT_MUSIC") } returns staleFormat

        val baseSpec = DataSpec.Builder().setUri(mediaId.toUri()).setKey(mediaId).build()
        val hit = service.resolveFromMemoryUrlPolicy(
            dataSpec = baseSpec,
            mediaId = mediaId,
            authFingerprint = "auth_fp",
            effectiveSource = PlaybackSource.YT_MUSIC,
            knownContentLength = null,
            storedFormat = null,
        )
        assertNotNull(hit)
        assertEquals("https://yt.example/stream.webm", hit?.uri?.toString())
        assertEquals(ytStreamCacheKey(mediaId), hit?.key)
        assertEquals(PlaybackConstants.CHUNK_LENGTH, hit?.length)
    }

    @Test
    fun testMemoryPlaybackPolicyAuthMismatchFallsBack() {
        StreamUrlCache.clearPlaybackAuthCaches()
        StreamUrlCache.putCachedStreamUrl(
            mediaId = mediaId,
            url = "https://yt.example/stream.webm",
            itag = 251,
            expiresInSeconds = 300,
            authFingerprint = "auth_fp",
        )
        val matchingFormat = FormatEntity(
            id = "${mediaId}_YT_MUSIC",
            itag = 251,
            mimeType = "audio/webm",
            codecs = "opus",
            bitrate = 160_000,
            sampleRate = 48000,
            contentLength = 4_000_000L,
            loudnessDb = null,
            playbackUrl = null,
        )
        every { database.getFormatById("${mediaId}_YT_MUSIC") } returns matchingFormat

        val baseSpec = DataSpec.Builder().setUri(mediaId.toUri()).setKey(mediaId).build()
        val hit = service.resolveFromMemoryUrlPolicy(
            dataSpec = baseSpec,
            mediaId = mediaId,
            authFingerprint = "different_auth",
            effectiveSource = PlaybackSource.YT_MUSIC,
            knownContentLength = null,
            storedFormat = null,
        )
        assertNull(hit)
    }
}
