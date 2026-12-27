/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.lyrics

import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.util.LruCache
import androidx.datastore.preferences.core.Preferences
import dagger.hilt.android.qualifiers.ApplicationContext
import re.muwmix.yuma.lyrics.parsing.LrcParser
import re.muwmix.yuma.lyrics.providers.BetterLyricsProvider
import re.muwmix.yuma.lyrics.providers.KuGouLyricsProvider
import re.muwmix.yuma.lyrics.providers.LrcLibLyricsProvider
import re.muwmix.yuma.lyrics.providers.SimpMusicLyricsProvider
import re.muwmix.yuma.lyrics.providers.UnisonLyricsProvider
import re.muwmix.yuma.lyrics.providers.YouLyPlusLyricsProvider
import re.muwmix.yuma.lyrics.providers.YouTubeLyricsProvider
import re.muwmix.yuma.lyrics.providers.YouTubeSubtitleLyricsProvider
import re.muwmix.yuma.network.SharedHttpClients
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import re.muwmix.yuma.betterlyrics.BetterLyrics
import re.muwmix.yuma.betterlyrics.BetterLyricsTransientException
import re.muwmix.yuma.constants.EnableBetterLyricsKey
import re.muwmix.yuma.constants.EnableKugouKey
import re.muwmix.yuma.constants.EnableLrcLibKey
import re.muwmix.yuma.constants.EnableSimpMusicLyricsKey
import re.muwmix.yuma.constants.EnableUnisonLyricsKey
import re.muwmix.yuma.constants.EnableYouLyPlusLyricsKey
import re.muwmix.yuma.constants.LyricsProviderOrderKey
import re.muwmix.yuma.constants.PreferredLyricsProvider
import re.muwmix.yuma.constants.deserializeLyricsProviderOrder
import re.muwmix.yuma.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.utils.GlobalLog
import re.muwmix.yuma.utils.NetworkConnectivityObserver
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.reportException
import okhttp3.Credentials
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.IOException
import java.net.Proxy
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LyricsHelper
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val networkConnectivity: NetworkConnectivityObserver,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        init {
            scope.launch {
                val preferences = context.dataStore.data.first()
                SharedLyricsEngine.update(preferences)
            }
        }

        private val baseProviders =
            listOf(
                BetterLyricsProvider,
                YouLyPlusLyricsProvider,
                LrcLibLyricsProvider,
                KuGouLyricsProvider,
                SimpMusicLyricsProvider,
                UnisonLyricsProvider,
                YouTubeSubtitleLyricsProvider,
                YouTubeLyricsProvider,
            )

        private val providerPreferenceKeys: Map<LyricsProvider, Preferences.Key<Boolean>> =
            mapOf(
                BetterLyricsProvider to EnableBetterLyricsKey,
                YouLyPlusLyricsProvider to EnableYouLyPlusLyricsKey,
                LrcLibLyricsProvider to EnableLrcLibKey,
                KuGouLyricsProvider to EnableKugouKey,
                SimpMusicLyricsProvider to EnableSimpMusicLyricsKey,
                UnisonLyricsProvider to EnableUnisonLyricsKey,
            )

        private val cacheLock = Any()
        private var cacheGeneration = 0L
        private val cache = object : LruCache<RequestKey, CachedResults>(SEARCH_CACHE_BYTES) {
            override fun sizeOf(key: RequestKey, value: CachedResults): Int =
                value.results.sumOf { it.lyrics.length.toLong() * 2L }
                    .coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
        }
        private val singleLyricsCache = object : LruCache<RequestKey, String>(SINGLE_CACHE_BYTES) {
            override fun sizeOf(key: RequestKey, value: String): Int =
                (value.length.toLong() * 2L).coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
        }
        private val negativeCache = LruCache<RequestKey, Long>(NEGATIVE_CACHE_MAX_ENTRIES)
        private val inFlight = mutableMapOf<RequestKey, InFlightEntry<String>>()
        private val allInFlight = mutableMapOf<RequestKey, AllLyricsInFlight>()
        private val providerPermits = Semaphore(MAX_CONCURRENT_PROVIDERS)

        suspend fun getLyrics(
            mediaMetadata: MediaMetadata,
            preferredProviderOnly: Boolean = false,
            forceRefresh: Boolean = false,
        ): String = withContext(Dispatchers.IO) {
            val ordered = orderedProviders()
            val providers = if (preferredProviderOnly) ordered.take(1) else ordered
            val request = RequestKey(
                mediaMetadata.id,
                mediaMetadata.title,
                mediaMetadata.artists.joinToString { it.name },
                mediaMetadata.album?.title,
                mediaMetadata.duration,
                providers.map { it.name },
            )
            if (forceRefresh) invalidateCache(request)
            getOrFetchLyrics(request, providers)
        }

        private suspend fun getOrFetchLyrics(
            request: RequestKey,
            providers: List<LyricsProvider>,
        ): String {
            while (true) {
                currentCoroutineContext().ensureActive()
                val now = System.currentTimeMillis()
                val existing: InFlightEntry<String>?
                val entry: InFlightEntry<String>
                synchronized(cacheLock) {
                    singleLyricsCache.get(request)?.let { return it }
                    val missedAt = negativeCache.get(request)
                    if (missedAt != null) {
                        if (now - missedAt < NEGATIVE_CACHE_TTL_MS) {
                            return LYRICS_NOT_FOUND
                        } else {
                            negativeCache.remove(request)
                        }
                    }
                    val generation = cacheGeneration
                    existing = inFlight[request]
                    if (existing != null) {
                        existing.waiters.incrementAndGet()
                        entry = existing
                    } else {
                        entry = createSingleInFlight(request, providers, generation)
                        inFlight[request] = entry
                    }
                }
                if (existing == null) {
                    entry.job.start()
                }
                var decremented = false
                try {
                    return entry.job.await()
                } catch (e: CancellationException) {
                    withContext(NonCancellable) {
                        releaseWaiter(inFlight, request, entry)
                    }
                    decremented = true
                    currentCoroutineContext().ensureActive()
                    continue
                } finally {
                    if (!decremented) {
                        releaseWaiter(inFlight, request, entry)
                    }
                }
            }
        }

        private fun createSingleInFlight(
            request: RequestKey,
            providers: List<LyricsProvider>,
            generation: Long,
        ): InFlightEntry<String> {
            lateinit var entry: InFlightEntry<String>
            val job = scope.async(start = CoroutineStart.LAZY) {
                val online = isNetworkAvailable()
                val outcome = if (online) {
                    fetchPriorityLyrics(providers, request)
                } else {
                    PriorityLyricsOutcome(LYRICS_NOT_FOUND, isConfirmedMiss = false)
                }
                synchronized(cacheLock) {
                    if (generation == cacheGeneration) {
                        if (outcome.lyrics != LYRICS_NOT_FOUND) {
                            singleLyricsCache.put(request, outcome.lyrics)
                            negativeCache.remove(request)
                        } else if (online && outcome.isConfirmedMiss) {
                            negativeCache.put(request, System.currentTimeMillis())
                        }
                    }
                    if (inFlight[request] === entry) {
                        inFlight.remove(request)
                    }
                }
                outcome.lyrics
            }
            entry = InFlightEntry(job)
            job.invokeOnCompletion {
                synchronized(cacheLock) {
                    if (inFlight[request] === entry) {
                        inFlight.remove(request)
                    }
                }
            }
            return entry
        }

        private fun <T> releaseWaiter(
            map: MutableMap<RequestKey, InFlightEntry<T>>,
            request: RequestKey,
            entry: InFlightEntry<T>,
        ) {
            val shouldCancel = synchronized(cacheLock) {
                val remaining = entry.waiters.decrementAndGet()
                if (remaining <= 0) {
                    if (map[request] === entry) {
                        map.remove(request)
                    }
                    true
                } else {
                    false
                }
            }
            if (shouldCancel) {
                entry.job.cancel()
            }
        }

        suspend fun getAllLyrics(
            mediaId: String,
            songTitle: String,
            songArtists: String,
            songAlbum: String?,
            duration: Int,
            forceRefresh: Boolean = false,
            callback: (LyricsResult) -> Unit,
        ): Unit = withContext(Dispatchers.IO) {
            val providers = orderedProviders()
            val request = RequestKey(
                mediaId, songTitle, songArtists, songAlbum, duration, providers.map { it.name },
            )
            if (forceRefresh) invalidateCache(request)
            while (true) {
                currentCoroutineContext().ensureActive()
                val now = System.currentTimeMillis()
                val existing: AllLyricsInFlight?
                var entry: AllLyricsInFlight? = null
                var subscription: WaiterSubscription? = null
                val cached: CachedResults?
                var isNegativeHit = false
                synchronized(cacheLock) {
                    cached = cache.get(request)?.takeIf { SystemClock.elapsedRealtime() < it.expiresAt }
                    if (cached != null) {
                        existing = null
                    } else {
                        val missedAt = if (!forceRefresh) negativeCache.get(request) else null
                        if (missedAt != null && now - missedAt < NEGATIVE_CACHE_TTL_MS) {
                            isNegativeHit = true
                            existing = null
                        } else {
                            if (missedAt != null) negativeCache.remove(request)
                            val generation = cacheGeneration
                            existing = allInFlight[request]
                            val waiter = WaiterSubscription(callback)
                            if (existing != null) {
                                existing.waiters.incrementAndGet()
                                synchronized(existing.callbacksLock) {
                                    existing.callbacks.add(waiter)
                                }
                                entry = existing
                            } else {
                                val created = createAllInFlight(request, providers, generation)
                                synchronized(created.callbacksLock) {
                                    created.callbacks.add(waiter)
                                }
                                allInFlight[request] = created
                                entry = created
                            }
                            subscription = waiter
                        }
                    }
                }
                if (cached != null) {
                    cached.results.forEach(callback)
                    return@withContext
                }
                if (isNegativeHit) {
                    return@withContext
                }
                val activeEntry = entry ?: continue
                val activeSubscription = subscription ?: continue
                if (existing == null) {
                    activeEntry.job.start()
                }
                var decremented = false
                try {
                    activeSubscription.drainFrom(activeEntry)
                    activeEntry.job.await()
                    return@withContext
                } catch (e: CancellationException) {
                    withContext(NonCancellable) {
                        detachAndReleaseAllWaiter(request, activeEntry, activeSubscription)
                    }
                    decremented = true
                    currentCoroutineContext().ensureActive()
                    continue
                } finally {
                    if (!decremented) {
                        detachAndReleaseAllWaiter(request, activeEntry, activeSubscription)
                    }
                }
            }
        }

        private fun createAllInFlight(
            request: RequestKey,
            providers: List<LyricsProvider>,
            generation: Long,
        ): AllLyricsInFlight {
            lateinit var entry: AllLyricsInFlight
            val job = scope.async(start = CoroutineStart.LAZY) {
                val online = isNetworkAvailable()
                if (!online) return@async emptyList()
                val fetchResult = fetchAllLyricsResults(request, providers, entry)
                val sorted = fetchResult.results
                    .sortedWith(
                        compareByDescending<IndexedLyrics> { lyricsQuality(it.result.lyrics) }
                            .thenBy { it.index },
                    )
                    .map { it.result }
                synchronized(cacheLock) {
                    if (generation == cacheGeneration) {
                        if (sorted.isNotEmpty()) {
                            cache.put(
                                request,
                                CachedResults(
                                    sorted,
                                    SystemClock.elapsedRealtime() + SEARCH_CACHE_TTL_MS,
                                ),
                            )
                            negativeCache.remove(request)
                        } else if (online && !fetchResult.sawTransientFailure && providers.isNotEmpty()) {
                            negativeCache.put(request, System.currentTimeMillis())
                        }
                    }
                }
                sorted
            }
            entry = AllLyricsInFlight(job)
            job.invokeOnCompletion {
                synchronized(cacheLock) {
                    if (allInFlight[request] === entry) {
                        allInFlight.remove(request)
                    }
                }
            }
            return entry
        }

        private fun detachAndReleaseAllWaiter(
            request: RequestKey,
            entry: AllLyricsInFlight,
            subscription: WaiterSubscription,
        ) {
            subscription.active = false
            synchronized(entry.callbacksLock) {
                entry.callbacks.remove(subscription)
            }
            val shouldCancel = synchronized(cacheLock) {
                val remaining = entry.waiters.decrementAndGet()
                if (remaining <= 0) {
                    if (allInFlight[request] === entry) {
                        allInFlight.remove(request)
                    }
                    true
                } else {
                    false
                }
            }
            if (shouldCancel) {
                entry.job.cancel()
            }
        }

        private suspend fun fetchAllLyricsResults(
            request: RequestKey,
            providers: List<LyricsProvider>,
            inFlightEntry: AllLyricsInFlight,
        ): AllLyricsFetchResult {
            val results = mutableListOf<IndexedLyrics>()
            val sawTransientFailure = AtomicBoolean(false)
            coroutineScope {
                val channel = Channel<IndexedLyrics>(Channel.UNLIMITED)
                val producer = launch {
                    try {
                        supervisorScope {
                            providers.forEachIndexed { index, provider ->
                                launch {
                                    providerPermits.withPermit {
                                        try {
                                            val completed = withTimeoutOrNull(PROVIDER_TIMEOUT_MS) {
                                                provider.getAllLyrics(
                                                    request.mediaId,
                                                    request.title,
                                                    request.artists,
                                                    request.album,
                                                    request.duration,
                                                ) { lyrics ->
                                                    channel.trySend(IndexedLyrics(index, LyricsResult(provider.name, lyrics)))
                                                }
                                                currentCoroutineContext().ensureActive()
                                                true
                                            }
                                            if (completed == null) {
                                                logTimeout(provider)
                                                sawTransientFailure.set(true)
                                            }
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            if (classifyFailure(provider, e) is ProviderOutcome.TransientFailure) {
                                                sawTransientFailure.set(true)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } finally {
                        channel.close()
                    }
                }
                try {
                    for (result in channel) {
                        val normalized = withContext(Dispatchers.Default) {
                            LrcParser.lyricsOrNotFound(result.result.lyrics)
                        }
                        if (normalized == LYRICS_NOT_FOUND) continue
                        val entry = result.copy(result = result.result.copy(lyrics = normalized))
                        if (results.any { it.result == entry.result }) continue
                        results += entry
                        val targets = synchronized(inFlightEntry.callbacksLock) {
                            inFlightEntry.emitted.add(entry.result)
                            inFlightEntry.callbacks.toList()
                        }
                        targets.forEach { it.drainFrom(inFlightEntry) }
                    }
                } finally {
                    producer.cancel()
                    channel.cancel()
                }
            }
            return AllLyricsFetchResult(results, sawTransientFailure.get())
        }

        private suspend fun fetchPriorityLyrics(
            providers: List<LyricsProvider>,
            request: RequestKey,
        ): PriorityLyricsOutcome = supervisorScope {
            if (providers.isEmpty()) {
                return@supervisorScope PriorityLyricsOutcome(LYRICS_NOT_FOUND, isConfirmedMiss = false)
            }
            val pending = providers.mapIndexed { index, provider ->
                async(Dispatchers.IO) {
                    providerPermits.withPermit {
                        when (val outcome = fetchProviderLyrics(provider, request)) {
                            is ProviderOutcome.Found -> {
                                val candidate = withContext(Dispatchers.Default) {
                                    Candidate(index, outcome.lyrics, lyricsQuality(outcome.lyrics))
                                }
                                ProviderResult(outcome, candidate)
                            }
                            ProviderOutcome.ConfirmedMiss,
                            ProviderOutcome.TransientFailure,
                            -> ProviderResult(outcome, null)
                        }
                    }
                }
            }.toMutableList()
            val jobs = pending.toList()
            val completed = BooleanArray(providers.size)
            var best: Candidate? = null
            var sawTransientFailure = false
            var deadline = SystemClock.elapsedRealtime() + FETCH_TIMEOUT_MS
            try {
                while (pending.isNotEmpty()) {
                    val remaining = deadline - SystemClock.elapsedRealtime()
                    if (remaining <= 0L) break
                    val (finished, result) = withTimeoutOrNull(remaining) {
                        select<Pair<Deferred<ProviderResult>, ProviderResult>> {
                            pending.forEach { deferred ->
                                deferred.onAwait { deferred to it }
                            }
                        }
                    } ?: break
                    completed[jobs.indexOf(finished)] = true
                    pending.remove(finished)
                    when (result.outcome) {
                        ProviderOutcome.TransientFailure -> sawTransientFailure = true
                        ProviderOutcome.ConfirmedMiss -> Unit
                        is ProviderOutcome.Found -> {
                            val candidate = result.candidate ?: continue
                            val previous = best
                            if (previous == null || candidate.quality > previous.quality ||
                                (candidate.quality == previous.quality && candidate.index < previous.index)
                            ) {
                                best = candidate
                            }
                            val grace = if (best.quality == WORD_SYNCED_QUALITY) {
                                PROVIDER_PRIORITY_GRACE_MS
                            } else {
                                QUALITY_GRACE_MS
                            }
                            deadline = minOf(deadline, SystemClock.elapsedRealtime() + grace)
                        }
                    }
                    val selected = best
                    if (selected?.quality == WORD_SYNCED_QUALITY &&
                        (0 until selected.index).all { completed[it] }
                    ) break
                }
                val selected = best
                if (selected != null) {
                    PriorityLyricsOutcome(selected.lyrics, isConfirmedMiss = false)
                } else {
                    val allCompleted = completed.all { it }
                    PriorityLyricsOutcome(
                        lyrics = LYRICS_NOT_FOUND,
                        isConfirmedMiss = allCompleted && !sawTransientFailure,
                    )
                }
            } finally {
                jobs.forEach { it.cancel() }
            }
        }

        private suspend fun fetchProviderLyrics(
            provider: LyricsProvider,
            request: RequestKey,
        ): ProviderOutcome =
            try {
                val result = withTimeoutOrNull(PROVIDER_TIMEOUT_MS) {
                    provider.getLyrics(
                        request.mediaId, request.title, request.artists, request.album, request.duration,
                    ).also { currentCoroutineContext().ensureActive() }
                }
                if (result == null) {
                    logTimeout(provider)
                    ProviderOutcome.TransientFailure
                } else {
                    result.fold(
                        onSuccess = { lyrics ->
                            val normalized = withContext(Dispatchers.Default) {
                                LrcParser.lyricsOrNotFound(lyrics)
                            }
                            if (normalized != LYRICS_NOT_FOUND) {
                                ProviderOutcome.Found(normalized)
                            } else {
                                ProviderOutcome.ConfirmedMiss
                            }
                        },
                        onFailure = { error -> classifyFailure(provider, error) },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                classifyFailure(provider, e)
            }

        private fun classifyFailure(
            provider: LyricsProvider,
            error: Throwable,
        ): ProviderOutcome {
            if (error is CancellationException) throw error
            val statusCode = (error as? ResponseException)?.response?.status?.value
            return when {
                statusCode == HttpStatusCode.NotFound.value -> {
                    Timber.d("Lyrics miss (404) from %s: %s", provider.name, error.message)
                    ProviderOutcome.ConfirmedMiss
                }
                error is BetterLyricsTransientException -> {
                    Timber.d("Transient lyrics failure from %s: %s", provider.name, error.message)
                    ProviderOutcome.TransientFailure
                }
                statusCode == HttpStatusCode.Unauthorized.value ||
                    statusCode == HttpStatusCode.TooManyRequests.value ||
                    (statusCode != null && statusCode in 500..599) ||
                    error is IOException -> {
                    reportException(error)
                    ProviderOutcome.TransientFailure
                }
                isExpectedLyricsMiss(error) -> {
                    Timber.d("Lyrics miss from %s: %s", provider.name, error.message)
                    ProviderOutcome.ConfirmedMiss
                }
                else -> {
                    reportException(error)
                    ProviderOutcome.TransientFailure
                }
            }
        }

        private fun isExpectedLyricsMiss(error: Throwable): Boolean {
            val message = error.message ?: return false
            return message.contains("Lyrics unavailable", ignoreCase = true) ||
                message.contains("No lyrics candidate", ignoreCase = true) ||
                message.contains("Lyrics endpoint not found", ignoreCase = true) ||
                message.contains("Lyrics not found", ignoreCase = true) ||
                message.contains("No lyrics found", ignoreCase = true)
        }

        private fun lyricsQuality(lyrics: String): Int = when {
            LrcParser.hasWordSyncedLyrics(lyrics) -> WORD_SYNCED_QUALITY
            LrcParser.isTtml(lyrics) || LrcParser.isLineSyncedLrc(lyrics) -> 1
            else -> 0
        }

        private fun logTimeout(provider: LyricsProvider) {
            GlobalLog.append(Log.WARN, "LyricsHelper", "Lyrics request timed out: ${provider.name}")
        }

        private fun isNetworkAvailable(): Boolean =
            try {
                networkConnectivity.isCurrentlyConnected()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportException(e)
                true
            }

        internal suspend fun orderedProviders(): List<LyricsProvider> {
            val preferences = context.dataStore.data.first()
            val orderStr = preferences[LyricsProviderOrderKey]
            val orderedEnums = deserializeLyricsProviderOrder(orderStr)
            val providerMap: Map<PreferredLyricsProvider, LyricsProvider> =
                mapOf(
                    PreferredLyricsProvider.LRCLIB to LrcLibLyricsProvider,
                    PreferredLyricsProvider.KUGOU to KuGouLyricsProvider,
                    PreferredLyricsProvider.BETTER_LYRICS to BetterLyricsProvider,
                    PreferredLyricsProvider.YOULY_PLUS to YouLyPlusLyricsProvider,
                    PreferredLyricsProvider.SIMPMUSIC to SimpMusicLyricsProvider,
                    PreferredLyricsProvider.UNISON to UnisonLyricsProvider,
                )
            val userOrdered = orderedEnums.mapNotNull { providerMap[it] }
            val rest = baseProviders.filterNot { it in userOrdered }
            return (userOrdered + rest).distinct().filter { provider ->
                provider.isEnabled(context) && (providerPreferenceKeys[provider]?.let { preferences[it] } ?: true)
            }
        }

        fun cancelCurrentLyricsJob() {
        }

        fun clearCache() {
            synchronized(cacheLock) {
                cacheGeneration++
                cache.evictAll()
                singleLyricsCache.evictAll()
                negativeCache.evictAll()
                inFlight.clear()
                allInFlight.clear()
            }
        }

        private fun invalidateCache(request: RequestKey) {
            synchronized(cacheLock) {
                cacheGeneration++
                cache.remove(request)
                singleLyricsCache.remove(request)
                negativeCache.remove(request)
                inFlight.remove(request)
                allInFlight.remove(request)
            }
        }

        private class InFlightEntry<T>(
            val job: Deferred<T>,
            val waiters: AtomicInteger = AtomicInteger(1),
        )

        private class AllLyricsInFlight(
            val job: Deferred<List<LyricsResult>>,
            val waiters: AtomicInteger = AtomicInteger(1),
        ) {
            val callbacksLock = Any()
            val callbacks = linkedSetOf<WaiterSubscription>()
            val emitted = mutableListOf<LyricsResult>()
        }

        private class WaiterSubscription(
            private val callback: (LyricsResult) -> Unit,
        ) {
            @Volatile
            var active: Boolean = true
            private val deliverLock = Any()
            private var nextIndex = 0

            fun drainFrom(entry: AllLyricsInFlight) {
                if (!active) return
                synchronized(deliverLock) {
                    while (active) {
                        val batch = synchronized(entry.callbacksLock) {
                            if (nextIndex >= entry.emitted.size) {
                                emptyList()
                            } else {
                                entry.emitted.subList(nextIndex, entry.emitted.size).toList()
                            }
                        }
                        if (batch.isEmpty()) return
                        for (item in batch) {
                            if (!active) return
                            callback(item)
                            nextIndex++
                        }
                    }
                }
            }
        }

        private data class RequestKey(
            val mediaId: String,
            val title: String,
            val artists: String,
            val album: String?,
            val duration: Int,
            val providers: List<String>,
        )

        private data class CachedResults(
            val results: List<LyricsResult>,
            val expiresAt: Long,
        )

        private data class IndexedLyrics(
            val index: Int,
            val result: LyricsResult,
        )

        private data class Candidate(
            val index: Int,
            val lyrics: String,
            val quality: Int,
        )

        private sealed interface ProviderOutcome {
            data class Found(val lyrics: String) : ProviderOutcome

            data object ConfirmedMiss : ProviderOutcome

            data object TransientFailure : ProviderOutcome
        }

        private data class ProviderResult(
            val outcome: ProviderOutcome,
            val candidate: Candidate?,
        )

        private data class PriorityLyricsOutcome(
            val lyrics: String,
            val isConfirmedMiss: Boolean,
        )

        private data class AllLyricsFetchResult(
            val results: List<IndexedLyrics>,
            val sawTransientFailure: Boolean,
        )

        companion object {
            private const val SEARCH_CACHE_BYTES = 8 * 1024 * 1024
            private const val SINGLE_CACHE_BYTES = 4 * 1024 * 1024
            private const val NEGATIVE_CACHE_MAX_ENTRIES = 256
            internal const val NEGATIVE_CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000
            private const val MAX_CONCURRENT_PROVIDERS = 6
            private const val FETCH_TIMEOUT_MS = 12_000L
            private const val PROVIDER_TIMEOUT_MS = 8_000L
            private const val QUALITY_GRACE_MS = 3_000L
            private const val PROVIDER_PRIORITY_GRACE_MS = 350L
            private const val SEARCH_CACHE_TTL_MS = 120_000L
            private const val WORD_SYNCED_QUALITY = 2
        }
    }

data class LyricsResult(
    val providerName: String,
    val lyrics: String,
)

object SharedLyricsEngine {
    private val lock = Any()

    @Volatile
    var okHttpClient: OkHttpClient = createOkHttpClient()
        private set

    @Volatile
    var httpClient: HttpClient = createHttpClient(okHttpClient)
        private set

    init {
        BetterLyrics.setClient(httpClient)
    }

    fun createOkHttpClient(): OkHttpClient =
        SharedHttpClients.newOkHttpClient {
            dns(YouTube.dns)
            proxy(YouTube.streamOkHttpProxy)
            val username = YouTube.proxyUsername
            val password = YouTube.proxyPassword
            if (!username.isNullOrBlank() && !password.isNullOrBlank()) {
                proxyAuthenticator { _, response ->
                    val credential = Credentials.basic(username, password)
                    response.request
                        .newBuilder()
                        .header("Proxy-Authorization", credential)
                        .build()
                }
            }
            connectTimeout(15, TimeUnit.SECONDS)
            readTimeout(20, TimeUnit.SECONDS)
            writeTimeout(20, TimeUnit.SECONDS)
        }

    fun createHttpClient(okHttp: OkHttpClient = createOkHttpClient()): HttpClient =
        HttpClient(OkHttp) {
            engine {
                preconfigured = okHttp
            }
            install(ContentNegotiation) {
                json(
                    Json {
                        isLenient = true
                        ignoreUnknownKeys = true
                        explicitNulls = false
                        coerceInputValues = true
                    }
                )
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 20_000
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 20_000
            }
            expectSuccess = false
        }

    fun update(preferences: Preferences? = null) {
        synchronized(lock) {
            val oldClient = httpClient
            val newOkHttp = createOkHttpClient()
            val newClient = createHttpClient(newOkHttp)

            okHttpClient = newOkHttp
            httpClient = newClient

            BetterLyrics.setClient(newClient)

            runCatching { oldClient.close() }
        }
    }
}
