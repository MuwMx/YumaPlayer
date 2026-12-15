/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.flaccore.monochrome

interface MonochromeSessionProvider {
    suspend fun getSession(forceRefresh: Boolean = false): String?
    suspend fun invalidateSession()
}
