/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.data

import kotlinx.serialization.Serializable
import re.muwmix.yuma.innertube.models.SongItem

@Serializable
data class EqualizerSettings(
    val enabled: Boolean = false,
    /** 10 bands in dB, from 32 Hz to 16 kHz. */
    val bands: List<Float> = List(10) { 0f },
    val presetId: String = "flat",
    val bassBoost: Float = 0f,
    val preamp: Float = 0f,
    val limiter: Boolean = true,
) {
    companion object {
        val BAND_FREQUENCIES = listOf(32, 64, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
        val PRESETS: List<EqPreset> = listOf(
            EqPreset("flat", "Flat", List(10) { 0f }, 0f, 0f),
            EqPreset("rock", "Rock", listOf(5f, 4f, 2.5f, -1f, -2f, -1f, 1.5f, 3.5f, 4.5f, 5f), 0f, 0f),
            EqPreset("pop", "Pop", listOf(-1f, 1f, 3f, 4.5f, 4f, 2.5f, 0.5f, -1f, -1.5f, -1f), 3f, 0f),
            EqPreset("jazz", "Jazz", listOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 2f, 3f, 4f), 0f, 0f),
            EqPreset("classical", "Classical", listOf(4f, 3f, 2f, 0f, -1f, -1f, 0f, 2f, 3f, 4f), 0f, 0f),
            EqPreset("bass", "Bass Boost", listOf(7f, 6f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f), 5f, 0f),
            EqPreset("treble", "Treble Boost", listOf(0f, 0f, 0f, 0f, 1f, 2f, 4f, 6f, 7f, 8f), 0f, 0f),
            EqPreset("vocal", "Vocal Boost", listOf(-2f, -1f, 0f, 2f, 4f, 5f, 4f, 2f, 0f, -1f), 0f, 0f),
            EqPreset("electronic", "Electronic", listOf(5f, 4f, 1f, 0f, -2f, 1f, 1f, 3f, 5f, 5f), 2f, 0f),
            EqPreset("acoustic", "Acoustic", listOf(4f, 2.5f, 1.5f, 1.5f, 2f, 2f, 3f, 3.5f, 4f, 4f), 0f, 0f),
            EqPreset("loudness", "Loudness", listOf(6f, 5f, 3f, 0f, -1f, -1f, 0f, 2f, 5f, 6f), 4f, 0f),
            EqPreset("night", "Night Mode", listOf(-6f, -4f, -2f, 0f, 2f, 3f, 2f, 0f, -2f, -4f), 0f, -3f),
        )
    }
}

@Serializable
data class EqPreset(
    val id: String,
    val name: String,
    val bands: List<Float>,
    val bassBoost: Float = 0f,
    val preamp: Float = 0f,
)

@Serializable
data class DesktopSettings(
    val onboardingCompleted: Boolean = false,
    val themeMode: String = "dark", // system | dark | light
    val dynamicColor: Boolean = true,
    val primarySource: String = "youtube", // youtube | spotify
    val audioQuality: String = "HIGHEST", // LOW | HIGH | HIGHEST | AUTO
    val useLossless: Boolean = true,
    val losslessFirst: Boolean = true,
    val flacQuality: String = "MAX", // CD | HI_RES | MAX
    val qobuzEnabled: Boolean = true,
    val qobuzAppId: String = "",
    val qobuzAppSecret: String = "",
    val qobuzTokenPool: String = "",
    val monochromeEnabled: Boolean = true,
    val monochromeServers: String = "",
    val providerOrder: String = "monochrome,qbdlx",
    val equalizer: EqualizerSettings = EqualizerSettings(),
    val volume: Int = 100,
    val repeatMode: String = "off", // off | all | one
    val shuffle: Boolean = false,
    val persistentQueue: Boolean = true,
    val skipSilence: Boolean = false,
    val normalizeAudio: Boolean = false,
    val explicitFilter: Boolean = false,
    val videoFilter: Boolean = false,
    val showLyrics: Boolean = true,
    val animationsEnabled: Boolean = true,
    val gridView: Boolean = true,
    val searchSource: String = "youtube", // youtube | spotify | local
    val spotifyHomeEnabled: Boolean = true,
    val audioOffload: Boolean = false,
    val autoImportAndroidBackup: Boolean = true,
    val androidBackupFolder: String = "",
    val syncEnabled: Boolean = true,
    val syncFolder: String = "",
    val webDavUrl: String = "",
    val webDavUser: String = "",
    val webDavPassword: String = "",
    val lanSyncEnabled: Boolean = false,
    val lanSyncPort: Int = 47832,
    val lanPeerUrl: String = "",
    val syncIntervalMinutes: Int = 15,
    val syncWifiOnly: Boolean = false, // unused on desktop; kept for Android parity
    val lastFmEnabled: Boolean = false,
    val lastFmApiKey: String = "",
    val lastFmApiSecret: String = "",
    val lastFmSessionKey: String = "",
    val lastFmUsername: String = "",
    val lastSyncAt: Long = 0L,
    val streamClient: String = "WEB_REMIX", // WEB_REMIX | ANDROID_VR | IOS | TVHTML5
    val customProxy: String = "",
    val useProxy: Boolean = false,
)

