package com.yuma.data

import com.yuma.db.YumaDatabase
import com.yuma.db.YumaDatabase_Impl
import com.yuma.domain.model.*
import com.yuma.domain.repository.*
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths
import java.security.Key
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Desktop (JVM) repository implementations using SQLDelight + JDBC + file-based secure storage
 */

class DesktopSettingsRepository(
    private val configDir: File,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : SettingsRepository {

    private val settingsFile = File(configDir, "settings.json")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private var cache = mutableMapOf<String, String>()

    init {
        loadCache()
    }

    private fun loadCache() {
        if (settingsFile.exists()) {
            try {
                val content = settingsFile.readText()
                cache = json.decodeFromString<Map<String, String>>(content)
            } catch (e: Exception) {
                cache = mutableMapOf()
            }
        }
    }

    private fun saveCache() {
        configDir.mkdirs()
        settingsFile.writeText(json.encodeToString(cache))
    }

    override suspend fun getString(key: String, default: String): Result<String> = withContext(dispatcher) {
        Result.success(cache[key] ?: default)
    }

    override suspend fun setString(key: String, value: String): Result<Unit> = withContext(dispatcher) {
        cache[key] = value
        saveCache()
        Result.success(Unit)
    }

    override suspend fun getBoolean(key: String, default: Boolean): Result<Boolean> = withContext(dispatcher) {
        Result.success(cache[key]?.toBooleanOrNull() ?: default)
    }

    override suspend fun setBoolean(key: String, value: Boolean): Result<Unit> = withContext(dispatcher) {
        cache[key] = value.toString()
        saveCache()
        Result.success(Unit)
    }

    override suspend fun getInt(key: String, default: Int): Result<Int> = withContext(dispatcher) {
        Result.success(cache[key]?.toIntOrNull() ?: default)
    }

    override suspend fun setInt(key: String, value: Int): Result<Unit> = withContext(dispatcher) {
        cache[key] = value.toString()
        saveCache()
        Result.success(Unit)
    }

    override suspend fun getLong(key: String, default: Long): Result<Long> = withContext(dispatcher) {
        Result.success(cache[key]?.toLongOrNull() ?: default)
    }

    override suspend fun setLong(key: String, value: Long): Result<Unit> = withContext(dispatcher) {
        cache[key] = value.toString()
        saveCache()
        Result.success(Unit)
    }

    override suspend fun remove(key: String): Result<Unit> = withContext(dispatcher) {
        cache.remove(key)
        saveCache()
        Result.success(Unit)
    }

    override fun observeString(key: String): Flow<String> = asFlow {
        emit(cache[key] ?: "")
    }.distinctUntilChanged()

    override fun observeBoolean(key: String): Flow<Boolean> = asFlow {
        emit(cache[key]?.toBooleanOrNull() ?: false)
    }.distinctUntilChanged()

    override fun observeInt(key: String): Flow<Int> = asFlow {
        emit(cache[key]?.toIntOrNull() ?: 0)
    }.distinctUntilChanged()
}

class DesktopSecureStorageRepository(
    private val configDir: File,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : SecureStorageRepository {

    private val keyFile = File(configDir, ".master_key")
    private val secretsFile = File(configDir, "secrets.enc")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private var masterKey: SecretKey? = null
    private var cache = mutableMapOf<String, String>()

    init {
        loadOrCreateMasterKey()
        loadSecrets()
    }

    private fun loadOrCreateMasterKey() {
        if (keyFile.exists()) {
            try {
                val keyBytes = keyFile.readBytes()
                masterKey = SecretKeySpec(keyBytes, "AES")
            } catch (e: Exception) {
                generateNewMasterKey()
            }
        } else {
            generateNewMasterKey()
        }
    }

    private fun generateNewMasterKey() {
        val keyGen = KeyGenerator.getInstance("AES")
        keyGen.init(256)
        masterKey = keyGen.generateKey()
        keyFile.writeBytes(masterKey!!.encoded)
    }

    private fun loadSecrets() {
        if (secretsFile.exists()) {
            try {
                val encrypted = secretsFile.readBytes()
                val decrypted = decrypt(encrypted)
                cache = json.decodeFromString<Map<String, String>>(decrypted)
            } catch (e: Exception) {
                cache = mutableMapOf()
            }
        }
    }

    private fun saveSecrets() {
        configDir.mkdirs()
        val encrypted = encrypt(json.encodeToString(cache))
        secretsFile.writeBytes(encrypted)
    }

    private fun encrypt(data: String): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val iv = ByteArray(12)
        SecureRandom().nextBytes(iv)
        val spec = GCMParameterSpec(128, iv)
        cipher.init(Cipher.ENCRYPT_MODE, masterKey!!, spec)
        val encrypted = cipher.doFinal(data.toByteArray())
        return iv + encrypted
    }

    private fun decrypt(data: ByteArray): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val iv = data.copyOfRange(0, 12)
        val encrypted = data.copyOfRange(12, data.size)
        val spec = GCMParameterSpec(128, iv)
        cipher.init(Cipher.DECRYPT_MODE, masterKey!!, spec)
        val decrypted = cipher.doFinal(encrypted)
        return String(decrypted)
    }

    override suspend fun save(key: String, value: String): Result<Unit> = withContext(dispatcher) {
        cache[key] = value
        saveSecrets()
        Result.success(Unit)
    }

    override suspend fun get(key: String): Result<String?> = withContext(dispatcher) {
        Result.success(cache[key])
    }

    override suspend fun delete(key: String): Result<Unit> = withContext(dispatcher) {
        cache.remove(key)
        saveSecrets()
        Result.success(Unit)
    }

    override suspend fun contains(key: String): Result<Boolean> = withContext(dispatcher) {
        Result.success(cache.containsKey(key))
    }

    override suspend fun clear(): Result<Unit> = withContext(dispatcher) {
        cache.clear()
        saveSecrets()
        Result.success(Unit)
    }
}

// SQLDelight Database Driver for Desktop
object DesktopDatabaseDriver {
    fun createDatabase(configDir: File): YumaDatabase {
        val dbFile = File(configDir, "yuma.db")
        configDir.mkdirs()

        val driver = org.sqldelight.db.SqlDriver(
            org.sqldelight.jdbc.JdbcSqlDriver(
                "jdbc:sqlite:${dbFile.absolutePath}",
                org.sqlite.JDBC::class.java
            )
        )

        return YumaDatabase(driver)
    }
}