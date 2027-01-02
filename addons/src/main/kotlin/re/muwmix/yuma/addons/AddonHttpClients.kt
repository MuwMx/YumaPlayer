/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.addons

import okhttp3.OkHttpClient

object AddonHttpClients {
    @Volatile
    private var baseClient = OkHttpClient()

    fun configureBaseClient(client: OkHttpClient) {
        baseClient = client
    }

    fun newOkHttpClient(configure: OkHttpClient.Builder.() -> Unit = {}): OkHttpClient =
        baseClient.newBuilder().apply(configure).build()
}