package moe.rukamori.archivetune.kmp

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.yuma.data.DesktopDatabaseDriver
import com.yuma.db.YumaDatabase
import com.yuma.domain.model.*
import com.yuma.domain.repository.*
import com.yuma.download.DownloadManager
import com.yuma.download.PlaylistConverter
import com.yuma.flac.FlacTagger
import com.yuma.network.ApiClients
import com.yuma.network.spotify.SpotifyApi
import com.yuma.network.tidal.TidalApi
import com.yuma.tidal.download.TidalDownloader
import com.yuma.tidal.matching.TidalTrackMatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.datetime.Clock
import kotlinx.serialization.json.Json
import java.io.File

/**
 * KMP Integration Module for Android
 * Bridges the new KMP shared modules with the existing Yuma Android app
 */
object KmpModule {

    @Volatile
    private var INSTANCE: KmpModule.Instance? = null

    fun getInstance(context: Context): Instance {
        return INSTANCE ?: synchronized(this) {
            INSTANCE ?: Instance(context).also { INSTANCE = it }
        }
    }

    class Instance(private val context: Context) {

        private val configDir = File(context.filesDir, "kmp-shared").apply { mkdirs() }
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

        // Repositories
        val settingsRepo: SettingsRepository = AndroidSettingsRepository(context)
        val secureRepo: SecureStorageRepository = AndroidSecureStorageRepository(context)
        val db: YumaDatabase = AndroidDatabaseProvider.getDatabase(context)

        // Network
        val apiClients = ApiClients
        val tidalApi = TidalApi(Dispatchers.IO, { getTidalTokens()?.accessToken?.let { TidalAuthTokens(accessToken = it) } })
        val spotifyApi = SpotifyApi(Dispatchers.IO, { getSpotifyToken() })
        val flacTagger = FlacTagger()
        val tidalMatcher = TidalTrackMatcher(tidalApi, Dispatchers.IO)
        val tidalDownloader = TidalDownloader(tidalApi, flacTagger, Dispatchers.IO)

        // Download & Conversion
        val downloadManager: DownloadManager by lazy {
            DownloadManager(tidalDownloader, flacTagger, AndroidDownloadRepository(db), settingsRepo)
        }

        val playlistConverter: PlaylistConverter by lazy {
            PlaylistConverter(spotifyApi, tidalMatcher, tidalDownloader, downloadManager)
        }

        private fun getTidalTokens(): TidalAuthTokens? = runBlocking {
            secureRepo.get("tidal_tokens").getOrNull()?.let { json ->
                Json { ignoreUnknownKeys = true }.decodeFromString<TidalAuthTokens>(json)
            }
        }

        private fun getSpotifyToken(): SpotifyAuthToken? = runBlocking {
            secureRepo.get("spotify_token").getOrNull()?.let { json ->
                Json { ignoreUnknownKeys = true }.decodeFromString<SpotifyAuthToken>(json)
            }
        }
    }
}

