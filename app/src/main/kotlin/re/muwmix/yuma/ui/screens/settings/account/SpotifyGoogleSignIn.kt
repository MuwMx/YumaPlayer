/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.settings

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.utils.getCleanChromeUserAgent
import re.muwmix.yuma.utils.keepScrollGestures
import java.util.UUID

internal const val SPOTIFY_GOOGLE_REDIRECT = "https://accounts.spotify.com/login/google/redirect"
internal const val SPOTIFY_GOOGLE_CLIENT = "1046568431490-ij1gi5shcp2gtorls09frkc56d4mjbe2.apps.googleusercontent.com"

internal data class SpotifyGoogleRedirect(
    val code: String?,
    val idToken: String?,
    val state: String?,
    val error: String?,
)

internal fun spotifyGoogleUrl(
    state: String,
    nonce: String,
): String =
    Uri
        .parse("https://accounts.google.com/o/oauth2/v2/auth")
        .buildUpon()
        .appendQueryParameter("response_type", "code id_token")
        .appendQueryParameter("client_id", SPOTIFY_GOOGLE_CLIENT)
        .appendQueryParameter("scope", "openid email profile")
        .appendQueryParameter("redirect_uri", SPOTIFY_GOOGLE_REDIRECT)
        .appendQueryParameter("state", state)
        .appendQueryParameter("nonce", nonce)
        .appendQueryParameter("prompt", "select_account")
        .build()
        .toString()

internal fun parseSpotifyGoogleRedirect(url: String?): SpotifyGoogleRedirect? {
    if (url.isNullOrBlank() || !url.startsWith(SPOTIFY_GOOGLE_REDIRECT)) return null
    val uri = Uri.parse(url)
    val fragmentUri =
        uri.encodedFragment
            ?.takeIf { it.isNotBlank() }
            ?.let { fragment -> Uri.Builder().encodedQuery(fragment).build() }

    fun param(name: String): String? =
        fragmentUri?.getQueryParameter(name)?.takeIf { it.isNotBlank() }
            ?: uri.getQueryParameter(name)?.takeIf { it.isNotBlank() }

    return SpotifyGoogleRedirect(
        code = param("code"),
        idToken = param("id_token"),
        state = param("state"),
        error = param("error"),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun SpotifyGoogleSignIn(
    onSigned: (code: String?, idToken: String?) -> Unit,
    onFailed: () -> Unit,
    onClose: () -> Unit,
) {
    val state = rememberSaveable { UUID.randomUUID().toString() }
    val nonce = rememberSaveable { UUID.randomUUID().toString() }
    var handled by remember { mutableStateOf(false) }
    var activeWebView by remember { mutableStateOf<WebView?>(null) }

    fun handleRedirect(redirect: SpotifyGoogleRedirect): Boolean {
        if (handled) return true
        handled = true
        val hasCredential = !redirect.code.isNullOrBlank() || !redirect.idToken.isNullOrBlank()
        if (redirect.error != null || redirect.state != state || !hasCredential) {
            onFailed()
        } else {
            onSigned(redirect.code, redirect.idToken)
        }
        return true
    }

    DisposableEffect(Unit) {
        onDispose {
            activeWebView?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            activeWebView = null
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        BackHandler {
            onClose()
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                text = stringResource(R.string.spotify_login_continue_google),
                                fontFamily = LocalAccentFontFamily.current,
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = onClose) {
                                Icon(
                                    painter = painterResource(R.drawable.close),
                                    contentDescription = stringResource(android.R.string.cancel),
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    )
                },
            ) { innerPadding ->
                AndroidView(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                            .imePadding(),
                    factory = { context ->
                        val cookieManager = CookieManager.getInstance()
                        cookieManager.setAcceptCookie(true)
                        WebView(context).apply {
                            // Global CookieManager is shared with the YouTube login WebView; avoid removeAllCookies.
                            // Account selection is handled by prompt=select_account in spotifyGoogleUrl.
                            cookieManager.setAcceptThirdPartyCookies(this, true)
                            keepScrollGestures()
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                setSupportZoom(true)
                                builtInZoomControls = true
                                displayZoomControls = false
                                userAgentString = getCleanChromeUserAgent(context)
                            }
                            webViewClient =
                                object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        val redirect = parseSpotifyGoogleRedirect(request?.url?.toString())
                                        return if (redirect != null) {
                                            handleRedirect(redirect)
                                        } else {
                                            false
                                        }
                                    }

                                    override fun onPageStarted(
                                        view: WebView?,
                                        url: String?,
                                        favicon: Bitmap?,
                                    ) {
                                        val redirect = parseSpotifyGoogleRedirect(url)
                                        if (redirect != null) {
                                            view?.stopLoading()
                                            handleRedirect(redirect)
                                        }
                                    }
                                }
                            loadUrl(spotifyGoogleUrl(state = state, nonce = nonce))
                            activeWebView = this
                        }
                    },
                )
            }
        }
    }
}
