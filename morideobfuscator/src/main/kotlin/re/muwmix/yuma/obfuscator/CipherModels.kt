/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package re.muwmix.yuma.obfuscator

const val MORI_CIPHER_REFRESH_INTERVAL_MILLIS: Long = 6L * 60L * 60L * 1000L

open class MoriCipherException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