@Serializable
data class AccountSession(
    val id: String,
    val name: String,
    val email: String = "",
    val channelHandle: String = "",
    val thumbnailUrl: String? = null,
    val cookie: String,
    val visitorData: String? = null,
    val dataSyncId: String? = null,
    val savedAt: Long = System.currentTimeMillis(),
    val ytmSync: Boolean = true,
    val historyImportedAt: Long = 0L,
) {
    val label: String
        get() = name.ifBlank { email.ifBlank { channelHandle.ifBlank { "YouTube Music Account" } } }
}

@Serializable
data class AccountsData(
    val accounts: List<AccountSession> = emptyList(),
    val selectedId: String? = null,
)

@Serializable
data class LocalPlaylist(
    val id: String,
    val title: String,
    val description: String = "",
    val thumbnail: String? = null,
    val songs: List<SongItem> = emptyList(),
    val remote: Boolean = false,
    val youtubeId: String? = null,
    val isLikedSongs: Boolean = false,
    val author: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncToAccount: Boolean = true,
)

@Serializable
data class LibraryData(
    val likedSongs: List<SongItem> = emptyList(),
    val playlists: List<LocalPlaylist> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val queue: List<SongItem> = emptyList(),
    val queueIndex: Int = -1,
    val shuffleOrder: List<Int> = emptyList(),
    val youtubeHistory: List<SongItem> = emptyList(),
    val lastSyncedAt: Long = 0L,
)

@Serializable
data class HistoryEntry(
    val id: String,
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val thumbnail: String? = null,
    val playedAtMs: Long = System.currentTimeMillis(),
    val listenedMs: Long = 0L,
    val durationMs: Long = 0L,
    val completed: Boolean = false,
    val source: String = "local",
)

@Serializable
data class HistoryData(
    val entries: List<HistoryEntry> = emptyList(),
)

@Serializable
data class SpotifySessionData(
    val connected: Boolean = false,
    val username: String = "",
    val displayName: String = "",
    val avatarUrl: String? = null,
    val credentialBase64: String? = null,
    val accessToken: String? = null,
    val accessTokenExpiresAtMs: Long = 0L,
    val clientToken: String? = null,
    val clientTokenValidUntilMs: Long = 0L,
    val clientDomains: List<String> = emptyList(),
)

/**
 * Cross-device payload used by folder / WebDAV / LAN sync.
 */
@Serializable
data class SyncPayload(
    val schema: Int = 1,
    val deviceId: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val likedSongs: List<SongItem> = emptyList(),
    val playlists: List<LocalPlaylist> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val equalizer: EqualizerSettings? = null,
    val settings: SyncSettings? = null,
)

@Serializable
data class SyncSettings(
    val explicitFilter: Boolean? = null,
    val videoFilter: Boolean? = null,
    val audioQuality: String? = null,
    val useLossless: Boolean? = null,
    val flacQuality: String? = null,
    val providerOrder: String? = null,
    val themeMode: String? = null,
    val showLyrics: Boolean? = null,
    val gridView: Boolean? = null,
)
