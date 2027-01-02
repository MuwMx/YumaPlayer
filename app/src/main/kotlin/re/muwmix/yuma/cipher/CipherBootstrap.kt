/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */
package re.muwmix.yuma.cipher

import android.content.Context
import android.util.Log
import re.muwmix.yuma.BuildConfig
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.network.SharedHttpClients
import re.muwmix.yuma.obfuscator.MoriPlayerScriptProvider
import re.muwmix.yuma.obfuscator.quickjs.QuickJsCipher
import re.muwmix.yuma.obfuscator.quickjs.QuickJsCipherAdapter
import re.muwmix.yuma.obfuscator.quickjs.asQuickJsProvider
import re.muwmix.yuma.obfuscator.quickjs.youtubei.configureYoutubeiBaseClient

object CipherBootstrap {
    private var initialized = false

    @Synchronized
    fun init(
        context: Context,
        defaultEngine: CipherEngineType = CipherEngineType.QUICKJS,
    ) {
        if (initialized) {
            CipherBridge.selectEngine(defaultEngine)
            return
        }

        CipherTrace.sink = if (BuildConfig.DEBUG) {
            { message -> Log.d("CipherTrace", message) }
        } else {
            null
        }

        val appContext = context.applicationContext
        configureYoutubeiBaseClient(SharedHttpClients.baseOkHttpClient)

        CipherBridge.registerFactory(CipherEngineType.QUICKJS) {
            val provider =
                MoriPlayerScriptProvider(
                    proxyProvider = { YouTube.streamProxy },
                    baseOkHttpClient = SharedHttpClients.baseOkHttpClient,
                )
            val cipher = QuickJsCipher(
                context = appContext,
                playerScriptProvider = provider.asQuickJsProvider(),
            )
            QuickJsCipherAdapter(cipher)
        }

        CipherBridge.selectEngine(defaultEngine)
        initialized = true
    }
}
