// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.obfuscator

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

class MoriPlayerScriptProviderTest {
    private fun sampleScript(id: String = "v1") =
        PlayerScript(
            playerId = id,
            url = "https://www.youtube.com/s/player/$id/base.js",
            source = "/* $id */",
        )

    private fun createTempStore(): CipherArtifactStore {
        val dir = Files.createTempDirectory("mori_script_test").toFile()
        dir.deleteOnExit()
        return CipherArtifactStore(dir)
    }

    @Test
    fun `repeated requests within ttl reuse cached script`() =
        runBlocking {
            var now = 1_000L
            val fetches = AtomicInteger(0)
            val provider =
                MoriPlayerScriptProvider(
                    client = PlayerScriptClient(proxyProvider = { null }, cache = PlayerScriptCache { now }),
                    store = createTempStore(),
                    refreshIntervalMillis = 60_000L,
                    clock = { now },
                    fetcher = { _, _ ->
                        sampleScript("p${fetches.incrementAndGet()}")
                    },
                )

            val first = provider.getPlayerScript("vid1")
            now += 30_000L
            val second = provider.getPlayerScript("vid2")

            assertEquals(1, fetches.get())
            assertEquals(first.playerId, second.playerId)
        }

    @Test
    fun `concurrent requests deduplicate in-flight fetch`() =
        runBlocking {
            val fetches = AtomicInteger(0)
            val provider =
                MoriPlayerScriptProvider(
                    client = PlayerScriptClient(proxyProvider = { null }, cache = PlayerScriptCache()),
                    store = createTempStore(),
                    refreshIntervalMillis = 60_000L,
                    fetcher = { _, _ ->
                        val attempt = fetches.incrementAndGet()
                        delay(50L)
                        sampleScript("p$attempt")
                    },
                )

            val results =
                (1..5).map { idx ->
                    async { provider.getPlayerScript("vid$idx") }
                }.awaitAll()

            assertEquals(1, fetches.get())
            assertEquals(setOf("p1"), results.map { it.playerId }.toSet())
        }

    @Test
    fun `explicit force true refreshes cached script`() =
        runBlocking {
            val now = 1_000L
            val fetches = AtomicInteger(0)
            val provider =
                MoriPlayerScriptProvider(
                    client = PlayerScriptClient(proxyProvider = { null }, cache = PlayerScriptCache { now }),
                    store = createTempStore(),
                    refreshIntervalMillis = 60_000L,
                    clock = { now },
                    fetcher = { _, _ ->
                        sampleScript("p${fetches.incrementAndGet()}")
                    },
                )

            val first = provider.getPlayerScript("vid1")
            val forced = provider.getPlayerScript("vid1", force = true)
            val afterForce = provider.getPlayerScript("vid1")

            assertEquals(2, fetches.get())
            assertEquals("p1", first.playerId)
            assertEquals("p2", forced.playerId)
            assertEquals("p2", afterForce.playerId)
        }

    @Test
    fun `shared script cache reuses within ttl deduplicates concurrent and honors force`() =
        runBlocking {
            var now = 1_000L
            val fetches = AtomicInteger(0)
            val cache = PlayerScriptCache { now }

            val concurrent =
                (1..4).map {
                    async {
                        cache.getOrFetch(force = false, refreshIntervalMillis = 60_000L) {
                            val attempt = fetches.incrementAndGet()
                            delay(50L)
                            sampleScript("s$attempt")
                        }
                    }
                }.awaitAll()

            assertEquals(1, fetches.get())
            assertEquals(setOf("s1"), concurrent.map { it.playerId }.toSet())

            now += 10_000L
            val reused =
                cache.getOrFetch(force = false, refreshIntervalMillis = 60_000L) {
                    sampleScript("s${fetches.incrementAndGet()}")
                }
            assertEquals(1, fetches.get())
            assertEquals("s1", reused.playerId)

            val forced =
                cache.getOrFetch(force = true, refreshIntervalMillis = 60_000L) {
                    sampleScript("s${fetches.incrementAndGet()}")
                }
            assertEquals(2, fetches.get())
            assertEquals("s2", forced.playerId)
        }

