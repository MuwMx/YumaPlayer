/*
 * Yuma Player (2026)
 * © Rukamori — github.com/rukamori
 * © MuwMix — github.com/muwmx
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package re.muwmix.yuma.flaccore.monochrome

interface MonochromeSessionProvider {
    suspend fun getSession(forceRefresh: Boolean = false): String?
    suspend fun invalidateSession()
}
