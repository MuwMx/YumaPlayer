// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.spotify.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import timber.log.Timber
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class SpotifySessionVault(
    context: Context,
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    data class CachedTokens(
        val accessToken: String,
        val accessUntilMs: Long,
        val clientToken: String,
        val clientUntilMs: Long,
        val domains: Set<String>,
    )

    fun deviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() }
        if (existing != null) return existing
        val generated = UUID.randomUUID().toString()
        prefs.edit { putString(KEY_DEVICE_ID, generated) }
        return generated
    }

    fun hasCredential(): Boolean = !prefs.getString(KEY_CREDENTIAL, null).isNullOrBlank()

    fun loadCredential(): SpotifyStoredCredential? {
        val blob = prefs.getString(KEY_CREDENTIAL, null) ?: return null
        val key = existingKey() ?: run {
            clear()
            return null
        }
        return try {
            val bytes = Base64.decode(blob, Base64.NO_WRAP)
            require(bytes.size > IV_SIZE)
            val clear =
                Cipher.getInstance(CIPHER).run {
                    init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, bytes.copyOfRange(0, IV_SIZE)))
                    doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE)
                }
            try {
                val json = JSONObject(clear.decodeToString())
                val username = json.getString("username")
                val credBytes = Base64.decode(json.getString("credential"), Base64.NO_WRAP)
                if (username.isBlank() || credBytes.isEmpty()) null else SpotifyStoredCredential(username, credBytes)
            } finally {
                clear.fill(0)
            }
        } catch (e: GeneralSecurityException) {
            Timber.tag(TAG).w("stage=vault action=purge_corrupt_credential reason=%s", e::class.simpleName)
            clear()
            null
        } catch (e: JSONException) {
            Timber.tag(TAG).w("stage=vault action=purge_corrupt_credential reason=%s", e::class.simpleName)
            clear()
            null
        } catch (e: IllegalArgumentException) {
            Timber.tag(TAG).w("stage=vault action=purge_corrupt_credential reason=%s", e::class.simpleName)
            clear()
            null
        }
    }

    fun saveCredential(credential: SpotifyStoredCredential) {
        val key = getOrCreateKey()
        val clear =
            JSONObject()
                .put("username", credential.username)
                .put("credential", Base64.encodeToString(credential.bytes, Base64.NO_WRAP))
                .toString()
                .encodeToByteArray()
        val blob =
            try {
                Cipher.getInstance(CIPHER).run {
                    init(Cipher.ENCRYPT_MODE, key)
                    check(iv.size == IV_SIZE)
                    iv + doFinal(clear)
                }
            } finally {
                clear.fill(0)
            }
        prefs.edit { putString(KEY_CREDENTIAL, Base64.encodeToString(blob, Base64.NO_WRAP)) }
    }

    fun saveTokens(
        accessToken: String,
        accessUntilMs: Long,
        clientToken: String,
        clientUntilMs: Long,
        domains: Set<String>,
    ) {
        val key = existingKey() ?: return
        val payload =
            JSONObject()
                .put("version", SpotifyAndroidIdentity.CLIENT_VERSION)
                .put("access", accessToken)
                .put("accessUntil", accessUntilMs)
                .put("client", clientToken)
                .put("clientUntil", clientUntilMs)
                .put("domains", JSONArray(domains.toList()))
                .toString()
                .encodeToByteArray()
        val blob =
            try {
                Cipher.getInstance(CIPHER).run {
                    init(Cipher.ENCRYPT_MODE, key)
                    check(iv.size == IV_SIZE)
                    iv + doFinal(payload)
                }
            } finally {
                payload.fill(0)
            }
        prefs.edit { putString(KEY_TOKENS, Base64.encodeToString(blob, Base64.NO_WRAP)) }
    }

    fun loadTokens(): CachedTokens? {
        val blob = prefs.getString(KEY_TOKENS, null) ?: return null
        val key = existingKey() ?: return null
        return try {
            val bytes = Base64.decode(blob, Base64.NO_WRAP)
            if (bytes.size <= IV_SIZE) return null
            val clear =
                Cipher.getInstance(CIPHER).run {
                    init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, bytes.copyOfRange(0, IV_SIZE)))
                    doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE)
                }
            try {
                val json = JSONObject(clear.decodeToString())
                if (json.optString("version") != SpotifyAndroidIdentity.CLIENT_VERSION) {
                    return null
                }
                val domainsArray = json.optJSONArray("domains") ?: JSONArray()
                val domains =
                    buildSet {
                        for (i in 0 until domainsArray.length()) {
                            domainsArray.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                CachedTokens(
                    accessToken = json.getString("access"),
                    accessUntilMs = json.getLong("accessUntil"),
                    clientToken = json.getString("client"),
                    clientUntilMs = json.getLong("clientUntil"),
                    domains = domains,
                )
            } finally {
                clear.fill(0)
            }
        } catch (_: GeneralSecurityException) {
            prefs.edit { remove(KEY_TOKENS) }
            null
        } catch (_: JSONException) {
            prefs.edit { remove(KEY_TOKENS) }
            null
        } catch (_: IllegalArgumentException) {
            prefs.edit { remove(KEY_TOKENS) }
            null
        }
    }

    fun clear() {
        prefs.edit {
            remove(KEY_CREDENTIAL)
            remove(KEY_TOKENS)
        }
    }

    private fun existingKey(): SecretKey? =
        keyStore().getKey(KEY_ALIAS, null) as? SecretKey

    private fun getOrCreateKey(): SecretKey =
        existingKey()
            ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).apply {
                init(
                    KeyGenParameterSpec.Builder(
                        KEY_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .build(),
                )
            }.generateKey()

    private fun keyStore(): KeyStore =
        KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private companion object {
        const val TAG = "SpotifyAuth"
        const val PREFS_NAME = "spotify_login5_vault"
        const val KEY_DEVICE_ID = "device_id"
        const val KEY_CREDENTIAL = "login5"
        const val KEY_TOKENS = "tokens"
        const val KEY_ALIAS = "spotify-login5-v1"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val CIPHER = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        const val GCM_TAG_BITS = 128
    }
}
