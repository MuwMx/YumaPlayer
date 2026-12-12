/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.home.feed

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import re.muwmix.yuma.aicontentfilter.AiContentFilterPolicy
import re.muwmix.yuma.aicontentfilter.FilterAiContentUseCase
import re.muwmix.yuma.aicontentfilter.LoadAiContentFilterPolicyUseCase
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.home.FilterCommunityPreviewsUseCase
import re.muwmix.yuma.home.LoadCommunityPlaylistPreviewsUseCase
import re.muwmix.yuma.home.PrepareCommunityHomePageUseCase
import re.muwmix.yuma.home.PreparedCommunityHomePage
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.BrowseEndpoint
import re.muwmix.yuma.innertube.pages.HomePage
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.get
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

class HomeFeedCoordinatorTest {

    private val context: Context = mockk(relaxed = true)
    private val database: MusicDatabase = mockk(relaxed = true)
    private val loadAiPolicy: LoadAiContentFilterPolicyUseCase = mockk()
    private val filterAiContent: FilterAiContentUseCase = FilterAiContentUseCase()
    private val prepareCommunityUseCase: PrepareCommunityHomePageUseCase = mockk(relaxed = true)
    private val loadCommunityUseCase: LoadCommunityPlaylistPreviewsUseCase = mockk(relaxed = true)
    private val filterCommunityUseCase: FilterCommunityPreviewsUseCase = mockk(relaxed = true)

    private lateinit var coordinator: HomeFeedCoordinator

    @Before
    fun setUp() {
        mockkObject(YouTube)
        mockkStatic("re.muwmix.yuma.utils.DataStoreKt")

        every { context.dataStore.data } returns flowOf(emptyPreferences())
        every { any<DataStore<Preferences>>().get<Any>(any(), any()) } answers { thirdArg() }
        coEvery { loadAiPolicy() } returns AiContentFilterPolicy.Disabled

        coordinator = HomeFeedCoordinator(
            context = context,
            database = database,
            loadAiContentFilterPolicy = loadAiPolicy,
            filterAiContent = filterAiContent,
            prepareCommunityHomePage = prepareCommunityUseCase,
            loadCommunityPlaylistPreviews = loadCommunityUseCase,
            filterCommunityPreviews = filterCommunityUseCase,
        )
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun initialHome_appliesHomePage_withoutTriggeringCallback() = runBlocking {
        val callbackInvoked = AtomicBoolean(false)
        val scope = CoroutineScope(Dispatchers.Default + Job())

        try {
            coordinator.bind(scope) {
                callbackInvoked.set(true)
            }

            val testSection = HomePage.Section(
                title = "Test Section",
                label = null,
                thumbnail = null,
                endpoint = null,
                items = emptyList(),
            )
            val testPage = HomePage(chips = null, sections = listOf(testSection))
            every { prepareCommunityUseCase(testPage, allowStructuralFallback = true) } returns
                PreparedCommunityHomePage(homePage = testPage, communitySection = null)

            coordinator.applyInitialHome(testPage)

            assertEquals(testPage, coordinator.homePage.value)
            assertNull(coordinator.communitySection.value)
            assertFalse(callbackInvoked.get())
        } finally {
            scope.coroutineContext[Job]?.cancelAndJoin()
        }
    }

    @Test
    fun toggleChip_selectThenDeselect_restoresPreviousHomePageAndCommunity() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job())