// Android Settings Repository using DataStore
class AndroidSettingsRepository(
    private val context: Context
) : SettingsRepository {

    private val dataStore = context.preferencesDataStore("yuma_kmp_settings")

    override suspend fun getString(key: String, default: String): Result<String> {
        return try {
            Result.success(dataStore.data.map { prefs ->
                prefs[stringPreferencesKey(key)] ?: default
            }.first())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun setString(key: String, value: String): Result<Unit> {
        return try {
            dataStore.edit { prefs ->
                prefs[stringPreferencesKey(key)] = value
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getBoolean(key: String, default: Boolean): Result<Boolean> {
        return try {
            Result.success(dataStore.data.map { prefs ->
                prefs[androidx.datastore.preferences.core.booleanPreferencesKey(key)] ?: default
            }.first())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun setBoolean(key: String, value: Boolean): Result<Unit> {
        return try {
            dataStore.edit { prefs ->
                prefs[androidx.datastore.preferences.core.booleanPreferencesKey(key)] = value
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getInt(key: String, default: Int): Result<Int> {
        return try {
            Result.success(dataStore.data.map { prefs ->
                prefs[androidx.datastore.preferences.core.intPreferencesKey(key)] ?: default
            }.first())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun setInt(key: String, value: Int): Result<Unit> {
        return try {
            dataStore.edit { prefs ->
                prefs[androidx.datastore.preferences.core.intPreferencesKey(key)] = value
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getLong(key: String, default: Long): Result<Long> {
        return try {
            Result.success(dataStore.data.map { prefs ->
                prefs[androidx.datastore.preferences.core.longPreferencesKey(key)] ?: default
            }.first())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun setLong(key: String, value: Long): Result<Unit> {
        return try {
            dataStore.edit { prefs ->
                prefs[androidx.datastore.preferences.core.longPreferencesKey(key)] = value
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun remove(key: String): Result<Unit> {
        return try {
            dataStore.edit { prefs ->
                prefs.remove(stringPreferencesKey(key))
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun observeString(key: String) = dataStore.data.map { prefs ->
        prefs[stringPreferencesKey(key)] ?: ""
    }.distinctUntilChanged()

    override fun observeBoolean(key: String) = dataStore.data.map { prefs ->
        prefs[androidx.datastore.preferences.core.booleanPreferencesKey(key)] ?: false
    }.distinctUntilChanged()

    override fun observeInt(key: String) = dataStore.data.map { prefs ->
        prefs[androidx.datastore.preferences.core.intPreferencesKey(key)] ?: 0
    }.distinctUntilChanged()
}

// Android Secure Storage using EncryptedSharedPreferences
class AndroidSecureStorageRepository(
    private val context: Context
) : SecureStorageRepository {

    private val masterKey by lazy {
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
    }

    private val encryptedPrefs by lazy {
        EncryptedSharedPreferences.create(
            "yuma_kmp_secure",
            masterKey,
            context,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    override suspend fun save(key: String, value: String): Result<Unit> {
        return try {
            encryptedPrefs.edit().putString(key, value).apply()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun get(key: String): Result<String?> {
        return try {
            Result.success(encryptedPrefs.getString(key, null))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun delete(key: String): Result<Unit> {
        return try {
            encryptedPrefs.edit().remove(key).apply()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun contains(key: String): Result<Boolean> {
        return try {
            Result.success(encryptedPrefs.contains(key))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun clear(): Result<Unit> {
        return try {
            encryptedPrefs.edit().clear().apply()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

// Android Database Provider
object AndroidDatabaseProvider {
    @Volatile
    private var INSTANCE: YumaDatabase? = null

    fun getDatabase(context: Context): YumaDatabase {
        return INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                YumaDatabase::class.java,
                "yuma_kmp.db"
            ).fallbackToDestructiveMigration()
                .build().also { INSTANCE = it }
        }
    }
}

// Android Download Repository using Room
class AndroidDownloadRepository(
    private val db: YumaDatabase
) : DownloadRepository {

    override suspend fun getDownloadQueue(): Result<List<DownloadTask>> {
        return try {
            // Query from Room database
            Result.success(emptyList()) // TODO: Implement actual query
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun addDownload(task: DownloadTask): Result<Unit> {
        return try {
            // Insert into Room database
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun pauseDownload(ids: Collection<String>): Result<Unit> {
        return try {
            // Update status in Room
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun resumeDownload(ids: Collection<String>): Result<Unit> {
        return try {
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun cancelDownload(ids: Collection<String>): Result<Unit> {
        return try {
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun clearCompleted(): Result<Int> {
        return Result.success(0)
    }

    override suspend fun clearFailed(): Result<Int> {
        return Result.success(0)
    }

    override fun observeDownloads() = kotlinx.coroutines.flow.flowOf(emptyList())

    override fun observeDownload(id: String) = kotlinx.coroutines.flow.flowOf(null)
}