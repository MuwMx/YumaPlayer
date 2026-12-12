// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.flaccore.qbdlx

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import re.muwmix.yuma.flaccore.FlacConfig
import re.muwmix.yuma.flaccore.FlacKvStore

class QbdlxCredentialStoreLoginTest {
    private class MemoryKvStore : FlacKvStore {
        val data = ConcurrentHashMap<String, String>()
        override suspend fun get(key: String): String? = data[key]
        override suspend fun put(key: String, value: String?) {
            if (value == null) data.remove(key) else data[key] = value
        }
    }

    private val emptyConfig = object : FlacConfig {
        override suspend fun qbdlxEnabled() = true
        override suspend fun qobuzEnabled() = true
        override suspend fun qbdlxAppId() = "111111111"
        override suspend fun qbdlxAppSecret() = "primary_secret"
        override suspend fun qbdlxTokenPool() = ""
    }

    @Test
    fun `setUserCredential stores login, prioritizes activeToken, and resolves signingFor`() = runTest {
        val kv = MemoryKvStore()
        val store = QbdlxCredentialStore(
            config = emptyConfig,
            kvStore = kv,
            poolProvider = QbdlxPoolProvider { "pool_tok:US" },
        )

        store.setUserCredential(
            token = "login_tok",
            appId = "999999999",
            appSecret = "login_secret_32chars",
            email = "user@example.com",
        )

        assertTrue(store.hasLogin())
        assertTrue(store.loginLive())
        assertEquals("user@example.com", store.connectedEmail())
        assertEquals("login_tok", store.activeToken())
        assertEquals(QbdlxSigning("999999999", "login_secret_32chars"), store.signingFor("login_tok"))
        assertEquals(QbdlxSigning("111111111", "primary_secret"), store.signingFor("pool_tok"))
    }

    @Test
    fun `clearUserCredential removes login state and falls back to pool`() = runTest {
        val kv = MemoryKvStore()
        val store = QbdlxCredentialStore(
            config = emptyConfig,
            kvStore = kv,
            poolProvider = QbdlxPoolProvider { "pool_tok:US" },
        )
        store.setUserCredential("login_tok", "999999999", "login_secret", "user@example.com")

        store.clearUserCredential()

        assertFalse(store.hasLogin())
        assertFalse(store.loginLive())
        assertNull(store.connectedEmail())
        assertEquals("pool_tok", store.activeToken())
    }

    @Test
    fun `allDead accounts for live login token`() = runTest {
        val kv = MemoryKvStore()
        val store = QbdlxCredentialStore(
            config = emptyConfig,
            kvStore = kv,
            poolProvider = QbdlxPoolProvider { "" },
        )
        assertTrue(store.allDead())

        store.setUserCredential("login_tok", "999999999", "login_secret", "user@example.com")
        assertFalse(store.allDead())

        store.markDead("login_tok")
        assertTrue(store.allDead())
    }

    @Test
    fun `migrates pasted_token to login slot once when webCreds succeeds`() = runTest {
        val kv = MemoryKvStore()
        kv.put("pasted_token", "legacy_pasted")
        val store = QbdlxCredentialStore(
            config = emptyConfig,
            kvStore = kv,
            poolProvider = QbdlxPoolProvider { "" },
            webCreds = QobuzWebCredentials { QobuzWebCreds("222222222", "abcdef0123456789abcdef0123456789") },
        )

        assertEquals("legacy_pasted", store.activeToken())
        assertEquals(
            QbdlxLoginCredential("legacy_pasted", "222222222", "abcdef0123456789abcdef0123456789"),
            store.loginCredential(),
        )
        assertNull(kv.get("pasted_token"))
    }

    @Test
    fun `keeps pasted_token when webCreds fetch fails during migration`() = runTest {
        val kv = MemoryKvStore()
        kv.put("pasted_token", "legacy_pasted")
        val store = QbdlxCredentialStore(
            config = emptyConfig,
            kvStore = kv,
            poolProvider = QbdlxPoolProvider { "" },
            webCreds = QobuzWebCredentials { null },
        )

        assertEquals("legacy_pasted", store.activeToken())
        assertNull(store.loginCredential())
        assertEquals("legacy_pasted", kv.get("pasted_token"))
    }
}
