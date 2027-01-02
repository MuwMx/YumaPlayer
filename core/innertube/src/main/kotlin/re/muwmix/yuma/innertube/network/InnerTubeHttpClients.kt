// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.innertube.network

import okhttp3.OkHttpClient

object InnerTubeHttpClients {
    @Volatile
    private var baseClient: OkHttpClient? = null
    private val defaultBaseClient: OkHttpClient by lazy { OkHttpClient() }

    fun configureBaseClient(client: OkHttpClient) {
        baseClient = client
    }

    fun newOkHttpClient(configure: OkHttpClient.Builder.() -> Unit = {}): OkHttpClient =
        (baseClient ?: defaultBaseClient).newBuilder().apply(configure).build()
}
