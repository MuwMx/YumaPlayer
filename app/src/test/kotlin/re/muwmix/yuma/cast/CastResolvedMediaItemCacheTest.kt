package re.muwmix.yuma.cast

import androidx.media3.common.MediaItem
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class CastResolvedMediaItemCacheTest {
    @Test
    fun concurrentResolutionRunsOnlyOnce() = runTest {
        val cache = CastResolvedMediaItemCache()
        val source = MediaItem.Builder().setMediaId("track").build()
        val resolved = MediaItem.Builder().setMediaId("resolved").build()
        val resolutionCount = AtomicInteger()
        val resolver = CastMediaItemResolver {
            resolutionCount.incrementAndGet()
            resolved
        }

        val results =
            coroutineScope {
                List(8) {
                    async { cache.resolve(source, resolver) }
                }.awaitAll()
            }

        assertEquals(1, resolutionCount.get())
        results.forEach { assertSame(resolved, it) }
    }

    @Test
    fun preResolvedItemDoesNotInvokeResolver() = runTest {
        val source = MediaItem.Builder().setMediaId("track").build()
        val preResolved = MediaItem.Builder().setMediaId("pre-resolved").build()
        val cache = CastResolvedMediaItemCache(preResolved)
        val resolutionCount = AtomicInteger()

        val resolver = CastMediaItemResolver {
            resolutionCount.incrementAndGet()
            source
        }
        val result =
            cache.resolve(source, resolver)

        assertSame(preResolved, result)
        assertEquals(0, resolutionCount.get())
    }
}
