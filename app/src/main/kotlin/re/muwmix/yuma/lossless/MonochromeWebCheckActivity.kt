// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.lossless

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import kotlinx.coroutines.CompletableDeferred
import org.json.JSONArray
import org.json.JSONObject

class MonochromeWebCheckActivity : Activity() {

    internal data class Request(
        val url: String,
        val tokenField: String,
        val deferred: CompletableDeferred<String?>,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var request: Request? = null
    private var startedAtMs = 0L
    private var finished = false

    private val pollRunnable = object : Runnable {
        override fun run() {
            if (finished) return
            val currentRequest = request ?: return
            val view = webView ?: return
            view.evaluateJavascript(readScript(currentRequest.tokenField)) { result ->
                if (finished) return@evaluateJavascript
                val reading = runCatching { JSONArray(result) }.getOrNull()
                val found = reading?.optString(0).orEmpty()
                if (found.isNotEmpty()) {
                    complete(found)
                    return@evaluateJavascript
                }
                // the check stays out of sight until it shows itself for a tap
                val needsTap = (reading?.optInt(1) ?: 0) > ShownHeightPx
                view.visibility = if (needsTap) View.VISIBLE else View.INVISIBLE
                if (SystemClock.elapsedRealtime() - startedAtMs > TimeoutMs) {
                    complete(null)
                } else {
                    mainHandler.postDelayed(this, PollMs)
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val currentRequest = currentRequest() ?: run {
            finish()
            return
        }
        request = currentRequest
        activeActivity = this
        startedAtMs = SystemClock.elapsedRealtime()

        val density = resources.displayMetrics.density
        val cardWidth = (CardWidthDp * density).toInt()
        val cardHeight = (CardHeightDp * density).toInt()
        val view = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            setBackgroundColor(Color.TRANSPARENT)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            visibility = View.INVISIBLE
            // links on the check page stay out of this small view
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest,
                ): Boolean = request.isForMainFrame
            }
            layoutParams = FrameLayout.LayoutParams(cardWidth, cardHeight, Gravity.CENTER)
        }
        webView = view
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            addView(view)
        })
        view.loadUrl(currentRequest.url)
        mainHandler.postDelayed(pollRunnable, PollMs)
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        complete(null)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(pollRunnable)
        if (activeActivity === this) activeActivity = null
        if (!finished) {
            finished = true
            val pending = request
            clearIf(pending)
            pending?.deferred?.complete(null)
        }
        webView?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.stopLoading()
            view.destroy()
        }
        webView = null
        super.onDestroy()
    }

    private fun complete(token: String?) {
        if (finished) return
        finished = true
        mainHandler.removeCallbacks(pollRunnable)
        val pending = request
        clearIf(pending)
        pending?.deferred?.complete(token)
        finish()
    }

    // the token field's value and how tall the page is, as [token, height]
    private fun readScript(field: String): String {
        val name = JSONObject.quote(field)
        return "(function(){var f=document.getElementsByName($name)[0];return [f?f.value:'',document.body?document.body.scrollHeight:0];})()"
    }

    companion object {
        private const val TimeoutMs = 90_000L
        private const val PollMs = 400L
        private const val ShownHeightPx = 8
        private const val CardWidthDp = 300
        private const val CardHeightDp = 65

        private var pending: Request? = null

        @Volatile
        private var activeActivity: MonochromeWebCheckActivity? = null

        internal fun begin(request: Request) {
            synchronized(this) {
                pending?.deferred?.complete(null)
                pending = request
            }
        }

        internal fun abandon(deferred: CompletableDeferred<String?>) {
            synchronized(this) {
                if (pending?.deferred === deferred) pending = null
            }
            deferred.complete(null)
        }

        internal fun finishActive() {
            val activity = activeActivity ?: return
            activity.runOnUiThread { activity.finish() }
        }

        private fun currentRequest(): Request? = synchronized(this) { pending }

        private fun clearIf(request: Request?) {
            synchronized(this) {
                if (pending === request) pending = null
            }
        }
    }
}
