/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.home.feed

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.aicontentfilter.FilterAiContentUseCase
import re.muwmix.yuma.aicontentfilter.LoadAiContentFilterPolicyUseCase
import re.muwmix.yuma.constants.HideExplicitKey
import re.muwmix.yuma.constants.HideVideoKey
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.extensions.filterBlockedArtists
import re.muwmix.yuma.home.FilterCommunityPreviewsUseCase
import re.muwmix.yuma.home.LoadCommunityPlaylistPreviewsUseCase
import re.muwmix.yuma.home.PrepareCommunityHomePageUseCase
import re.muwmix.yuma.home.PreparedCommunityHomePage
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.filterExplicit
import re.muwmix.yuma.innertube.models.filterVideo
import re.muwmix.yuma.innertube.pages.HomePage
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.get
import re.muwmix.yuma.utils.reportException
import timber.log.Timber
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

class HomeFeedCoordinator
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val database: MusicDatabase,
        private val loadAiContentFilterPolicy: LoadAiContentFilterPolicyUseCase,
        private val filterAiContent: FilterAiContentUseCase,
        private val prepareCommunityHomePage: PrepareCommunityHomePageUseCase,
        private val loadCommunityPlaylistPreviews: LoadCommunityPlaylistPreviewsUseCase,
        private val filterCommunityPreviews: FilterCommunityPreviewsUseCase,
        private val feedCache: HomeFeedCache = HomeFeedCache(context),
    ) {
        private val _homePage = MutableStateFlow<HomePage?>(null)
        val homePage: StateFlow<HomePage?> = _homePage.asStateFlow()

        private val _communitySection = MutableStateFlow<HomePage.Section?>(null)
        val communitySection: StateFlow<HomePage.Section?> = _communitySection.asStateFlow()

        private val _selectedChip = MutableStateFlow<HomePage.Chip?>(null)
        val selectedChip: StateFlow<HomePage.Chip?> = _selectedChip.asStateFlow()

        private val _isLoadingMore = MutableStateFlow(false)
        val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

        private val previousHomePage = MutableStateFlow<HomePage?>(null)
        private val previousCommunitySection = MutableStateFlow<HomePage.Section?>(null)
        private val communityPreviewGeneration = AtomicLong(0L)
        private val feedDataGeneration = AtomicLong(0L)
        private var communityPreviewJob: Job? = null
        private var chipLoadJob: Job? = null
        private var paginationJob: Job? = null

        private var boundScope: CoroutineScope? = null
        private var onItemsUpdatedCallback: (() -> Unit)? = null

        fun bind(
            scope: CoroutineScope,
            onItemsUpdated: () -> Unit = {},
        ) {
            this.boundScope = scope
            this.onItemsUpdatedCallback = onItemsUpdated
            scope.coroutineContext[Job]?.invokeOnCompletion {
                if (boundScope == scope) {
                    boundScope = null
                    onItemsUpdatedCallback = null
                    communityPreviewJob = null
                    chipLoadJob = null
                    paginationJob = null
                }
            }
        }

        fun prepareInitialHome(page: HomePage): PreparedCommunityHomePage =
            prepareCommunityHomePage(page, allowStructuralFallback = true)

        fun publishPreparedInitialHome(prepared: PreparedCommunityHomePage) {
            feedDataGeneration.incrementAndGet()
            _homePage.value = prepared.homePage
            updateCommunitySection(prepared.communitySection)
        }

        fun applyInitialHome(page: HomePage) {
            val prepared = prepareInitialHome(page)
            publishPreparedInitialHome(prepared)
        }

        fun onInitialHomeFailure() {
            updateCommunitySection(null)
        }

        fun clear() {
            feedDataGeneration.incrementAndGet()
            communityPreviewGeneration.incrementAndGet()
            communityPreviewJob?.cancel()
            communityPreviewJob = null
            chipLoadJob?.cancel()
            chipLoadJob = null
            paginationJob?.cancel()
            paginationJob = null
            _homePage.value = null
            _communitySection.value = null
            _selectedChip.value = null
            previousHomePage.value = null
            previousCommunitySection.value = null
            _isLoadingMore.value = false
            onItemsUpdatedCallback?.invoke()
        }

        internal fun updateCommunitySection(section: HomePage.Section?) {
            val generation = communityPreviewGeneration.incrementAndGet()
            communityPreviewJob?.cancel()
            communityPreviewJob = null
            _communitySection.value = section
            if (section == null || section.featuredCards.all { card -> card.itemIds.isNotEmpty() }) return

            val scope = boundScope ?: return
            communityPreviewJob =
                scope.launch(Dispatchers.IO) {
                    try {
                        val enrichedSection =
                            filterCommunityPreviews(
                                loadCommunityPlaylistPreviews(section),
                            )
                        if (communityPreviewGeneration.get() == generation) {
                            _communitySection.value = enrichedSection
                            onItemsUpdatedCallback?.invoke()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        reportException(e)
                    }
                }
        }

        fun toggleChip(chip: HomePage.Chip?) {
            Timber.tag("HomeDebug").d(
                "toggleChip clicked: title=%s, hasParams=%b",
                chip?.title,
                !chip?.endpoint?.params.isNullOrBlank(),
            )
            chipLoadJob?.cancel()
            if (chip == null || chip == selectedChip.value && previousHomePage.value != null) {
                Timber.tag("HomeDebug").d("toggleChip deselected, restoring previous homePage")
                feedDataGeneration.incrementAndGet()
                paginationJob?.cancel()
                paginationJob = null
                _isLoadingMore.value = false
                _homePage.value = previousHomePage.value
                updateCommunitySection(previousCommunitySection.value)
                previousHomePage.value = null
                previousCommunitySection.value = null
                _selectedChip.value = null
                onItemsUpdatedCallback?.invoke()
                return
            }

            if (selectedChip.value == null) {
                previousHomePage.value = homePage.value
                previousCommunitySection.value = communitySection.value
            }

            val scope = boundScope ?: return
            val chipGeneration = feedDataGeneration.incrementAndGet()
            paginationJob?.cancel()
            paginationJob = null
            _isLoadingMore.value = false
            chipLoadJob =
                scope.launch(Dispatchers.IO) {
                    loadHome(chipParams = chip.endpoint?.params)
                        .onSuccess { nextSections ->
                            if (chipGeneration != feedDataGeneration.get()) return@onSuccess
                            Timber.tag("HomeDebug").d(
                                "toggleChip SUCCESS: loaded %d sections: %s",
                                nextSections.sections.size,
                                nextSections.sections.map { it.title },
                            )
                            if (nextSections.sections.isEmpty()) {
                                Timber.tag("HomeDebug").w("toggleChip returned empty sections, ignoring")
                                if (selectedChip.value == null) {
                                    previousHomePage.value = null
                                    previousCommunitySection.value = null
                                }
                                return@onSuccess
                            }
                            _selectedChip.value = chip
                            val filteredPage = nextSections.copy(chips = homePage.value?.chips)
                            val prepared = prepareCommunityHomePage(filteredPage, allowStructuralFallback = false)
                            _homePage.value = prepared.homePage
                            updateCommunitySection(prepared.communitySection)
                            onItemsUpdatedCallback?.invoke()
                        }.onFailure {
                            if (chipGeneration != feedDataGeneration.get()) return@onFailure
                            Timber.tag("HomeDebug").e(it, "toggleChip FAILED")
                            reportException(it)
                            if (selectedChip.value == null) {
                                previousHomePage.value = null
                                previousCommunitySection.value = null
                            }
                        }
                }
        }

        fun prefetchCommunitySectionIfNeeded() {
            val initialContinuation = _homePage.value?.continuation ?: return

            val scope = boundScope ?: return
            if (!_isLoadingMore.compareAndSet(expect = false, update = true)) return

            val paginationGeneration = feedDataGeneration.get()
            paginationJob?.cancel()
            lateinit var currentJob: Job
            currentJob =
                scope.launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
                    try {
                        prefetchPages(
                            initialContinuation = initialContinuation,
                            paginationGeneration = paginationGeneration,
                            bufferPages = DEFAULT_BUFFER_PAGES,
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.tag("HomeDebug").w(e, "prefetchCommunitySectionIfNeeded failed")
                    } finally {
                        if (paginationJob === currentJob && paginationGeneration == feedDataGeneration.get()) {
                            _isLoadingMore.value = false
                        }
                    }
                }
            paginationJob = currentJob
            currentJob.start()
        }

        fun loadMoreItems(continuation: String?) {
            if (continuation == null) return

            val scope = boundScope ?: return
            if (!_isLoadingMore.compareAndSet(expect = false, update = true)) return

            val paginationGeneration = feedDataGeneration.get()
            lateinit var currentJob: Job
            currentJob =
                scope.launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
                    try {
                        val nextContinuation =
                            fetchAndAppendContinuation(
                                continuation = continuation,
                                paginationGeneration = paginationGeneration,
                            )
                        if (nextContinuation != null) {
                            prefetchPages(
                                initialContinuation = nextContinuation,
                                paginationGeneration = paginationGeneration,
                                bufferPages = DEFAULT_BUFFER_PAGES,
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.tag("HomeDebug").w(e, "loadMoreItems failed")
                    } finally {
                        if (paginationJob === currentJob && paginationGeneration == feedDataGeneration.get()) {
                            _isLoadingMore.value = false
                        }
                    }
                }
            paginationJob = currentJob
            currentJob.start()
        }

        private suspend fun prefetchPages(
            initialContinuation: String,
            paginationGeneration: Long,
            bufferPages: Int,
        ) {
            var nextContinuation: String? = initialContinuation
            var fetchedPages = 0
            while (nextContinuation != null) {
                val needsBuffer = fetchedPages < bufferPages
                val needsCommunityScan =
                    _communitySection.value == null &&
                        _selectedChip.value == null &&
                        fetchedPages < MAX_COMMUNITY_PREFETCH_PAGES
                if (!needsBuffer && !needsCommunityScan) break
                if (paginationGeneration != feedDataGeneration.get()) return
                nextContinuation =
                    fetchAndAppendContinuation(
                        continuation = nextContinuation,
                        paginationGeneration = paginationGeneration,
                    )
                fetchedPages++
            }
        }

        private suspend fun fetchAndAppendContinuation(
            continuation: String,
            paginationGeneration: Long,
        ): String? {
            val nextSections = loadMore(continuation).getOrNull() ?: return null
            if (paginationGeneration != feedDataGeneration.get()) return null
            val prepared =
                prepareCommunityHomePage(
                    homePage = nextSections,
                    allowStructuralFallback = _communitySection.value == null,
                )
            if (paginationGeneration != feedDataGeneration.get()) return null
            if (_communitySection.value == null && prepared.communitySection != null) {
                updateCommunitySection(prepared.communitySection)
            }
            val updatedHomePage =
                nextSections.copy(
                    chips = homePage.value?.chips,
                    sections = homePage.value?.sections.orEmpty() + prepared.homePage.sections,
                )
            _homePage.value = updatedHomePage
            if (_selectedChip.value == null) {
                feedCache.saveHomePage(updatedHomePage)
            }
            onItemsUpdatedCallback?.invoke()
            return nextSections.continuation
        }

        private companion object {
            const val DEFAULT_BUFFER_PAGES = 2
            const val MAX_COMMUNITY_PREFETCH_PAGES = 4
        }

        suspend fun loadHome(chipParams: String? = null): Result<HomePage> =
            withContext(Dispatchers.IO) {
                val result =
                    if (chipParams != null) {
                        YouTube.home(params = chipParams)
                    } else {
                        YouTube.home()
                    }
                result.map { page ->
                    val filtered = filterHomePageSections(page, filterChips = true)
                    Timber.tag("HomeDebug").d(
                        "loadHome(params=%s): sections=%s, chips=%s",
                        chipParams,
                        filtered.sections.map { it.title },
                        filtered.chips?.map { "${it.title}(hasParams=${!it.endpoint?.params.isNullOrBlank()})" },
                    )
                    filtered
                }.onFailure {
                    Timber.tag("HomeDebug").e(it, "loadHome(params=%s) FAILED", chipParams)
                }
            }

        private suspend fun loadMore(continuation: String): Result<HomePage> =
            withContext(Dispatchers.IO) {
                YouTube.home(continuation = continuation).map { page ->
                    filterHomePageSections(page, filterChips = false)
                }
            }

        private fun filterHomeChips(chips: List<HomePage.Chip>?): List<HomePage.Chip>? =
            chips?.filterNot {
                it.title.contains("podcasts", ignoreCase = true)
            }

        private suspend fun filterHomePageSections(
            page: HomePage,
            filterChips: Boolean,
        ): HomePage {
            val hideExplicit = context.dataStore.get(HideExplicitKey, false)
            val hideVideo = context.dataStore.get(HideVideoKey, false)
            val blockedArtistIds = database.getBlockedArtistIds().toSet()
            val aiContentFilterPolicy = loadAiContentFilterPolicy()

            return page.copy(
                chips = if (filterChips) filterHomeChips(page.chips) else page.chips,
                sections =
                    page.sections.map { section ->
                        section.copy(
                            items =
                                filterAiContent(
                                    section.items
                                        .filterExplicit(hideExplicit)
                                        .filterVideo(hideVideo)
                                        .filterBlockedArtists(blockedArtistIds),
                                    aiContentFilterPolicy,
                                ),
                        )
                    },
            )
        }
    }
