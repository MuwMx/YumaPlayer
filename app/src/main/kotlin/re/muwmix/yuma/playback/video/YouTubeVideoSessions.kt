/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.video

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import timber.log.Timber

private const val LINGER_MS = 1_500L

@Composable
fun rememberYouTubeVideoSession(videoId: String): YouTubeVideoSession {
    val context = LocalContext.current
    val session = remember(videoId) { YouTubeVideoSessions.acquire(context, videoId) }
    DisposableEffect(session) { onDispose { YouTubeVideoSessions.release(session) } }
    return session
}

object YouTubeVideoSessions {
    private class Entry(val session: YouTubeVideoSession) {
        var users = 0
        var pendingRelease: Runnable? = null
    }

    private val entries = HashMap<String, Entry>()
    private val main = Handler(Looper.getMainLooper())

    var showing by mutableStateOf<YouTubeVideoSession?>(null)
        private set

    fun acquire(context: Context, videoId: String): YouTubeVideoSession {
        entries.entries.removeAll { (id, other) ->
            val drop = id != videoId && (other.users == 0 || other.pendingRelease != null)
            if (drop) {
                other.pendingRelease?.let(main::removeCallbacks)
                other.pendingRelease = null
                if (showing === other.session) showing = null
                other.session.release()
            }
            drop
        }
        val entry = entries.getOrPut(videoId) { Entry(YouTubeVideoSession(context, videoId)) }
        entry.pendingRelease?.let(main::removeCallbacks)
        entry.pendingRelease = null
        entry.users += 1
        showing = entry.session
        Timber.tag("YumaVideo").d("acquire id=$videoId users=${entry.users} entries=${entries.size}")
        return entry.session
    }

    fun release(session: YouTubeVideoSession) {
        val entry = entries[session.videoId]?.takeIf { it.session === session } ?: return
        entry.users -= 1
        if (entry.users > 0) return
        if (showing != null && showing !== session) {
            entry.pendingRelease?.let(main::removeCallbacks)
            entry.pendingRelease = null
            entries.remove(session.videoId)
            Timber.tag("YumaVideo").d("release immediate id=${session.videoId} active=${showing?.videoId}")
            session.release()
            return
        }
        if (showing === session) showing = null
        val drop = Runnable {
            if (entry.users == 0 && entries[session.videoId] === entry) {
                entries.remove(session.videoId)
                Timber.tag("YumaVideo").d("release linger expired id=${session.videoId}")
                session.release()
            }
        }
        entry.pendingRelease = drop
        Timber.tag("YumaVideo").d("release linger id=${session.videoId} delayMs=$LINGER_MS")
        main.postDelayed(drop, LINGER_MS)
    }

    fun releaseIdle() {
        main.post {
            var releasedCount = 0
            entries.entries.removeAll { (_, entry) ->
                val idle = entry.users <= 0
                if (idle) {
                    entry.pendingRelease?.let(main::removeCallbacks)
                    entry.pendingRelease = null
                    if (showing === entry.session) showing = null
                    entry.session.release()
                    releasedCount += 1
                }
                idle
            }
            if (releasedCount > 0) Timber.tag("YumaVideo").d("releaseIdle count=$releasedCount remaining=${entries.size}")
        }
    }
}
