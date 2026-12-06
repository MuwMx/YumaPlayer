/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import moe.rukamori.archivetune.constants.MaxCanvasCacheSizeKey
import moe.rukamori.archivetune.constants.MaxSongCacheSizeKey
import moe.rukamori.archivetune.data.repository.UpdateRepositoryImpl
import moe.rukamori.archivetune.db.InternalDatabase
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.domain.repository.UpdateRepository
import moe.rukamori.archivetune.storage.StorageFolderKind
import moe.rukamori.archivetune.storage.StorageLocationRepository
import moe.rukamori.archivetune.ui.player.CanvasArtworkPlaybackCache
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.get
import java.io.File
import java.util.NavigableSet
import java.util.TreeSet
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class PlayerCache

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DownloadCache

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class CanvasCache

private class LazyCache(
    private val create: () -> SimpleCache,
) : Cache {
    private val lock = Any()

    @Volatile private var cache: SimpleCache? = null

    private fun delegateLocked(): SimpleCache = cache ?: create().also { cache = it }

    private inline fun <T> withDelegate(block: (SimpleCache) -> T): T =
        synchronized(lock) {
            block(delegateLocked())
        }

    override fun addListener(
        key: String,
        listener: Cache.Listener,
    ) = withDelegate { cache -> cache.addListener(key, listener) }

    override fun removeListener(
        key: String,
        listener: Cache.Listener,
    ) = withDelegate { cache -> cache.removeListener(key, listener) }

    override fun getCachedSpans(key: String): NavigableSet<CacheSpan> = withDelegate { cache -> cache.getCachedSpans(key) }

    override fun getKeys(): NavigableSet<String> = withDelegate { cache -> TreeSet(cache.keys) }

    override fun getCacheSpace(): Long = withDelegate { cache -> cache.cacheSpace }

    override fun getUid(): Long = withDelegate { cache -> cache.uid }

    override fun getCachedLength(
        key: String,
        position: Long,
        length: Long,
    ): Long = withDelegate { cache -> cache.getCachedLength(key, position, length) }

    override fun getCachedBytes(
        key: String,
        position: Long,
        length: Long,
    ): Long = withDelegate { cache -> cache.getCachedBytes(key, position, length) }

    override fun applyContentMetadataMutations(
        key: String,
        mutations: ContentMetadataMutations,
    ) = withDelegate { cache -> cache.applyContentMetadataMutations(key, mutations) }

    override fun getContentMetadata(key: String): ContentMetadata = withDelegate { cache -> cache.getContentMetadata(key) }

    override fun startReadWrite(
        key: String,
        position: Long,
        length: Long,
    ): CacheSpan = withDelegate { cache -> cache.startReadWrite(key, position, length) }

    override fun startReadWriteNonBlocking(
        key: String,
        position: Long,
        length: Long,
    ): CacheSpan? = withDelegate { cache -> cache.startReadWriteNonBlocking(key, position, length) }

    override fun startFile(
        key: String,
        position: Long,
        maxLength: Long,
    ): File = withDelegate { cache -> cache.startFile(key, position, maxLength) }

    override fun commitFile(
        file: File,
        length: Long,
    ) = withDelegate { cache -> cache.commitFile(file, length) }

    override fun releaseHoleSpan(holeSpan: CacheSpan) = withDelegate { cache -> cache.releaseHoleSpan(holeSpan) }

    override fun removeSpan(span: CacheSpan) = withDelegate { cache -> cache.removeSpan(span) }

    override fun removeResource(key: String) = withDelegate { cache -> cache.removeResource(key) }

    override fun isCached(
        key: String,
        position: Long,
        length: Long,
    ): Boolean = withDelegate { cache -> cache.isCached(key, position, length) }

    override fun release() {
        synchronized(lock) {
            cache?.release()
            cache = null
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Singleton
    @Provides
    fun providePreferencesDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = context.dataStore

    @Singleton
    @Provides
    fun provideDatabase(
        @ApplicationContext context: Context,
    ): MusicDatabase = InternalDatabase.newInstance(context)

    @Singleton
    @Provides
    fun provideDatabaseProvider(
        @ApplicationContext context: Context,
    ): DatabaseProvider = StandaloneDatabaseProvider(context)

    @Singleton
    @Provides
    @PlayerCache
    fun providePlayerCache(
        @ApplicationContext context: Context,
        databaseProvider: DatabaseProvider,
    ): Cache =
        LazyCache {
            val cacheSize = context.dataStore.get(MaxSongCacheSizeKey, 1024)
            val evictor =
                when (cacheSize) {
                    -1 -> NoOpCacheEvictor()
                    else -> LeastRecentlyUsedCacheEvictor(cacheSizeMegabytesToBytes(cacheSize))
                }
            SimpleCache(
                StorageLocationRepository.cacheDirectory(context, StorageFolderKind.SONG_CACHE),
                evictor,
                databaseProvider,
            )
        }

    @Singleton
    @Provides
    @DownloadCache
    fun provideDownloadCache(
        @ApplicationContext context: Context,
        databaseProvider: DatabaseProvider,
    ): Cache =
        LazyCache {
            SimpleCache(
                StorageLocationRepository.cacheDirectory(context, StorageFolderKind.DOWNLOADS),
                NoOpCacheEvictor(),
                databaseProvider,
            )
        }

    @Singleton
    @Provides
    @CanvasCache
    fun provideCanvasCache(
        @ApplicationContext context: Context,
        databaseProvider: DatabaseProvider,
    ): Cache =
        LazyCache {
            val cacheSize = context.dataStore.get(MaxCanvasCacheSizeKey, CanvasArtworkPlaybackCache.DEFAULT_MAX_SIZE_MEGABYTES)
            val evictor =
                when (cacheSize) {
                    -1 -> NoOpCacheEvictor()
                    else -> LeastRecentlyUsedCacheEvictor(cacheSizeMegabytesToBytes(cacheSize))
                }
            SimpleCache(
                StorageLocationRepository.cacheDirectory(context, StorageFolderKind.CANVAS_CACHE),
                evictor,
                databaseProvider,
            )
        }

    @Singleton
    @Provides
    fun provideUpdateRepository(
        impl: UpdateRepositoryImpl
    ): UpdateRepository = impl

    @Singleton
    @Provides
    fun provideFlacConfig(@ApplicationContext context: Context): moe.rukamori.archivetune.flaccore.FlacConfig {
        return moe.rukamori.archivetune.lossless.FlacConfigImpl(context)
    }

    @Singleton
    @Provides
    fun provideFlacKvStore(@ApplicationContext context: Context): moe.rukamori.archivetune.flaccore.FlacKvStore {
        return moe.rukamori.archivetune.lossless.FlacKvStoreImpl(context)
    }

    @Singleton
    @Provides
    fun provideQbdlxSigner(): moe.rukamori.archivetune.flaccore.qbdlx.QbdlxSigner {
        return moe.rukamori.archivetune.flaccore.qbdlx.QbdlxSigner()
    }

    @Singleton
    @Provides
    fun provideQbdlxCredentialStore(
        config: moe.rukamori.archivetune.flaccore.FlacConfig,
        kvStore: moe.rukamori.archivetune.flaccore.FlacKvStore
    ): moe.rukamori.archivetune.flaccore.qbdlx.QbdlxCredentialStore {
        return moe.rukamori.archivetune.flaccore.qbdlx.QbdlxCredentialStore(
            config = config,
            kvStore = kvStore,
            poolProvider = moe.rukamori.archivetune.flaccore.qbdlx.QbdlxPoolProvider { config.qbdlxTokenPool() }
        )
    }

    @Singleton
    @Provides
    fun provideQbdlxApiClient(
        config: moe.rukamori.archivetune.flaccore.FlacConfig,
        signer: moe.rukamori.archivetune.flaccore.qbdlx.QbdlxSigner,
        credentialStore: moe.rukamori.archivetune.flaccore.qbdlx.QbdlxCredentialStore
    ): moe.rukamori.archivetune.flaccore.qbdlx.QbdlxApiClient {
        val sharedClient = okhttp3.OkHttpClient.Builder()
            .connectTimeout(12, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        return moe.rukamori.archivetune.flaccore.qbdlx.QbdlxApiClient(
            config = config,
            sharedClient = sharedClient,
            signer = signer,
            signingResolver = credentialStore
        )
    }

    @Singleton
    @Provides
    fun provideAggregatorRateLimiter(): moe.rukamori.archivetune.flaccore.ratelimit.AggregatorRateLimiter {
        return moe.rukamori.archivetune.flaccore.ratelimit.AggregatorRateLimiter()
    }

    @Singleton
    @Provides
    fun provideQbdlxQobuzSource(
        apiClient: moe.rukamori.archivetune.flaccore.qbdlx.QbdlxApiClient,
        credentialStore: moe.rukamori.archivetune.flaccore.qbdlx.QbdlxCredentialStore,
        rateLimiter: moe.rukamori.archivetune.flaccore.ratelimit.AggregatorRateLimiter,
        config: moe.rukamori.archivetune.flaccore.FlacConfig
    ): moe.rukamori.archivetune.flaccore.qbdlx.QbdlxQobuzSource {
        return moe.rukamori.archivetune.flaccore.qbdlx.QbdlxQobuzSource(
            apiClient = apiClient,
            credentialStore = credentialStore,
            rateLimiter = rateLimiter,
            config = config
        )
    }

    @Singleton
    @Provides
    fun provideQbdlxStreamResolver(source: moe.rukamori.archivetune.flaccore.qbdlx.QbdlxQobuzSource): moe.rukamori.archivetune.flaccore.streaming.QbdlxStreamResolver {
        return moe.rukamori.archivetune.flaccore.streaming.QbdlxStreamResolver(source)
    }

    @Singleton
    @Provides
    fun provideMonochromeConfig(@ApplicationContext context: Context): moe.rukamori.archivetune.flaccore.monochrome.MonochromeConfig {
        return moe.rukamori.archivetune.lossless.MonochromeConfigImpl(context)
    }

    @Singleton
    @Provides
    fun provideMonoHttpClient(): moe.rukamori.archivetune.flaccore.monochrome.MonoHttpClient {
        val client = okhttp3.OkHttpClient.Builder()
            .connectTimeout(12, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        return moe.rukamori.archivetune.lossless.MonoHttpClientImpl(client)
    }

    @Singleton
    @Provides
    fun provideMonochromeServers(
        kvStore: moe.rukamori.archivetune.flaccore.FlacKvStore,
        config: moe.rukamori.archivetune.flaccore.monochrome.MonochromeConfig,
    ): moe.rukamori.archivetune.flaccore.monochrome.MonochromeServers {
        return moe.rukamori.archivetune.flaccore.monochrome.MonochromeServers(
            kvStore = kvStore,
            config = config,
        )
    }

    @Singleton
    @Provides
    fun provideMonochromeSource(
        servers: moe.rukamori.archivetune.flaccore.monochrome.MonochromeServers,
        httpClient: moe.rukamori.archivetune.flaccore.monochrome.MonoHttpClient,
    ): moe.rukamori.archivetune.flaccore.monochrome.MonochromeSource {
        return moe.rukamori.archivetune.flaccore.monochrome.MonochromeSource(
            servers = servers,
            httpClient = httpClient,
        )
    }

    @Singleton
    @Provides
    fun provideMonochromeStreamResolver(
        source: moe.rukamori.archivetune.flaccore.monochrome.MonochromeSource,
        config: moe.rukamori.archivetune.flaccore.monochrome.MonochromeConfig,
    ): moe.rukamori.archivetune.flaccore.streaming.MonochromeStreamResolver {
        return moe.rukamori.archivetune.flaccore.streaming.MonochromeStreamResolver(
            source = source,
            config = config,
        )
    }

    @Singleton
    @Provides
    fun provideAddonConfigStore(
        impl: moe.rukamori.archivetune.lossless.AddonConfigStoreImpl,
    ): moe.rukamori.archivetune.addons.AddonConfigStore = impl

    @Singleton
    @Provides
    fun provideAddonManager(
        store: moe.rukamori.archivetune.addons.AddonConfigStore,
    ): moe.rukamori.archivetune.addons.AddonManager {
        return moe.rukamori.archivetune.addons.AddonManager(configStore = store)
    }

    @Singleton
    @Provides
    fun provideFlacStreamRegistry(
        qbdlxResolver: moe.rukamori.archivetune.flaccore.streaming.QbdlxStreamResolver,
        monochromeResolver: moe.rukamori.archivetune.flaccore.streaming.MonochromeStreamResolver,
        monochromeConfig: moe.rukamori.archivetune.flaccore.monochrome.MonochromeConfig,
        addonManager: moe.rukamori.archivetune.addons.AddonManager,
    ): moe.rukamori.archivetune.flaccore.streaming.FlacStreamRegistry {
        return moe.rukamori.archivetune.flaccore.streaming.FlacStreamRegistry(
            qbdlx = { q, ql -> qbdlxResolver.resolve(q, ql) },
            monochrome = { q, ql -> monochromeResolver.resolve(q, ql) },
            providerOrder = { monochromeConfig.providerOrder() },
            dynamicResolvers = { addonManager.getResolvers() },
            onDiagnostics = { message -> timber.log.Timber.tag("FlacPipeline").i(message) },
        )
    }

    @Singleton
    @Provides
    fun provideLosslessStreamResolver(
        registry: moe.rukamori.archivetune.flaccore.streaming.FlacStreamRegistry
    ): moe.rukamori.archivetune.playback.resolvers.LosslessStreamResolver {
        return moe.rukamori.archivetune.lossless.FlacCoreLosslessStreamResolver(registry)
    }
}


private const val CacheSizeBytesPerMegabyte = 1024L * 1024L

private fun cacheSizeMegabytesToBytes(sizeMegabytes: Int): Long = sizeMegabytes.toLong().coerceAtLeast(0L) * CacheSizeBytesPerMegabyte
