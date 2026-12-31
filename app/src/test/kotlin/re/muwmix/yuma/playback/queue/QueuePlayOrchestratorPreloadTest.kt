/* YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License */

package re.muwmix.yuma.playback.queue

import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata as CommonMediaMetadata
import androidx.media3.common.Player
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import re.muwmix.yuma.aicontentfilter.AiContentFilterPolicy
import re.muwmix.yuma.aicontentfilter.FilterAiContentUseCase
import re.muwmix.yuma.aicontentfilter.LoadAiContentFilterPolicyUseCase
import re.muwmix.yuma.constants.AutoLoadMoreKey
import re.muwmix.yuma.constants.HideExplicitKey
import re.muwmix.yuma.constants.HideVideoKey
import re.muwmix.yuma.constants.PermanentShuffleKey
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.extensions.ExtraIsMusicVideo
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.playback.queues.EmptyQueue
import re.muwmix.yuma.playback.queues.Queue
import re.muwmix.yuma.utils.DislikeStore
import re.muwmix.yuma.utils.PreferenceStore
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QueuePlayOrchestratorPreloadTest {

    private lateinit var delegate: QueuePlayOrchestrator.Delegate
    private lateinit var queueHolder: PlaybackQueueManager.QueueHolder
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var database: MusicDatabase
    private lateinit var dislikeStore: DislikeStore
    private lateinit var loadAiPolicy: LoadAiContentFilterPolicyUseCase

    @Before
    fun setUp() {
        mockkStatic(Uri::class)
        mockkStatic(SystemClock::class)
        every { SystemClock.elapsedRealtimeNanos() } returns 0L
        every { Uri.parse(any()) } answers {
            val value = firstArg<String>()
            mockk<Uri>(relaxed = true).also { uri ->
                every { uri.toString() } returns value
            }
        }
        mockkConstructor(Bundle::class)
        every { anyConstructed<Bundle>().putBoolean(any(), any()) } returns Unit
        every { anyConstructed<Bundle>().getBoolean(any(), any()) } returns false

        mockkObject(PreferenceStore)
        stubPreferences()

        delegate = mockk(relaxed = true)
        every { delegate.gatePlayQueue(any(), any()) } returns false
        every { delegate.getPlaybackState() } returns Player.STATE_READY
        every { delegate.isPlayWhenReady() } returns false
        every { delegate.isShuffleModeEnabled() } returns false
        every { delegate.isSuppressAutoPlayback() } returns false
        every { delegate.getRepeatMode() } returns Player.REPEAT_MODE_OFF
        every { delegate.getMediaItemCount() } returns 1
        every { delegate.getCurrentMediaItemIndex() } returns 0

        queueHolder =
            object : PlaybackQueueManager.QueueHolder {
                override var currentQueue: Queue = EmptyQueue
                override var queueTitle: String? = null
                override var queueOriginRoute: String? = null
            }
        dataStore = mockk(relaxed = true)

        database = mockk(relaxed = true)
        coEvery { database.getBlockedArtistIds() } returns emptyList()
        coEvery { database.getBlockedArtistNames() } returns emptyList()
        every { database.getBlockedArtistIdsCached() } returns emptySet()
        every { database.getBlockedArtistNamesCached() } returns emptySet()

        dislikeStore = mockk(relaxed = true)
        coEvery { dislikeStore.loadExpandedDislikedIds(any()) } returns emptySet()

        loadAiPolicy = mockk()
        coEvery { loadAiPolicy() } returns AiContentFilterPolicy.Disabled
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun preloadDroppedByAiContent_staysAtZeroAndFiltersAiRadioItems() =
        runTest(UnconfinedTestDispatcher()) {
            val preload = mediaMetadata(id = "preload", title = "AI Generated Seed")
            val preloadItem = preload.toMediaItem()
            val aiRadio = mediaItem(id = "radio_ai", title = "AI Generated Radio Track")
            val goodRadio = mediaItem(id = "radio_ok", title = "Regular Radio Track")
            val queue =
                FakeQueue(
                    rawStatus = Queue.Status(title = null, items = listOf(preloadItem, aiRadio, goodRadio), mediaItemIndex = 0),
                    preloadItem = preload,
                    automaticStream = true,
                )
            coEvery { loadAiPolicy() } returns
                AiContentFilterPolicy(enabled = true, blockedChannelKeys = emptySet())
            val orchestrator =
                createOrchestrator(
                    filterAiContent = FilterAiContentUseCase(),
                )

            runPlayQueue(orchestrator, queue)

            verify(exactly = 0) { delegate.setMediaItems(any(), any(), any()) }
            verify(exactly = 1) { delegate.addMediaItems(listOf(goodRadio)) }
            verify(exactly = 0) { delegate.addMediaItems(listOf(aiRadio)) }
            verify(exactly = 0) { delegate.clearMediaItems() }
            verify(exactly = 0) { delegate.stop() }
        }

    @Test
    fun preloadDroppedByExplicitFilter_staysAtZero() =
        runTest(UnconfinedTestDispatcher()) {
            stubPreferences(hideExplicit = true)
            val preload = mediaMetadata(id = "preload", explicit = true)
            val explicitRadio = mediaItem(id = "radio_explicit", explicit = true)
            val goodRadio = mediaItem(id = "radio_ok")
            val queue =
                FakeQueue(
                    rawStatus =
                        Queue.Status(
                            title = null,
                            items = listOf(preload.toMediaItem(), explicitRadio, goodRadio),
                            mediaItemIndex = 0,
                        ),
                    preloadItem = preload,
                )
            val orchestrator = createOrchestrator()

            runPlayQueue(orchestrator, queue)

            verify(exactly = 0) { delegate.setMediaItems(any(), any(), any()) }
            verify(exactly = 1) { delegate.addMediaItems(listOf(goodRadio)) }
            verify(exactly = 0) { delegate.addMediaItems(listOf(explicitRadio)) }
        }

    @Test
    fun preloadDroppedByDislikedFilter_staysAtZero() =
        runTest(UnconfinedTestDispatcher()) {
            coEvery { dislikeStore.loadExpandedDislikedIds(any()) } returns setOf("preload", "radio_disliked")
            val preload = mediaMetadata(id = "preload")
            val dislikedRadio = mediaItem(id = "radio_disliked")
            val goodRadio = mediaItem(id = "radio_ok")
            val queue =
                FakeQueue(
                    rawStatus =
                        Queue.Status(
                            title = null,
                            items = listOf(preload.toMediaItem(), dislikedRadio, goodRadio),
                            mediaItemIndex = 0,
                        ),
                    preloadItem = preload,
                )
            val orchestrator = createOrchestrator()

            runPlayQueue(orchestrator, queue)

            verify(exactly = 0) { delegate.setMediaItems(any(), any(), any()) }
            verify(exactly = 1) { delegate.addMediaItems(listOf(goodRadio)) }
            verify(exactly = 0) { delegate.addMediaItems(listOf(dislikedRadio)) }
        }

    @Test
    fun preloadDroppedByVideoFilter_staysAtZero() =
        runTest(UnconfinedTestDispatcher()) {
            stubPreferences(hideVideo = true)
            val preload = mediaMetadata(id = "preload", isVideo = true)
            val videoRadio = mediaItem(id = "radio_video", isVideo = true)
            val goodRadio = mediaItem(id = "radio_ok")
            val queue =
                FakeQueue(
                    rawStatus =
                        Queue.Status(
                            title = null,
                            items = listOf(mediaItem(id = "preload", isVideo = true), videoRadio, goodRadio),
                            mediaItemIndex = 0,
                        ),
                    preloadItem = preload,
                )
            val orchestrator = createOrchestrator()

            runPlayQueue(orchestrator, queue)

            verify(exactly = 0) { delegate.setMediaItems(any(), any(), any()) }
            verify(exactly = 1) { delegate.addMediaItems(listOf(goodRadio)) }
            verify(exactly = 0) { delegate.addMediaItems(listOf(videoRadio)) }
        }

    @Test
    fun preloadDroppedByBlockedArtistFilter_staysAtZero() =
        runTest(UnconfinedTestDispatcher()) {
            coEvery { database.getBlockedArtistIds() } returns listOf("blocked_artist")
            val preload = mediaMetadata(id = "preload", artistId = "blocked_artist")
            val blockedRadio = mediaItem(id = "radio_blocked", artistId = "blocked_artist")
            val goodRadio = mediaItem(id = "radio_ok", artistId = "clean_artist")
            val queue =
                FakeQueue(
                    rawStatus =
                        Queue.Status(
                            title = null,
                            items = listOf(preload.toMediaItem(), blockedRadio, goodRadio),
                            mediaItemIndex = 0,
                        ),
                    preloadItem = preload,
                )
            val orchestrator = createOrchestrator()

            runPlayQueue(orchestrator, queue)

            verify(exactly = 0) { delegate.setMediaItems(any(), any(), any()) }
            verify(exactly = 1) { delegate.addMediaItems(listOf(goodRadio)) }
            verify(exactly = 0) { delegate.addMediaItems(listOf(blockedRadio)) }
        }

    @Test
    fun preloadMissingFromInitialStatus_staysAtZeroAndAppendsFilteredRadio() =
        runTest(UnconfinedTestDispatcher()) {
            stubPreferences(hideExplicit = true)
            val preload = mediaMetadata(id = "preload")
            val explicitRadio = mediaItem(id = "radio_explicit", explicit = true)
            val goodRadio = mediaItem(id = "radio_ok")
            val queue =
                FakeQueue(
                    rawStatus = Queue.Status(title = null, items = listOf(explicitRadio, goodRadio), mediaItemIndex = 0),
                    preloadItem = preload,
                )
            val orchestrator = createOrchestrator()

            runPlayQueue(orchestrator, queue)

            verify(exactly = 0) { delegate.setMediaItems(any(), any(), any()) }
            verify(exactly = 1) { delegate.addMediaItems(listOf(goodRadio)) }
            verify(exactly = 0) { delegate.addMediaItems(listOf(explicitRadio)) }
            verify(exactly = 0) { delegate.clearMediaItems() }
            verify(exactly = 0) { delegate.stop() }
        }

    @Test
    fun allItemsFilteredOut_doesNotClearOrStopActivePreload() =
        runTest(UnconfinedTestDispatcher()) {
            stubPreferences(hideExplicit = true)
            val preload = mediaMetadata(id = "preload", explicit = true)
            val explicitRadio = mediaItem(id = "radio_explicit", explicit = true)
            val queue =
                FakeQueue(
                    rawStatus =
                        Queue.Status(
                            title = null,
                            items = listOf(preload.toMediaItem(), explicitRadio),
                            mediaItemIndex = 0,
                        ),
                    preloadItem = preload,
                )
            val orchestrator = createOrchestrator()

            runPlayQueue(orchestrator, queue)

            verify(exactly = 0) { delegate.setMediaItems(any(), any(), any()) }
            verify(exactly = 0) { delegate.addMediaItems(any<List<MediaItem>>()) }
            verify(exactly = 0) { delegate.addMediaItems(any(), any<List<MediaItem>>()) }
            verify(exactly = 0) { delegate.clearMediaItems() }
            verify(exactly = 0) { delegate.stop() }
        }

    @Test
    fun preloadPresentInFilteredItems_usesSeamlessBeforeAndAfterInsertion() =
        runTest(UnconfinedTestDispatcher()) {
            val preload = mediaMetadata(id = "preload")
            val radioA = mediaItem(id = "radio_a")
            val radioB = mediaItem(id = "radio_b")
            val queue =
                FakeQueue(
                    rawStatus =
                        Queue.Status(
                            title = null,
                            items = listOf(radioA, preload.toMediaItem(), radioB),
                            mediaItemIndex = 1,
                        ),
                    preloadItem = preload,
                )
            val orchestrator = createOrchestrator()

            runPlayQueue(orchestrator, queue)

            verify(exactly = 0) { delegate.setMediaItems(any(), any(), any()) }
            verify(exactly = 1) { delegate.addMediaItems(0, listOf(radioA)) }
            verify(exactly = 1) { delegate.addMediaItems(listOf(radioB)) }
        }

    private fun TestScope.createOrchestrator(
        filterAiContent: FilterAiContentUseCase? = null,
    ): QueuePlayOrchestrator =
        QueuePlayOrchestrator(
            queueHolder = queueHolder,
            scope = backgroundScope,
            dataStore = dataStore,
            delegate = delegate,
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            database = database,
            loadAiContentFilterPolicy = loadAiPolicy,
            filterAiContent = filterAiContent,
            dislikeStore = dislikeStore,
        )

    private fun TestScope.runPlayQueue(
        orchestrator: QueuePlayOrchestrator,
        queue: Queue,
    ) {
        orchestrator.playQueue(queue, playWhenReady = true)
        advanceUntilIdle()
    }

    private fun stubPreferences(
        hideExplicit: Boolean = false,
        hideVideo: Boolean = false,
        autoLoadMore: Boolean = false,
    ) {
        every { PreferenceStore.get<Boolean>(HideExplicitKey) } returns hideExplicit
        every { PreferenceStore.get<Boolean>(HideVideoKey) } returns hideVideo
        every { PreferenceStore.get<Boolean>(PermanentShuffleKey) } returns false
        every { PreferenceStore.get<Boolean>(AutoLoadMoreKey) } returns autoLoadMore
    }

    private fun mediaMetadata(
        id: String,
        title: String = id,
        explicit: Boolean = false,
        isVideo: Boolean = false,
        artistId: String = "artist-$id",
    ): MediaMetadata =
        MediaMetadata(
            id = id,
            title = title,
            artists = listOf(MediaMetadata.Artist(id = artistId, name = "Artist $id")),
            duration = 180,
            explicit = explicit,
            isMusicVideo = isVideo,
        )

    private fun mediaItem(
        id: String,
        title: String = id,
        explicit: Boolean = false,
        isVideo: Boolean = false,
        artistId: String = "artist-$id",
    ): MediaItem {
        val metadata =
            mediaMetadata(
                id = id,
                title = title,
                explicit = explicit,
                isVideo = isVideo,
                artistId = artistId,
            )
        val builder =
            MediaItem
                .Builder()
                .setMediaId(id)
                .setUri(id)
                .setTag(metadata)
        if (isVideo) {
            val extras = mockk<Bundle>()
            every { extras.getBoolean(ExtraIsMusicVideo, false) } returns true
            builder.setMediaMetadata(CommonMediaMetadata.Builder().setExtras(extras).build())
        }
        return builder.build()
    }

    private class FakeQueue(
        private val rawStatus: Queue.Status,
        override val preloadItem: MediaMetadata? = null,
        private val automaticStream: Boolean = false,
    ) : Queue {
        override suspend fun getInitialStatus(): Queue.Status = rawStatus

        override fun hasNextPage(): Boolean = false

        override suspend fun nextPage(): List<MediaItem> = emptyList()

        override val isAutomaticStream: Boolean
            get() = automaticStream
    }
}
