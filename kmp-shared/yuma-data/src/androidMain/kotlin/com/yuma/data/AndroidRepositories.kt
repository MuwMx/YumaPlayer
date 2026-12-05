package com.yuma.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.rxjava3.RxDataStore
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.yuma.db.YumaDatabase
import com.yuma.db.YumaDatabase_Impl
import com.yuma.domain.model.*
import com.yuma.domain.repository.*
import io.reactivex.rxjava3.core.Completable
import io.reactivex.rxjava3.core.Flowable
import io.reactivex.rxjava3.core.Single
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.Json
import java.util.concurrent.Executors

/**
 * Android-specific repository implementations using Room, DataStore, EncryptedSharedPreferences
 */

// Type converters for Room
class Converters {
    @TypeConverters
    companion object {
        @androidx.room.TypeConverter
        fun localDateTimeToLong(date: LocalDateTime?): Long? = date?.toEpochMilliseconds(Clock.System.now().timeZone)

        @androidx.room.TypeConverter
        fun longToLocalDateTime(millis: Long?): LocalDateTime? = millis?.let { LocalDateTime.ofInstant(it, Clock.System.now().timeZone) }

        @androidx.room.TypeConverter
        fun audioQualityToInt(quality: AudioQuality): Int = quality.ordinal

        @androidx.room.TypeConverter
        fun intToAudioQuality(ordinal: Int): AudioQuality = AudioQuality.values()[ordinal.coerceIn(0, AudioQuality.values().lastIndex)]

        @androidx.room.TypeConverter
        fun audioFormatToInt(format: AudioFormat): Int = format.ordinal

        @androidx.room.TypeConverter
        fun intToAudioFormat(ordinal: Int): AudioFormat = AudioFormat.values()[ordinal.coerceIn(0, AudioFormat.values().lastIndex)]

        @androidx.room.TypeConverter
        fun sourceServiceToInt(service: SourceService): Int = service.ordinal

        @androidx.room.TypeConverter
        fun intToSourceService(ordinal: Int): SourceService = SourceService.values()[ordinal.coerceIn(0, SourceService.values().lastIndex)]

        @androidx.room.TypeConverter
        fun downloadStatusToInt(status: DownloadStatus): Int = status.ordinal

        @androidx.room.TypeConverter
        fun intToDownloadStatus(ordinal: Int): DownloadStatus = DownloadStatus.values()[ordinal.coerceIn(0, DownloadStatus.values().lastIndex)]

        @androidx.room.TypeConverter
        fun trackCreditsToJson(credits: TrackCredits?): String? = credits?.let { Json { ignoreUnknownKeys = true }.encodeToString(it) }

        @androidx.room.TypeConverter
        fun jsonToTrackCredits(json: String?): TrackCredits? = json?.let { Json { ignoreUnknownKeys = true }.decodeFromString<TrackCredits>(it) }

        @androidx.room.TypeConverter
        fun mapToJson(map: Map<String, String>?): String? = map?.let { Json { ignoreUnknownKeys = true }.encodeToString(it) }

        @androidx.room.TypeConverter
        fun jsonToMap(json: String?): Map<String, String>? = json?.let { Json { ignoreUnknownKeys = true }.decodeFromString<Map<String, String>>(it) }

        @androidx.room.TypeConverter
        fun listToJson(list: List<String>?): String? = list?.let { Json { ignoreUnknownKeys = true }.encodeToString(it) }

        @androidx.room.TypeConverter
        fun jsonToList(json: String?): List<String>? = json?.let { Json { ignoreUnknownKeys = true }.decodeFromString<List<String>>(it) }
    }
}

@Database(entities = [], version = 1, exportSchema = false)
@TypeConverters(Converters::class)
abstract class YumaRoomDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun albumDao(): AlbumDao
    abstract fun artistDao(): ArtistDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun downloadDao(): DownloadDao
    abstract fun settingsDao(): SettingsDao
    abstract fun secureStorageDao(): SecureStorageDao
    abstract fun conversionHistoryDao(): ConversionHistoryDao
    abstract fun lyricsCacheDao(): LyricsCacheDao
}

// DAOs would be defined here - simplified for brevity
// In practice, these would be generated from SQLDelight or defined as Room DAOs

