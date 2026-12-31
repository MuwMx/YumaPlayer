/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.auth

import javafx.animation.KeyFrame
import javafx.animation.Timeline
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.scene.Scene
import javafx.scene.web.WebEngine
import javafx.scene.web.WebView
import javafx.util.Duration
import re.muwmix.yuma.innertube.utils.hasYouTubeLoginCookie
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.net.CookieHandler
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.SwingUtilities

/**
 * Desktop equivalent of the Android login WebView.
 * Uses a JavaFX WebView (Chromium-like UA) to let the user sign in to Google,
 * then reads the WebKit cookie store (including HttpOnly cookies) and scrapes
 * VISITOR_DATA / DATASYNC_ID from the YouTube Music page.
 */
object YouTubeWebLogin {
    private const val DEFAULT_LOGIN_URL =
        "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"
    private const val CHROME_UA =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"

    private val YOUTUBE_COOKIE_URLS = listOf(
        "https://music.youtube.com",
        "https://www.youtube.com",
        "https://youtube.com",
    )

    private val JS_VISITOR_DATA =
        """(function(){try{var c=window.ytcfg;if(c&&c.get){var v=c.get('VISITOR_DATA');if(v)return v;}var y=window.yt&&window.yt.config_;if(y&&y.VISITOR_DATA)return y.VISITOR_DATA;var s=document.querySelectorAll('script');for(var i=0;i<s.length;i++){var m=s[i].textContent.match(/"VISITOR_DATA":"([^"]+)"/);if(m)return m[1];}}catch(e){}return "";})()"""

    private val JS_DATA_SYNC_ID =
        """(function(){try{var c=window.ytcfg;if(c&&c.get){var d=c.get('DATASYNC_ID');if(d)return d;}var y=window.yt&&window.yt.config_;if(y&&y.DATASYNC_ID)return y.DATASYNC_ID;var s=document.querySelectorAll('script');for(var i=0;i<s.length;i++){var m=s[i].textContent.match(/["'](?:DATASYNC_ID|dataSyncId)["']\s*:\s*["']([^"']+)["']/);if(m)return m[1];}}catch(e){}return "";})()"""

    private val JS_PO_TOKEN =
        """(function(){try{var c=window.ytcfg;if(c&&c.get){var t=c.get('PO_TOKEN');if(t)return t;}var s=document.querySelectorAll('script');for(var i=0;i<s.length;i++){var m=s[i].textContent.match(/"PO_TOKEN":"([^"]+)"/);if(m)return m[1];}}catch(e){}return "";})()"""

    private fun ensureFx() {
        // Constructing JFXPanel on the EDT initializes the JavaFX toolkit.
        runCatching { JFXPanel() }
    }

    private fun ensureCookieHandler() {
        val current = CookieHandler.getDefault()
        if (current != null && current.javaClass.name.contains("webkit", ignoreCase = true)) return
        runCatching {
            val cls = Class.forName("com.sun.webkit.network.CookieManager")
            val ctor = cls.getDeclaredConstructor()
            ctor.isAccessible = true
            CookieHandler.setDefault(ctor.newInstance() as CookieHandler)
        }
    }

    private fun extract(engine: WebEngine, js: String): String? = runCatching {
        engine.executeScript(js)?.toString()?.trim()?.takeIf { it.isNotEmpty() && it != "null" && it != "undefined" }
    }.getOrNull()

