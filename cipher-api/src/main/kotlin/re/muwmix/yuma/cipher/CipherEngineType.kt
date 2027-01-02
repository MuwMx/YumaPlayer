/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */
package re.muwmix.yuma.cipher

enum class CipherEngineType {
    QUICKJS,
    ;

    companion object {
        @Suppress("UNUSED_PARAMETER")
        fun fromStoredValue(raw: String?): CipherEngineType = QUICKJS
    }
}