// Settings Repository using DataStore
class AndroidSettingsRepository(
    private val context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : SettingsRepository {

    private val dataStore = context.preferencesDataStore("yuma_settings")

    override suspend fun getString(key: String, default: String): Result<String> = withContext(dispatcher) {
        try {
            val value = dataStore.data.map { prefs ->
                prefs[stringPreferencesKey(key)] ?: default
            }.first()
            Result.success(value)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun setString(key: String, value: String): Result<Unit> = withContext(dispatcher) {
        try {
            dataStore.edit { prefs ->
                prefs[stringPreferencesKey(key)] = value
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getBoolean(key: String, default: Boolean): Result<Boolean> = withContext(dispatcher) {
        try {
            val value = dataStore.data.map { prefs ->
                prefs[androidx.datastore.preferences.core.booleanPreferencesKey(key)] ?: default
            }.first()
            Result.success(value)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun setBoolean(key: String, value: Boolean): Result<Unit> = withContext(dispatcher) {
        try {
            dataStore.edit { prefs ->
                prefs[androidx.datastore.preferences.core.booleanPreferencesKey(key)] = value
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getInt(key: String, default: Int): Result<Int> = withContext(dispatcher) {
        try {
            val value = dataStore.data.map { prefs ->
                prefs[androidx.datastore.preferences.core.intPreferencesKey(key)] ?: default
            }.first()
            Result.success(value)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun setInt(key: String, value: Int): Result<Unit> = withContext(dispatcher) {
        try {
            dataStore.edit { prefs ->
                prefs[androidx.datastore.preferences.core.intPreferencesKey(key)] = value
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getLong(key: String, default: Long): Result<Long> = withContext(dispatcher) {
        try {
            val value = dataStore.data.map { prefs ->
                prefs[androidx.datastore.preferences.core.longPreferencesKey(key)] ?: default
            }.first()
            Result.success(value)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun setLong(key: String, value: Long): Result<Unit> = withContext(dispatcher) {
        try {
            dataStore.edit { prefs ->
                prefs[androidx.datastore.preferences.core.longPreferencesKey(key)] = value
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun remove(key: String): Result<Unit> = withContext(dispatcher) {
        try {
            dataStore.edit { prefs ->
                prefs.remove(stringPreferencesKey(key))
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun observeString(key: String): Flow<String> = dataStore.data.map { prefs ->
        prefs[stringPreferencesKey(key)] ?: ""
    }.distinctUntilChanged()

    override fun observeBoolean(key: String): Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[androidx.datastore.preferences.core.booleanPreferencesKey(key)] ?: false
    }.distinctUntilChanged()

    override fun observeInt(key: String): Flow<Int> = dataStore.data.map { prefs ->
        prefs[androidx.datastore.preferences.core.intPreferencesKey(key)] ?: 0
    }.distinctUntilChanged()
}

// Secure Storage using EncryptedSharedPreferences
class AndroidSecureStorageRepository(
    private val context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : SecureStorageRepository {

    private val masterKey by lazy {
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
    }

    private val encryptedPrefs by lazy {
        EncryptedSharedPreferences.create(
            "yuma_secure",
            masterKey,
            context,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    override suspend fun save(key: String, value: String): Result<Unit> = withContext(dispatcher) {
        try {
            encryptedPrefs.edit().putString(key, value).apply()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun get(key: String): Result<String?> = withContext(dispatcher) {
        try {
            val value = encryptedPrefs.getString(key, null)
            Result.success(value)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun delete(key: String): Result<Unit> = withContext(dispatcher) {
        try {
            encryptedPrefs.edit().remove(key).apply()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun contains(key: String): Result<Boolean> = withContext(dispatcher) {
        try {
            Result.success(encryptedPrefs.contains(key))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun clear(): Result<Unit> = withContext(dispatcher) {
        try {
            encryptedPrefs.edit().clear().apply()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

// Database instance provider
object DatabaseProvider {
    @Volatile
    private var INSTANCE: YumaDatabase? = null

    fun getDatabase(context: Context): YumaDatabase {
        return INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                YumaDatabase::class.java,
                "yuma.db"
            ).fallbackToDestructiveMigration()
                .build().also { INSTANCE = it }
        }
    }
}