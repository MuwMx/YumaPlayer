/*
 * Yuma Player (2026)
 * © Rukamori — github.com/rukamori
 * © MuwMix — github.com/muwmx
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

@file:OptIn(ExperimentalMaterial3Api::class)

package re.muwmix.yuma.ui.screens.audiolab.quality

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import re.muwmix.yuma.R
import re.muwmix.yuma.flaccore.monochrome.MonochromeSessionParser
import re.muwmix.yuma.flaccore.monochrome.MonochromeSessionToken
import re.muwmix.yuma.utils.getCleanChromeUserAgent
import re.muwmix.yuma.utils.keepScrollGestures
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean

class MonochromeSessionBrowserActivity : ComponentActivity() {

    companion object {
        const val EXTRA_PREV_EXPIRES_SEC = "prev_expires_sec"
        const val EXTRA_SESSION_TOKEN = "session_token"
        const val EXTRA_SESSION_EXPIRES = "session_expires"

        private const val TAG = "MonochromeBrowser"
        private const val TARGET_URL = "https://monochrome.st/"
        private const val POLL_INTERVAL_MS = 1_200L
        private const val FALLBACK_ACCEPT_DELAY_MS = 8_000L
    }

    private var activeWebView: WebView? = null
    private val finishedWithResult = AtomicBoolean(false)
    private var prevExpiresSec: Long = 0L
    private var openedAtMs: Long = 0L
    private var fallbackCandidate by mutableStateOf<MonochromeSessionToken?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        prevExpiresSec = intent.getLongExtra(EXTRA_PREV_EXPIRES_SEC, 0L)
        openedAtMs = System.currentTimeMillis()
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = colors) {
                MonochromeSessionBrowserContent()
            }
        }
    }

    override fun onDestroy() {
        activeWebView?.let { wv ->
            runCatching {
                wv.stopLoading()
                wv.removeJavascriptInterface(MonochromeSessionCaptureScript.BRIDGE_NAME)
                wv.loadUrl("about:blank")
                wv.destroy()
            }.onFailure { Timber.tag(TAG).w(it, "Failed to tear down Monochrome WebView") }
        }
        activeWebView = null
        super.onDestroy()
    }

    private fun deliverSession(session: MonochromeSessionToken) {
        if (!finishedWithResult.compareAndSet(false, true)) return
        runOnUiThread {
            val data = Intent().putExtra(EXTRA_SESSION_TOKEN, session.token).putExtra(EXTRA_SESSION_EXPIRES, session.expiresSec)
            setResult(Activity.RESULT_OK, data)
            finish()
        }
    }

    private fun handleCandidate(rawToken: String, rawExp: String) {
        val nowSec = System.currentTimeMillis() / 1000L
        val parsed = MonochromeSessionParser.parseAndValidate(rawToken, rawExp, nowSec) ?: return
        val isFresh = prevExpiresSec == 0L || parsed.expiresSec > prevExpiresSec
        val elapsedMs = System.currentTimeMillis() - openedAtMs
        if (isFresh || (elapsedMs >= FALLBACK_ACCEPT_DELAY_MS && parsed.expiresSec > nowSec + 60L)) {
            deliverSession(parsed)
        } else {
            runOnUiThread { fallbackCandidate = parsed }
        }
    }

    // monochrome.st requires JavaScript and DOM storage to mint a playback session.
    @SuppressLint("SetJavaScriptEnabled")
    @Composable
    private fun MonochromeSessionBrowserContent() {
        var webView by remember { mutableStateOf<WebView?>(null) }
        var loadProgress by remember { mutableIntStateOf(0) }

        BackHandler {
            val wv = webView
            if (wv != null && wv.canGoBack()) wv.goBack() else finish()
        }

        LaunchedEffect(webView) {
            val wv = webView ?: return@LaunchedEffect
            while (!finishedWithResult.get()) {
                delay(POLL_INTERVAL_MS)
                runCatching { wv.evaluateJavascript(MonochromeSessionCaptureScript.SOURCE, null) }
                    .onFailure { Timber.tag(TAG).w(it, "Session poll JS failed") }
            }
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(stringResource(R.string.monochrome_browser_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    navigationIcon = {
                        IconButton(onClick = { finish() }) {
                            Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                        }
                    },
                    actions = {
                        IconButton(onClick = { webView?.reload() }) {
                            Icon(painterResource(R.drawable.sync), stringResource(R.string.monochrome_session_refresh))
                        }
                    },
                )
            },
        ) { innerPadding ->
            Column(modifier = Modifier.fillMaxSize().padding(innerPadding).imePadding()) {
                if (loadProgress in 1..99) {
                    LinearProgressIndicator(progress = { loadProgress / 100f }, modifier = Modifier.fillMaxWidth())
                }
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.monochrome_browser_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        fallbackCandidate?.let { candidate ->
                            Spacer(Modifier.width(8.dp))
                            TextButton(onClick = { deliverSession(candidate) }) {
                                Text(stringResource(R.string.monochrome_browser_use_current))
                            }
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                                setBackgroundColor(Color.TRANSPARENT)
                                keepScrollGestures()
                                activeWebView = this
                                webView = this
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    databaseEnabled = true
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                    setSupportZoom(true)
                                    builtInZoomControls = true
                                    displayZoomControls = false
                                    mediaPlaybackRequiresUserGesture = false
                                    cacheMode = WebSettings.LOAD_DEFAULT
                                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                    userAgentString = getCleanChromeUserAgent(ctx)
                                }
                                addJavascriptInterface(
                                    object { @JavascriptInterface fun onSession(t: String, e: String) = handleCandidate(t, e) },
                                    MonochromeSessionCaptureScript.BRIDGE_NAME,
                                )
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) { loadProgress = newProgress }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        view?.evaluateJavascript(MonochromeSessionCaptureScript.SOURCE, null)
                                    }
                                }
                                loadUrl(TARGET_URL)
                            }
                        },
                    )
                }
            }
        }
    }
}
