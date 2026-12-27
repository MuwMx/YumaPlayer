/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */
package re.muwmix.yuma.obfuscator

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import re.muwmix.yuma.cipher.PlayerScriptProvider
import re.muwmix.yuma.cipher.RawPlayerScript
import java.io.File
import java.net.Proxy

class MoriPlayerScriptProvider internal constructor(
    private val client: PlayerScriptClient,
    private val store: CipherArtifactStore,
    private val refreshIntervalMillis: Long = MORI_CIPHER_REFRESH_INTERVAL_MILLIS,
    private val clock: () -> Long = System::currentTimeMillis,
    private val fetcher: suspend (String?, Boolean) -> PlayerScript = { vid, force ->
        client.fetch(
            videoId = vid,
            force = force,
            refreshIntervalMillis = refreshIntervalMillis,
        ) {}
    },
) : PlayerScriptProvider {

    constructor(
        cacheDirectory: File,
        proxyProvider: () -> Proxy?,
        refreshIntervalMillis: Long = MORI_CIPHER_REFRESH_INTERVAL_MILLIS,
        clock: () -> Long = System::currentTimeMillis,
    ) : this(
        client = PlayerScriptClient(proxyProvider),
        store = CipherArtifactStore(cacheDirectory),
        refreshIntervalMillis = refreshIntervalMillis,
        clock = clock,
    )

    private class CachedEntry(
        val script: RawPlayerScript,
        val fetchedAtMillis: Long,
    )

    private class ActiveFetch(
        val deferred: CompletableDeferred<RawPlayerScript>,
        val isForced: Boolean,
        val generation: Long,
    )

    @Volatile
    private var memoryEntry: CachedEntry? = null
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeFetch: ActiveFetch? = null
    private var nextGeneration: Long = 0L
    private var latestStoredGeneration: Long = 0L

    override suspend fun getPlayerScript(videoId: String): RawPlayerScript =
        getPlayerScript(videoId = videoId, force = false)

    suspend fun getPlayerScript(
        videoId: String,
        force: Boolean,
    ): RawPlayerScript {
        currentCoroutineContext().ensureActive()
        if (!force) {
            val now = clock()
            memoryEntry?.takeIf { now - it.fetchedAtMillis < refreshIntervalMillis }?.let {
                return it.script
            }
        }

        val (fetch, isInitiator) = mutex.withLock {
            if (!force) {
                val currentNow = clock()
                memoryEntry?.takeIf { currentNow - it.fetchedAtMillis < refreshIntervalMillis }?.let {
                    return it.script
                }
            }
            activeFetch
                ?.takeIf { !it.deferred.isCompleted && (!force || it.isForced) }
                ?.let { return@withLock it to false }
            ActiveFetch(
                deferred = CompletableDeferred(),
                isForced = force,
                generation = ++nextGeneration,
            ).also { activeFetch = it } to true
        }

        if (isInitiator) {
            scope.launch {
                try {
                    if (!force) {
                        val artifact = store.read()
                        val diskNow = clock()
                        if (
                            artifact != null &&
                            artifact.playerJavaScript.isNotBlank() &&
                            diskNow - artifact.plan.createdAtMillis < refreshIntervalMillis
                        ) {
                            val script = RawPlayerScript(
                                playerId = artifact.plan.playerId,
                                source = artifact.playerJavaScript,
                                url = artifact.plan.playerUrl,
                            )
                            storeMemoryEntryAndClear(fetch, script, artifact.plan.createdAtMillis)
                            fetch.deferred.complete(script)
                            return@launch
                        }
                    }

                    val fetched = fetcher(videoId, force)
                    val script = RawPlayerScript(
                        playerId = fetched.playerId,
                        source = fetched.source,
                        url = fetched.url,
                    )
                    storeMemoryEntryAndClear(fetch, script, clock())
                    fetch.deferred.complete(script)
                } catch (throwable: Throwable) {
                    fetch.deferred.completeExceptionally(throwable)
                } finally {
                    withContext(NonCancellable) {
                        mutex.withLock {
                            if (activeFetch === fetch) {
                                activeFetch = null
                            }
                        }
                    }
                }
            }
        }

        return fetch.deferred.await()
    }

    private suspend fun storeMemoryEntryAndClear(
        fetch: ActiveFetch,
        script: RawPlayerScript,
        fetchedAtMillis: Long,
    ) {
        mutex.withLock {
            if (fetch.generation > latestStoredGeneration) {
                memoryEntry = CachedEntry(script, fetchedAtMillis)
                latestStoredGeneration = fetch.generation
            }
            if (activeFetch === fetch) {
                activeFetch = null
            }
        }
    }
}