    private fun cookiesFor(url: String): String? = runCatching {
        val handler = CookieHandler.getDefault() ?: return@runCatching null
        val map = handler.get(URI(url), emptyMap())
        map["Cookie"]?.joinToString("; ")?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun mergedCookies(currentUrl: String?): String? {
        val parts = linkedMapOf<String, String>()
        val urls = linkedSetOf<String>()
        val host = runCatching { URI(currentUrl ?: "").host?.lowercase() }.getOrNull()
        if (host == "youtube.com" || host?.endsWith(".youtube.com") == true) {
            urls.add("https://$host")
        }
        urls.addAll(YOUTUBE_COOKIE_URLS)
        urls.forEach { url ->
            cookiesFor(url)
                ?.split(";")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.forEach { part ->
                    val idx = part.indexOf('=')
                    if (idx > 0) {
                        val k = part.substring(0, idx).trim()
                        val v = part.substring(idx + 1).trim()
                        if (k.isNotEmpty()) parts[k] = v
                    }
                }
        }
        return parts.takeIf { it.isNotEmpty() }?.entries?.joinToString("; ") { (k, v) -> "$k=$v" }
    }

    private val frameLock = Any()
    private var activeFrame: JFrame? = null

    fun open(
        startUrl: String? = null,
        onResult: (cookie: String, visitorData: String?, dataSyncId: String?, poToken: String?) -> Unit,
        onClosed: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        // Prefer a real Chromium-based browser: Google rejects embedded WebKit sign-in.
        val targetUrl = startUrl ?: DEFAULT_LOGIN_URL
        if (BrowserWebLogin.open(targetUrl, onResult, onClosed, onError)) return

        synchronized(frameLock) {
            val existing = activeFrame
            if (existing != null && existing.isDisplayable) {
                runCatching {
                    existing.isVisible = true
                    existing.toFront()
                    existing.requestFocus()
                }
                return
            }
        }
        runCatching { ensureFx() }.onFailure {
            onError("Could not initialize login window: ${it.message ?: it::class.simpleName}")
            return
        }
        SwingUtilities.invokeLater {
            val frame = JFrame("Sign in to YouTube Music - YumaPlayer")
            frame.defaultCloseOperation = JFrame.DISPOSE_ON_CLOSE
            frame.size = Dimension(1120, 840)
            frame.setLocationRelativeTo(null)
            val status = JLabel(
                " Sign in with your Google account. Cookies are captured automatically once you reach YouTube Music.",
            )
            val panel = JFXPanel()
            frame.layout = BorderLayout()
            frame.add(status, BorderLayout.NORTH)
            frame.add(panel, BorderLayout.CENTER)

            synchronized(frameLock) { activeFrame = frame }

            val finished = AtomicBoolean(false)
            val startRequested = AtomicBoolean(false)
            var timeline: Timeline? = null

            frame.addWindowListener(object : WindowAdapter() {
                override fun windowClosed(e: WindowEvent?) {
                    synchronized(frameLock) {
                        if (activeFrame === frame) activeFrame = null
                    }
                    runCatching { Platform.runLater { timeline?.stop() } }
                    if (finished.compareAndSet(false, true)) {
                        SwingUtilities.invokeLater { onClosed() }
                    }
                }
            })
            frame.isVisible = true

            Platform.runLater {
                runCatching { Platform.setImplicitExit(false) }
                ensureCookieHandler()
                val webView: WebView
                val engine: WebEngine
                try {
                    webView = WebView()
                    engine = webView.engine
                    runCatching { engine.userAgent = CHROME_UA }
                    runCatching { engine.isJavaScriptEnabled = true }
                    panel.scene = Scene(webView)
                    if (startRequested.compareAndSet(false, true)) {
                        engine.load(startUrl ?: DEFAULT_LOGIN_URL)
                    }
                } catch (t: Throwable) {
                    finished.set(true)
                    runCatching { timeline?.stop() }
                    runCatching { frame.dispose() }
                    SwingUtilities.invokeLater {
                        onError(
                            "Could not start embedded login view (${t.message ?: t::class.simpleName}). Use “Paste cookies manually” instead.",
                        )
                    }
                    return@runLater
                }

                var ticksWithCookie = 0
                var lastUrl = ""
                val handler = javafx.event.EventHandler<javafx.event.ActionEvent> {
                    if (finished.get()) return@EventHandler
                    runCatching {
                        val url = engine.location.orEmpty()
                        if (url != lastUrl) {
                            lastUrl = url
                            val host = runCatching { URI(url).host?.lowercase() }.getOrNull().orEmpty()
                            if (host == "music.youtube.com") {
                                status.text = " Signed in to YouTube Music — capturing session…"
                            }
                        }
                        val cookie = mergedCookies(url)
                        val host = runCatching { URI(url).host?.lowercase() }.getOrNull().orEmpty()
                        val isYouTube = host == "youtube.com" || host.endsWith(".youtube.com")
                        if (cookie != null && hasYouTubeLoginCookie(cookie)) {
                            ticksWithCookie++
                            val visitor = extract(engine, JS_VISITOR_DATA)
                            val dataSync = extract(engine, JS_DATA_SYNC_ID)
                            val poToken = extract(engine, JS_PO_TOKEN)
                            if (isYouTube && (ticksWithCookie >= 2 || !dataSync.isNullOrBlank())) {
                                if (finished.compareAndSet(false, true)) {
                                    timeline?.stop()
                                    status.text = " Login captured. Finishing sign-in…"
                                    SwingUtilities.invokeLater {
                                        onResult(cookie, visitor, dataSync, poToken)
                                        frame.dispose()
                                    }
                                }
                            }
                        }
                    }
                }
                timeline = Timeline(KeyFrame(Duration.millis(900.0), handler)).apply {
                    cycleCount = Timeline.INDEFINITE
                    play()
                }
            }
        }
    }
}
