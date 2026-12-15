/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.lossless

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import re.muwmix.yuma.constants.MonochromeSessionExpiresKey
import re.muwmix.yuma.constants.MonochromeSessionKey
import re.muwmix.yuma.flaccore.monochrome.MonochromeSessionProvider
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.getAsync
import re.muwmix.yuma.utils.getCleanChromeUserAgent
import timber.log.Timber
import java.util.concurrent.TimeUnit

class WebViewMonochromeSessionProvider(
    private val context: Context,
) : MonochromeSessionProvider {

    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedSession: String? = null

    @Volatile
    private var cachedExpiresSec: Long = 0L

    @Volatile
    private var lastFailureMs: Long = 0L

    override suspend fun getSession(forceRefresh: Boolean): String? = mutex.withLock {
        val nowSec = System.currentTimeMillis() / 1000L

        if (!forceRefresh) {
            val stored = context.dataStore.getAsync(MonochromeSessionKey, "").ifBlank { null }
            val storedExp = context.dataStore.getAsync(MonochromeSessionExpiresKey, "").toLongOrNull() ?: 0L
            if (!stored.isNullOrBlank() && storedExp > cachedExpiresSec && storedExp - RENEW_MARGIN_SECS > nowSec) {
                cachedSession = stored
                cachedExpiresSec = storedExp
                lastFailureMs = 0L
                return@withLock stored
            }
            val mem = cachedSession
            if (!mem.isNullOrBlank() && cachedExpiresSec - RENEW_MARGIN_SECS > nowSec) {
                return@withLock mem
            }
            if (!stored.isNullOrBlank() && storedExp - RENEW_MARGIN_SECS > nowSec) {
                cachedSession = stored
                cachedExpiresSec = storedExp
                lastFailureMs = 0L
                return@withLock stored
            }
            if (System.currentTimeMillis() - lastFailureMs < FAILURE_COOLDOWN_MS) {
                return@withLock mem ?: stored
            }
        }

        val token = solveTurnstileToken()
        if (token.isNullOrBlank()) {
            lastFailureMs = System.currentTimeMillis()
            Timber.tag(TAG).w("Turnstile token acquisition failed or timed out")
            return@withLock null
        }

        val created = exchangeTokenForSession(token)
        if (created == null) {
            lastFailureMs = System.currentTimeMillis()
            return@withLock null
        }

        cachedSession = created.first
        cachedExpiresSec = created.second
        context.dataStore.edit { prefs ->
            prefs[MonochromeSessionKey] = created.first
            prefs[MonochromeSessionExpiresKey] = created.second.toString()
        }
        Timber.tag(TAG).i("Acquired fresh Monochrome session (expires=${created.second})")
        created.first
    }

    override suspend fun invalidateSession() {
        mutex.withLock {
            cachedSession = null
            cachedExpiresSec = 0L
            lastFailureMs = 0L
            context.dataStore.edit { prefs ->
                prefs.remove(MonochromeSessionKey)
                prefs.remove(MonochromeSessionExpiresKey)
            }
        }
    }

    // monochrome.st requires JavaScript to execute the Cloudflare Turnstile challenge.
    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun solveTurnstileToken(): String? {
        val deferred = CompletableDeferred<String?>()
        var webView: WebView? = null
        try {
            withContext(Dispatchers.Main) {
                val wv = WebView(context.applicationContext)
                webView = wv
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
                wv.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    cacheMode = WebSettings.LOAD_DEFAULT
                    userAgentString = getCleanChromeUserAgent(context)
                }
                wv.webViewClient = WebViewClient()
                wv.addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onToken(token: String) {
                            if (!deferred.isCompleted) deferred.complete(token)
                        }

                        @JavascriptInterface
                        fun onError(reason: String) {
                            Timber.tag(TAG).w("Turnstile JS error: $reason")
                            if (!deferred.isCompleted) deferred.complete(null)
                        }
                    },
                    "YumaMonoBridge",
                )
                wv.loadDataWithBaseURL(
                    CHALLENGE_ORIGIN,
                    TURNSTILE_HTML,
                    "text/html",
                    "UTF-8",
                    null,
                )
            }
            return withTimeoutOrNull(CHALLENGE_TIMEOUT_MS) { deferred.await() }
        } catch (t: Throwable) {
            Timber.tag(TAG).e(t, "Failed to run Turnstile WebView")
            return null
        } finally {
            withContext(Dispatchers.Main) {
                runCatching {
                    webView?.stopLoading()
                    webView?.removeJavascriptInterface("YumaMonoBridge")
                    webView?.destroy()
                }
            }
        }
    }

    private suspend fun exchangeTokenForSession(token: String): Pair<String, Long>? =
        withContext(Dispatchers.IO) {
            runCatching {
                val escaped = token.replace("\\", "\\\\").replace("\"", "\\\"")
                val payload = "{\"token\":\"$escaped\"}"
                val request = Request.Builder()
                    .url(SESSION_ENDPOINT)
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .header("User-Agent", getCleanChromeUserAgent(context))
                    .header("Origin", "https://monochrome.st")
                    .header("Referer", "https://monochrome.st/")
                    .build()
                httpClient.newCall(request).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        Timber.tag(TAG).w("Session endpoint returned ${resp.code}: $body")
                        return@runCatching null
                    }
                    val obj = json.parseToJsonElement(body) as? JsonObject ?: return@runCatching null
                    val session = (obj["session"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                    if (session.isBlank()) {
                        Timber.tag(TAG).w("Empty session returned from $SESSION_ENDPOINT")
                        return@runCatching null
                    }
                    val nowSec = System.currentTimeMillis() / 1000L
                    val expires = (obj["expires"] as? JsonPrimitive)?.longOrNull
                        ?: (nowSec + DEFAULT_TTL_SECS)
                    session to expires
                }
            }.onFailure {
                Timber.tag(TAG).e(it, "Session exchange failed")
            }.getOrNull()
        }

    private companion object {
        const val TAG = "MonochromeSession"
        const val SESSION_ENDPOINT = "https://apiv2.monochrome.st/session"
        const val CHALLENGE_ORIGIN = "https://monochrome.st/"
        const val TURNSTILE_SITE_KEY = "0x4AAAAAAGmew3RJQYpSCpQZ"
        const val RENEW_MARGIN_SECS = 30L * 60L
        const val DEFAULT_TTL_SECS = 4L * 3600L
        const val CHALLENGE_TIMEOUT_MS = 22_000L
        const val FAILURE_COOLDOWN_MS = 20_000L

        val TURNSTILE_HTML = """
            <!doctype html>
            <html>
            <head><meta charset="utf-8" /></head>
            <body>
            <div id="w"></div>
            <script>
            window.onTurnstile = function() {
              try {
                var id = turnstile.render('#w', {
                  sitekey: '$TURNSTILE_SITE_KEY',
                  appearance: 'interaction-only',
                  callback: function(token) { YumaMonoBridge.onToken(token); },
                  'error-callback': function(code) { YumaMonoBridge.onError(String(code || 'error')); },
                  'timeout-callback': function() { turnstile.reset(id); }
                });
              } catch (e) {
                YumaMonoBridge.onError(String(e));
              }
            };
            </script>
            <script src="https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit&onload=onTurnstile" async defer></script>
            </body>
            </html>
        """.trimIndent()
    }
}
