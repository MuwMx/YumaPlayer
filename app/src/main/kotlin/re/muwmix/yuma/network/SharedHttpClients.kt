/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.engine.okhttp.OkHttpConfig
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.ExecutorService
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

object SharedHttpClients {
    private val threadCounter = AtomicInteger(0)

    private val threadFactory = ThreadFactory { runnable ->
        Thread(runnable, "YumaHttp-${threadCounter.incrementAndGet()}").apply {
            isDaemon = true
        }
    }

    private val sharedExecutor: ExecutorService =
        NonClosingExecutorService(
            ThreadPoolExecutor(
                0,
                Int.MAX_VALUE,
                60L,
                TimeUnit.SECONDS,
                SynchronousQueue(),
                threadFactory,
            ),
        )

    // Kept at 16 per host to match the pre-sharing InnerTube/Spotify dispatchers;
    // OkHttp's default of 5 would throttle concurrent requests to the same backend host.
    private val sharedDispatcher = Dispatcher(sharedExecutor).apply {
        maxRequests = 64
        maxRequestsPerHost = 16
    }
    private val sharedConnectionPool = ConnectionPool()

    val baseOkHttpClient: OkHttpClient =
        OkHttpClient.Builder()
            .dispatcher(sharedDispatcher)
            .connectionPool(sharedConnectionPool)
            .build()

    fun newOkHttpClient(configure: OkHttpClient.Builder.() -> Unit = {}): OkHttpClient =
        baseOkHttpClient.newBuilder().apply(configure).build()

    fun newKtorClient(
        okHttp: OkHttpClient,
        configure: HttpClientConfig<OkHttpConfig>.() -> Unit = {},
    ): HttpClient =
        HttpClient(OkHttp) {
            engine {
                preconfigured = okHttp
            }
            configure()
        }

    fun newKtorClient(
        okHttpConfigure: OkHttpClient.Builder.() -> Unit = {},
        configure: HttpClientConfig<OkHttpConfig>.() -> Unit = {},
    ): HttpClient = newKtorClient(newOkHttpClient(okHttpConfigure), configure)

    /**
     * Ktor's OkHttpEngine shuts down the dispatcher's ExecutorService when a wrapper
     * HttpClient is closed, even when constructed with `preconfigured`. Wrapping the
     * shared executor prevents closing one wrapper from killing the global pool.
     */
    private class NonClosingExecutorService(
        private val delegate: ExecutorService,
    ) : AbstractExecutorService() {
        override fun shutdown() = Unit

        override fun shutdownNow(): MutableList<Runnable> = mutableListOf()

        override fun isShutdown(): Boolean = false

        override fun isTerminated(): Boolean = false

        override fun awaitTermination(timeout: Long, unit: TimeUnit): Boolean = false

        override fun execute(command: Runnable) {
            delegate.execute(command)
        }
    }
}
