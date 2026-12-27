// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.canvas

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import re.muwmix.yuma.canvas.models.CanvasArtwork
import java.util.concurrent.atomic.AtomicInteger

class ArchiveTuneCanvasCacheTest {
    @After
    fun tearDown() {
        ArchiveTuneCanvas.clearCaches()
    }

    @Test
    fun `negative result is cached within ttl without duplicate calls`() =
        runBlocking {
            var now = 1_000L
            val calls = AtomicInteger(0)

            val first =
                ArchiveTuneCanvas.resolveCached(
                    key = "sa|missing|artist|us|ALL|false",
                    clock = { now },
                    negativeTtlMs = 60_000L,
                ) {
                    calls.incrementAndGet()
                    null
                }
            now += 30_000L
            val second =
                ArchiveTuneCanvas.resolveCached(
                    key = "sa|missing|artist|us|ALL|false",
                    clock = { now },
                    negativeTtlMs = 60_000L,
                ) {
                    calls.incrementAndGet()
                    null
                }

            assertNull(first)
            assertNull(second)
            assertEquals(1, calls.get())
        }

    @Test
    fun `negative cache expires after ttl`() =
        runBlocking {
            var now = 1_000L
            val calls = AtomicInteger(0)
            val artwork = CanvasArtwork(name = "Found", videoUrl = "https://example.com/video.mp4")

            val first =
                ArchiveTuneCanvas.resolveCached(
                    key = "sa|later|artist|us|ALL|false",
                    clock = { now },
                    negativeTtlMs = 60_000L,
                ) {
                    calls.incrementAndGet()
                    null
                }
            now += 61_000L
            val second =
                ArchiveTuneCanvas.resolveCached(
                    key = "sa|later|artist|us|ALL|false",
                    clock = { now },
                    negativeTtlMs = 60_000L,
                ) {
                    calls.incrementAndGet()
                    artwork
                }

            assertNull(first)
            assertEquals(artwork, second)
            assertEquals(2, calls.get())
        }

    @Test
    fun `concurrent identical requests deduplicate in-flight`() =
        runBlocking {
            val calls = AtomicInteger(0)

            val results =
                (1..4).map {
                    async {
                        ArchiveTuneCanvas.resolveCached(
                            key = "sa|concurrent|artist|us|ALL|false",
                        ) {
                            calls.incrementAndGet()
                            delay(50L)
                            null
                        }
                    }
                }.awaitAll()

            assertEquals(listOf(null, null, null, null), results)
            assertEquals(1, calls.get())
        }

    @Test(expected = CancellationException::class)
    fun `external cancellation propagates without poisoning negative cache`() {
        runBlocking {
            val calls = AtomicInteger(0)
            val cancelledScope = CoroutineScope(Dispatchers.Unconfined + Job().apply { cancel() })
            try {
                cancelledScope.async {
                    ArchiveTuneCanvas.resolveCached(key = "sa|cancel|artist|us|ALL|false") {
                        calls.incrementAndGet()
                        null
                    }
                }.await()
            } finally {
                assertEquals(0, calls.get())
            }
        }
    }
}
