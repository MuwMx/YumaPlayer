/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.video

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

private const val AUTO_CAP_UNMETERED_LINES = 720
private const val AUTO_CAP_METERED_LINES = 480

@Stable
object YouTubeVideoModeState {
    private val trackOverrides = mutableStateMapOf<String, Boolean>()
    private val omvAvailability = mutableStateMapOf<String, Boolean>()

    var isFullscreen by mutableStateOf(false)
        private set

    fun enterFullscreen() {
        isFullscreen = true
    }

    fun exitFullscreen() {
        isFullscreen = false
    }

    fun isOmvAvailable(songId: String): Boolean =
        songId.isNotBlank() && omvAvailability[songId] == true

    fun setOmvAvailable(songId: String, available: Boolean) {
        if (songId.isBlank()) return
        omvAvailability[songId] = available
        if (!available && isFullscreen) {
            isFullscreen = false
        }
    }

    fun isVideoEnabledForTrack(songId: String, autoPlayDefault: Boolean): Boolean {
        if (songId.isBlank()) return false
        return trackOverrides[songId] ?: autoPlayDefault
    }

    fun toggleTrackVideo(songId: String, autoPlayDefault: Boolean): Boolean {
        if (songId.isBlank()) return false
        val next = !isVideoEnabledForTrack(songId, autoPlayDefault)
        trackOverrides[songId] = next
        if (!next && isFullscreen) {
            isFullscreen = false
        }
        return next
    }

    fun clearTrackOverride(songId: String) {
        if (songId.isBlank()) return
        trackOverrides.remove(songId)
    }

    fun computeAutoCap(context: Context): Int {
        val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)
        val isMetered = cm != null && runCatching { cm.isActiveNetworkMetered }.getOrDefault(false)
        return if (isMetered) AUTO_CAP_METERED_LINES else AUTO_CAP_UNMETERED_LINES
    }
}