        try {
            val initialCommunity = HomePage.Section(
                title = "Initial Community",
                label = null,
                thumbnail = null,
                endpoint = null,
                items = emptyList(),
            )
            val initialPage = HomePage(
                chips = null,
                sections = listOf(
                    HomePage.Section(
                        title = "Initial Section",
                        label = null,
                        thumbnail = null,
                        endpoint = null,
                        items = emptyList(),
                    ),
                ),
            )

            every { prepareCommunityUseCase(initialPage, allowStructuralFallback = true) } returns
                PreparedCommunityHomePage(homePage = initialPage, communitySection = initialCommunity)

            coordinator.applyInitialHome(initialPage)
            assertEquals(initialPage, coordinator.homePage.value)
            assertEquals(initialCommunity, coordinator.communitySection.value)

            val chip = HomePage.Chip(
                title = "Relax",
                endpoint = BrowseEndpoint(browseId = "FE_relax", params = "relax_params"),
                deselectEndPoint = null,
            )
            val chipSection = HomePage.Section(
                title = "Relaxing Music",
                label = null,
                thumbnail = null,
                endpoint = null,
                items = emptyList(),
            )
            val chipPage = HomePage(chips = null, sections = listOf(chipSection))

            coEvery { YouTube.home(params = "relax_params") } returns Result.success(chipPage)
            every { prepareCommunityUseCase(any(), allowStructuralFallback = false) } returns
                PreparedCommunityHomePage(homePage = chipPage, communitySection = null)

            val chipSelectedDeferred = CompletableDeferred<Unit>()
            var deselectionCallbackInvoked = false

            coordinator.bind(scope) {
                if (coordinator.selectedChip.value == chip) {
                    chipSelectedDeferred.complete(Unit)
                } else if (coordinator.selectedChip.value == null) {
                    deselectionCallbackInvoked = true
                }
            }

            // 1. Select chip
            coordinator.toggleChip(chip)
            chipSelectedDeferred.await()

            assertEquals(chip, coordinator.selectedChip.value)
            assertEquals(chipPage, coordinator.homePage.value)
            assertNull(coordinator.communitySection.value)

            // 2. Deselect chip (synchronous restore)
            coordinator.toggleChip(chip)

            assertNull(coordinator.selectedChip.value)
            assertEquals(initialPage, coordinator.homePage.value)
            assertEquals(initialCommunity, coordinator.communitySection.value)
            assertTrue(deselectionCallbackInvoked)
        } finally {
            scope.coroutineContext[Job]?.cancelAndJoin()
        }
    }

    @Test
    fun updateCommunitySection_stalePreviewRejectedOnRapidUpdate() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job())

        try {
            val card1 = HomePage.Section.FeaturedCard(
                id = "c1",
                title = "Card 1",
                subtitle = null,
                thumbnail = null,
                endpoint = null,
                playEndpoint = null,
                shuffleEndpoint = null,
                radioEndpoint = null,
                itemIds = emptyList(),
            )
            val card2 = HomePage.Section.FeaturedCard(
                id = "c2",
                title = "Card 2",
                subtitle = null,
                thumbnail = null,
                endpoint = null,
                playEndpoint = null,
                shuffleEndpoint = null,
                radioEndpoint = null,
                itemIds = emptyList(),
            )
            val section1 = HomePage.Section(
                title = "Community 1",
                label = null,
                thumbnail = null,
                endpoint = null,
                items = emptyList(),
                featuredCards = listOf(card1),
            )
            val section2 = HomePage.Section(
                title = "Community 2",
                label = null,
                thumbnail = null,
                endpoint = null,
                items = emptyList(),
                featuredCards = listOf(card2),
            )

            val section1LoadStarted = CompletableDeferred<Unit>()
            val section1Proceed = CompletableDeferred<Unit>()
            val section2EnrichedDeferred = CompletableDeferred<Unit>()

            coEvery { loadCommunityUseCase(section1) } coAnswers {
                section1LoadStarted.complete(Unit)
                section1Proceed.await()
                section1
            }
            coEvery { filterCommunityUseCase(section1) } returns
                section1.copy(title = "Stale Enriched Section 1")

            coEvery { loadCommunityUseCase(section2) } returns section2
            coEvery { filterCommunityUseCase(section2) } returns
                section2.copy(title = "Fresh Enriched Section 2")

            coordinator.bind(scope) {
                if (coordinator.communitySection.value?.title == "Fresh Enriched Section 2") {
                    section2EnrichedDeferred.complete(Unit)
                }
            }

            // Launch generation 1
            coordinator.updateCommunitySection(section1)
            section1LoadStarted.await()

            // Launch generation 2 (rapid switch cancels and supersedes gen 1)
            coordinator.updateCommunitySection(section2)

            // Let generation 1 proceed in background
            section1Proceed.complete(Unit)

            // Wait for generation 2 enrichment to complete
            section2EnrichedDeferred.await()

            assertEquals("Fresh Enriched Section 2", coordinator.communitySection.value?.title)
            assertEquals("c2", coordinator.communitySection.value?.featuredCards?.firstOrNull()?.id)
        } finally {
            scope.coroutineContext[Job]?.cancelAndJoin()
        }
    }

    @Test
    fun delayedPagination_acrossClear_doesNotAppendToClearedFeed() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job())

        try {
            coordinator.bind(scope)

            val initialSection = HomePage.Section(
                title = "Initial Section",
                label = null,
                thumbnail = null,
                endpoint = null,
                items = emptyList(),
            )
            val initialPage = HomePage(chips = null, sections = listOf(initialSection), continuation = "cont_1")
            every { prepareCommunityUseCase(initialPage, allowStructuralFallback = true) } returns
                PreparedCommunityHomePage(homePage = initialPage, communitySection = null)

            coordinator.applyInitialHome(initialPage)
            assertEquals(initialPage, coordinator.homePage.value)

            val paginationStarted = CompletableDeferred<Unit>()
            val paginationRelease = CompletableDeferred<Unit>()
            val pagedSection = HomePage.Section(
                title = "Paged Section",
                label = null,
                thumbnail = null,
                endpoint = null,
                items = emptyList(),
            )
            val pagedPage = HomePage(chips = null, sections = listOf(pagedSection))

            coEvery { YouTube.home(continuation = "cont_1") } coAnswers {
                paginationStarted.complete(Unit)
                paginationRelease.await()
                Result.success(pagedPage)
            }
            every { prepareCommunityUseCase(pagedPage, any()) } returns
                PreparedCommunityHomePage(homePage = pagedPage, communitySection = null)

            coordinator.loadMoreItems("cont_1")
            paginationStarted.await()

            coordinator.clear()
            assertNull(coordinator.homePage.value)

            paginationRelease.complete(Unit)

            kotlinx.coroutines.delay(50)
            assertNull(coordinator.homePage.value)
            assertFalse(coordinator.isLoadingMore.value)
        } finally {
            scope.coroutineContext[Job]?.cancelAndJoin()
        }
    }

    @Test
    fun prefetchCommunitySectionIfNeeded_loadsOneContinuation_whenCommunityMissing() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job())

        try {
            val bufferUpdated = CompletableDeferred<Unit>()
            coordinator.bind(scope) {
                if (coordinator.homePage.value?.continuation == "cont_3") {
                    bufferUpdated.complete(Unit)
                }
            }

            val initialSection = HomePage.Section(
                title = "Initial Section",
                label = null,
                thumbnail = null,
                endpoint = null,
                items = emptyList(),
            )
            val initialPage = HomePage(chips = null, sections = listOf(initialSection), continuation = "cont_1")
            every { prepareCommunityUseCase(initialPage, allowStructuralFallback = true) } returns
                PreparedCommunityHomePage(homePage = initialPage, communitySection = null)

            val communitySection = HomePage.Section(
                title = "From the community",
                label = null,
                thumbnail = null,
                endpoint = null,
                items = emptyList(),
            )
            val pagedPage = HomePage(chips = null, sections = listOf(communitySection), continuation = "cont_2")
            coEvery { YouTube.home(continuation = "cont_1") } returns Result.success(pagedPage)
            every { prepareCommunityUseCase(pagedPage, allowStructuralFallback = true) } returns
                PreparedCommunityHomePage(
                    homePage = pagedPage.copy(sections = emptyList()),
                    communitySection = communitySection,
                )

            val bufferSection = HomePage.Section(
                title = "Buffer Section",
                label = null,
                thumbnail = null,
                endpoint = null,
                items = emptyList(),
            )
            val bufferPage = HomePage(chips = null, sections = listOf(bufferSection), continuation = "cont_3")
            coEvery { YouTube.home(continuation = "cont_2") } returns Result.success(bufferPage)
            every { prepareCommunityUseCase(bufferPage, allowStructuralFallback = false) } returns
                PreparedCommunityHomePage(homePage = bufferPage, communitySection = null)

            coordinator.applyInitialHome(initialPage)
            coordinator.prefetchCommunitySectionIfNeeded()

            bufferUpdated.await()
            kotlinx.coroutines.delay(50)
            assertEquals(communitySection, coordinator.communitySection.value)
            assertEquals("cont_3", coordinator.homePage.value?.continuation)
            assertEquals(listOf(initialSection, bufferSection), coordinator.homePage.value?.sections)
            assertFalse(coordinator.isLoadingMore.value)
        } finally {
            scope.coroutineContext[Job]?.cancelAndJoin()
        }
    }

    @Test
    fun prefetchCommunitySectionIfNeeded_scansMultipleContinuations_untilCommunityFound() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job())

        try {
            val communityUpdated = CompletableDeferred<Unit>()
            coordinator.bind(scope) {
                if (coordinator.communitySection.value != null) {
                    communityUpdated.complete(Unit)
                }
            }

            val initialSection = HomePage.Section(
                title = "Initial Section",
                label = null,
                thumbnail = null,
                endpoint = null,
                items = emptyList(),
            )
            val initialPage = HomePage(chips = null, sections = listOf(initialSection), continuation = "cont_1")
            every { prepareCommunityUseCase(initialPage, allowStructuralFallback = true) } returns
                PreparedCommunityHomePage(homePage = initialPage, communitySection = null)

            val middleSection = HomePage.Section(
                title = "Middle Section",
                label = null,
                thumbnail = null,
                endpoint = null,
                items = emptyList(),
            )
            val page1 = HomePage(chips = null, sections = listOf(middleSection), continuation = "cont_2")
            coEvery { YouTube.home(continuation = "cont_1") } returns Result.success(page1)
            every { prepareCommunityUseCase(page1, allowStructuralFallback = true) } returns
                PreparedCommunityHomePage(homePage = page1, communitySection = null)

            val communitySection = HomePage.Section(
                title = "From the community",
                label = null,
                thumbnail = null,
                endpoint = null,
                items = emptyList(),
            )
            val page2 = HomePage(chips = null, sections = listOf(communitySection), continuation = "cont_3")
            coEvery { YouTube.home(continuation = "cont_2") } returns Result.success(page2)
            every { prepareCommunityUseCase(page2, allowStructuralFallback = true) } returns
                PreparedCommunityHomePage(
                    homePage = page2.copy(sections = emptyList()),
                    communitySection = communitySection,
                )

            coordinator.applyInitialHome(initialPage)
            coordinator.prefetchCommunitySectionIfNeeded()

            communityUpdated.await()
            assertEquals(communitySection, coordinator.communitySection.value)
            assertEquals("cont_3", coordinator.homePage.value?.continuation)
            assertEquals(listOf(initialSection, middleSection), coordinator.homePage.value?.sections)
            assertFalse(coordinator.isLoadingMore.value)
        } finally {
            scope.coroutineContext[Job]?.cancelAndJoin()
        }
    }

    @Test
    fun prefetchCommunitySectionIfNeeded_failsOpenSilently_onContinuationError() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job())

        try {
            coordinator.bind(scope)

            val initialSection = HomePage.Section(
                title = "Initial Section",
                label = null,
                thumbnail = null,
                endpoint = null,
                items = emptyList(),
            )
            val initialPage = HomePage(chips = null, sections = listOf(initialSection), continuation = "cont_err")
            every { prepareCommunityUseCase(initialPage, allowStructuralFallback = true) } returns
                PreparedCommunityHomePage(homePage = initialPage, communitySection = null)

            val requestStarted = CompletableDeferred<Unit>()
            coEvery { YouTube.home(continuation = "cont_err") } coAnswers {
                requestStarted.complete(Unit)
                Result.failure(RuntimeException("network error"))
            }

            coordinator.applyInitialHome(initialPage)
            coordinator.prefetchCommunitySectionIfNeeded()

            requestStarted.await()
            kotlinx.coroutines.delay(50)

            assertNull(coordinator.communitySection.value)
            assertEquals(initialPage, coordinator.homePage.value)
            assertFalse(coordinator.isLoadingMore.value)
        } finally {
            scope.coroutineContext[Job]?.cancelAndJoin()
        }
    }
}