    @Test
    fun `force true during in-flight non-forced fetch starts fresh fetch and stale result does not overwrite cache`() {
        runBlocking {
            val now = 1_000L
            val staleStarted = CompletableDeferred<Unit>()
            val releaseStale = CompletableDeferred<Unit>()
            val fetches = AtomicInteger(0)
            val provider =
                MoriPlayerScriptProvider(
                    client = PlayerScriptClient(proxyProvider = { null }, cache = PlayerScriptCache { now }),
                    store = createTempStore(),
                    refreshIntervalMillis = 60_000L,
                    clock = { now },
                    fetcher = { _, force ->
                        val attempt = fetches.incrementAndGet()
                        if (!force) {
                            staleStarted.complete(Unit)
                            releaseStale.await()
                            sampleScript("stale-$attempt")
                        } else {
                            sampleScript("fresh-$attempt")
                        }
                    },
                )

            val staleJob = async { provider.getPlayerScript("vid1", force = false) }
            staleStarted.await()

            val forcedResult = provider.getPlayerScript("vid1", force = true)
            assertEquals("fresh-2", forcedResult.playerId)
            assertEquals(2, fetches.get())

            releaseStale.complete(Unit)
            val staleResult = staleJob.await()
            assertEquals("stale-1", staleResult.playerId)

            val cachedAfterStale = provider.getPlayerScript("vid1", force = false)
            assertEquals("fresh-2", cachedAfterStale.playerId)
            assertEquals(2, fetches.get())
        }
    }

    @Test
    fun `cancelling initiator waiter does not cancel or fail second waiter in provider`() {
        runBlocking {
            val fetchStarted = CompletableDeferred<Unit>()
            val releaseFetch = CompletableDeferred<Unit>()
            val fetches = AtomicInteger(0)
            val provider =
                MoriPlayerScriptProvider(
                    client = PlayerScriptClient(proxyProvider = { null }, cache = PlayerScriptCache()),
                    store = createTempStore(),
                    refreshIntervalMillis = 60_000L,
                    fetcher = { _, _ ->
                        val attempt = fetches.incrementAndGet()
                        fetchStarted.complete(Unit)
                        releaseFetch.await()
                        sampleScript("p$attempt")
                    },
                )

            val initiator = async { provider.getPlayerScript("vid1") }
            fetchStarted.await()

            val secondWaiter = async { provider.getPlayerScript("vid2") }
            delay(20L)

            initiator.cancel()
            assertTrue(initiator.isCancelled)

            releaseFetch.complete(Unit)
            val secondResult = secondWaiter.await()
            assertEquals("p1", secondResult.playerId)
            assertEquals(1, fetches.get())
        }
    }

    @Test
    fun `cache force true bypasses in-flight non-forced fetch and preserves newer entry`() {
        runBlocking {
            val now = 1_000L
            val staleStarted = CompletableDeferred<Unit>()
            val releaseStale = CompletableDeferred<Unit>()
            val fetches = AtomicInteger(0)
            val cache = PlayerScriptCache { now }

            val staleJob =
                async {
                    cache.getOrFetch(force = false, refreshIntervalMillis = 60_000L) {
                        val attempt = fetches.incrementAndGet()
                        staleStarted.complete(Unit)
                        releaseStale.await()
                        sampleScript("stale-$attempt")
                    }
                }
            staleStarted.await()

            val forcedResult =
                cache.getOrFetch(force = true, refreshIntervalMillis = 60_000L) {
                    sampleScript("fresh-${fetches.incrementAndGet()}")
                }
            assertEquals("fresh-2", forcedResult.playerId)

            releaseStale.complete(Unit)
            assertEquals("stale-1", staleJob.await().playerId)

            val cached =
                cache.getOrFetch(force = false, refreshIntervalMillis = 60_000L) {
                    sampleScript("unexpected-${fetches.incrementAndGet()}")
                }
            assertEquals("fresh-2", cached.playerId)
            assertEquals(2, fetches.get())
        }
    }

    @Test
    fun `cache cancelling initiator waiter does not fail second concurrent waiter`() {
        runBlocking {
            val fetchStarted = CompletableDeferred<Unit>()
            val releaseFetch = CompletableDeferred<Unit>()
            val fetches = AtomicInteger(0)
            val cache = PlayerScriptCache()

            val initiator =
                async {
                    cache.getOrFetch(force = false, refreshIntervalMillis = 60_000L) {
                        val attempt = fetches.incrementAndGet()
                        fetchStarted.complete(Unit)
                        releaseFetch.await()
                        sampleScript("s$attempt")
                    }
                }
            fetchStarted.await()

            val secondWaiter =
                async {
                    cache.getOrFetch(force = false, refreshIntervalMillis = 60_000L) {
                        sampleScript("unexpected-${fetches.incrementAndGet()}")
                    }
                }
            delay(20L)

            initiator.cancel()
            assertTrue(initiator.isCancelled)

            releaseFetch.complete(Unit)
            assertEquals("s1", secondWaiter.await().playerId)
            assertEquals(1, fetches.get())
        }
    }
}
