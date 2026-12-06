// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.spotify.auth

object SpotifyAndroidIdentity {
    const val CLIENT_ID = "9a8d2f0ce77a4e248bb71fefcb557637"
    const val CLIENT_VERSION = "9.2.0.26"
    const val PLATFORM = "Android"

    fun defaultUserAgent(): String = "Spotify/$CLIENT_VERSION Android/35 (Pixel 8)"

    data class DevicePlatformInfo(
        val widthPixels: Int = 1080,
        val heightPixels: Int = 2400,
        val smallestScreenWidthDp: Int = 411,
        val densityDpi: Int = 420,
        val densityDeviceStable: Int = 420,
        val osVersionRelease: String = "15",
        val sdkInt: Int = 35,
        val device: String = "shiba",
        val model: String = "Pixel 8",
        val brand: String = "google",
        val manufacturer: String = "Google",
        val maxMusicVolume: Int = 25,
        val installerPackage: String? = null,
    ) {
        val userAgent: String
            get() = "Spotify/$CLIENT_VERSION Android/$sdkInt ($model)"

        fun toProtoBytes(): ByteArray = proto {
            writeBytes(
                1,
                proto {
                    writeInt32(1, widthPixels)
                    writeInt32(2, heightPixels)
                    writeInt32(3, smallestScreenWidthDp)
                    writeInt32(4, densityDpi)
                    writeInt32(5, densityDeviceStable)
                },
            )
            writeString(2, osVersionRelease)
            writeUInt32(3, sdkInt)
            writeString(4, device)
            writeString(5, model)
            writeString(6, brand)
            writeString(7, manufacturer)
            writeUInt32(8, maxMusicVolume)
            installerPackage?.takeIf { it.isNotBlank() }?.let { writeString(10, it) }
        }
    }
}
