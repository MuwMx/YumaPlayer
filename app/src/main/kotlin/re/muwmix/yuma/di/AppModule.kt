/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.di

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
import re.muwmix.yuma.constants.MaxCanvasCacheSizeKey
import re.muwmix.yuma.constants.MaxSongCacheSizeKey
import re.muwmix.yuma.data.repository.UpdateRepositoryImpl
import re.muwmix.yuma.db.InternalDatabase
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.domain.repository.UpdateRepository
import re.muwmix.yuma.network.SharedHttpClients
import re.muwmix.yuma.storage.StorageFolderKind
import re.muwmix.yuma.storage.StorageLocationRepository
import re.muwmix.yuma.ui.player.CanvasArtworkPlaybackCache
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.get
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

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class QobuzHttpClient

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
    fun provideFlacConfig(@ApplicationContext context: Context): re.muwmix.yuma.flaccore.FlacConfig {
        return re.muwmix.yuma.lossless.FlacConfigImpl(context)
    }

    @Singleton
    @Provides
    fun provideFlacKvStore(@ApplicationContext context: Context): re.muwmix.yuma.flaccore.FlacKvStore {
        return re.muwmix.yuma.lossless.FlacKvStoreImpl(context)
    }

    @Singleton
    @Provides
    fun provideQbdlxSigner(): re.muwmix.yuma.flaccore.qbdlx.QbdlxSigner {
        return re.muwmix.yuma.flaccore.qbdlx.QbdlxSigner()
    }

    @Singleton
    @Provides
    @QobuzHttpClient
    fun provideQobuzHttpClient(): okhttp3.OkHttpClient {
        return SharedHttpClients.newOkHttpClient {
            connectTimeout(12, java.util.concurrent.TimeUnit.SECONDS)
            readTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        }
    }

    @Singleton
    @Provides
    fun provideQobuzWebCredentialsClient(
        @QobuzHttpClient sharedClient: okhttp3.OkHttpClient,
    ): re.muwmix.yuma.flaccore.qbdlx.QobuzWebCredentialsClient {
        return re.muwmix.yuma.flaccore.qbdlx.QobuzWebCredentialsClient(sharedClient = sharedClient)
    }

    @Singleton
    @Provides
    fun provideQobuzWebCredentials(
        impl: re.muwmix.yuma.flaccore.qbdlx.QobuzWebCredentialsClient,
    ): re.muwmix.yuma.flaccore.qbdlx.QobuzWebCredentials = impl

    @Singleton
    @Provides
    fun provideQobuzLoginClient(
        @QobuzHttpClient sharedClient: okhttp3.OkHttpClient,
        webCredentials: re.muwmix.yuma.flaccore.qbdlx.QobuzWebCredentials,
    ): re.muwmix.yuma.flaccore.qbdlx.QobuzLoginClient {
        return re.muwmix.yuma.flaccore.qbdlx.QobuzLoginClient(
            sharedClient = sharedClient,
            webCredentials = webCredentials,
        )
    }

    @Singleton
    @Provides
    fun provideQbdlxCredentialStore(
        config: re.muwmix.yuma.flaccore.FlacConfig,
        kvStore: re.muwmix.yuma.flaccore.FlacKvStore,
        webCreds: re.muwmix.yuma.flaccore.qbdlx.QobuzWebCredentials,
    ): re.muwmix.yuma.flaccore.qbdlx.QbdlxCredentialStore {
        return re.muwmix.yuma.flaccore.qbdlx.QbdlxCredentialStore(
            config = config,
            kvStore = kvStore,
            poolProvider = re.muwmix.yuma.flaccore.qbdlx.QbdlxPoolProvider { config.qbdlxTokenPool() },
            webCreds = webCreds,
        )
    }

    @Singleton
    @Provides
    fun provideQobuzAccountConnector(
        loginClient: re.muwmix.yuma.flaccore.qbdlx.QobuzLoginClient,
        credentialStore: re.muwmix.yuma.flaccore.qbdlx.QbdlxCredentialStore,
    ): re.muwmix.yuma.flaccore.qbdlx.QobuzAccountConnector {
        return re.muwmix.yuma.flaccore.qbdlx.QobuzAccountConnector(
            loginClient = loginClient,
            credentialStore = credentialStore,
        )
    }

    @Singleton
    @Provides
    fun provideQbdlxApiClient(
        config: re.muwmix.yuma.flaccore.FlacConfig,
        @QobuzHttpClient sharedClient: okhttp3.OkHttpClient,
        signer: re.muwmix.yuma.flaccore.qbdlx.QbdlxSigner,
        credentialStore: re.muwmix.yuma.flaccore.qbdlx.QbdlxCredentialStore
    ): re.muwmix.yuma.flaccore.qbdlx.QbdlxApiClient {
        return re.muwmix.yuma.flaccore.qbdlx.QbdlxApiClient(
            config = config,
            sharedClient = sharedClient,
            signer = signer,
            signingResolver = credentialStore
        )
    }

    @Singleton
    @Provides
    fun provideAggregatorRateLimiter(): re.muwmix.yuma.flaccore.ratelimit.AggregatorRateLimiter {
        return re.muwmix.yuma.flaccore.ratelimit.AggregatorRateLimiter()
    }

    @Singleton
    @Provides
    fun provideQbdlxQobuzSource(
        apiClient: re.muwmix.yuma.flaccore.qbdlx.QbdlxApiClient,
        credentialStore: re.muwmix.yuma.flaccore.qbdlx.QbdlxCredentialStore,
        rateLimiter: re.muwmix.yuma.flaccore.ratelimit.AggregatorRateLimiter,
        config: re.muwmix.yuma.flaccore.FlacConfig
    ): re.muwmix.yuma.flaccore.qbdlx.QbdlxQobuzSource {
        return re.muwmix.yuma.flaccore.qbdlx.QbdlxQobuzSource(
            apiClient = apiClient,
            credentialStore = credentialStore,
            rateLimiter = rateLimiter,
            config = config
        )
    }

    @Singleton
    @Provides
    fun provideQbdlxStreamResolver(source: re.muwmix.yuma.flaccore.qbdlx.QbdlxQobuzSource): re.muwmix.yuma.flaccore.streaming.QbdlxStreamResolver {
        return re.muwmix.yuma.flaccore.streaming.QbdlxStreamResolver(source)
    }

    @Singleton
    @Provides
    fun provideMonochromeConfig(@ApplicationContext context: Context): re.muwmix.yuma.flaccore.monochrome.MonochromeConfig {
        return re.muwmix.yuma.lossless.MonochromeConfigImpl(context)
    }

    @Singleton
    @Provides
    fun provideMonoHttpClient(): re.muwmix.yuma.flaccore.monochrome.MonoHttpClient {
        val client = SharedHttpClients.newOkHttpClient {
            connectTimeout(12, java.util.concurrent.TimeUnit.SECONDS)
            readTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        }
        return re.muwmix.yuma.lossless.MonoHttpClientImpl(client)
    }

    @Singleton
    @Provides
    fun provideMonochromeServers(
        kvStore: re.muwmix.yuma.flaccore.FlacKvStore,
        config: re.muwmix.yuma.flaccore.monochrome.MonochromeConfig,
    ): re.muwmix.yuma.flaccore.monochrome.MonochromeServers {
        return re.muwmix.yuma.flaccore.monochrome.MonochromeServers(
            kvStore = kvStore,
            config = config,
        )
    }

    @Singleton
    @Provides
    fun provideMonochromeWebCheck(
        @ApplicationContext context: Context,
    ): re.muwmix.yuma.flaccore.monochrome.MonochromeWebCheck {
        return re.muwmix.yuma.lossless.MonochromeWebCheckImpl(context.applicationContext)
    }

    @Singleton
    @Provides
    fun provideMonochromeSessionManager(
        kvStore: re.muwmix.yuma.flaccore.FlacKvStore,
        httpClient: re.muwmix.yuma.flaccore.monochrome.MonoHttpClient,
        webCheck: re.muwmix.yuma.flaccore.monochrome.MonochromeWebCheck,
    ): re.muwmix.yuma.flaccore.monochrome.MonochromeSessionManager {
        return re.muwmix.yuma.flaccore.monochrome.MonochromeSessionManager(
            kvStore = kvStore,
            httpClient = httpClient,
            webCheck = webCheck,
        )
    }

    @Singleton
    @Provides
    fun provideMonochromeSource(
        servers: re.muwmix.yuma.flaccore.monochrome.MonochromeServers,
        httpClient: re.muwmix.yuma.flaccore.monochrome.MonoHttpClient,
        session: re.muwmix.yuma.flaccore.monochrome.MonochromeSessionManager,
    ): re.muwmix.yuma.flaccore.monochrome.MonochromeSource {
        return re.muwmix.yuma.flaccore.monochrome.MonochromeSource(
            servers = servers,
            httpClient = httpClient,
            session = session,
        )
    }

    @Singleton
    @Provides
    fun provideMonochromeStreamResolver(
        source: re.muwmix.yuma.flaccore.monochrome.MonochromeSource,
        config: re.muwmix.yuma.flaccore.monochrome.MonochromeConfig,
    ): re.muwmix.yuma.flaccore.streaming.MonochromeStreamResolver {
        return re.muwmix.yuma.flaccore.streaming.MonochromeStreamResolver(
            source = source,
            config = config,
        )
    }

    @Singleton
    @Provides
    fun provideAddonConfigStore(
        impl: re.muwmix.yuma.lossless.AddonConfigStoreImpl,
    ): re.muwmix.yuma.addons.AddonConfigStore = impl

    @Singleton
    @Provides
    fun provideAddonManager(
        store: re.muwmix.yuma.addons.AddonConfigStore,
    ): re.muwmix.yuma.addons.AddonManager {
        return re.muwmix.yuma.addons.AddonManager(configStore = store)
    }

    @Singleton
    @Provides
    fun provideFlacStreamRegistry(
        qbdlxResolver: re.muwmix.yuma.flaccore.streaming.QbdlxStreamResolver,
        monochromeResolver: re.muwmix.yuma.flaccore.streaming.MonochromeStreamResolver,
        monochromeConfig: re.muwmix.yuma.flaccore.monochrome.MonochromeConfig,
        addonManager: re.muwmix.yuma.addons.AddonManager,
    ): re.muwmix.yuma.flaccore.streaming.FlacStreamRegistry {
        return re.muwmix.yuma.flaccore.streaming.FlacStreamRegistry(
            qbdlx = { q, ql -> qbdlxResolver.resolve(q, ql) },
            monochrome = { q, ql -> monochromeResolver.resolve(q, ql) },
            providerOrder = { monochromeConfig.providerOrder() },
            dynamicResolvers = { addonManager.getResolvers() },
        )
    }

    @Singleton
    @Provides
    fun provideLosslessStreamResolver(
        registry: re.muwmix.yuma.flaccore.streaming.FlacStreamRegistry
    ): re.muwmix.yuma.playback.resolvers.LosslessStreamResolver {
        return re.muwmix.yuma.lossless.FlacCoreLosslessStreamResolver(registry)
    }
}


private const val CacheSizeBytesPerMegabyte = 1024L * 1024L

private fun cacheSizeMegabytesToBytes(sizeMegabytes: Int): Long = sizeMegabytes.toLong().coerceAtLeast(0L) * CacheSizeBytesPerMegabyte
