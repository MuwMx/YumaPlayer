/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import re.muwmix.yuma.MainActivity
import re.muwmix.yuma.constants.StopMusicOnTaskClearKey
import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.playback.MusicService.MusicBinder
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.ui.navigation.MainIntentRouter
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.get
import re.muwmix.yuma.utils.reportException

class MusicServiceBinding(
    private val activity: MainActivity,
) {
    var playerConnection by mutableStateOf<PlayerConnection?>(null)
        internal set

    var isMusicServiceBound: Boolean = false
        private set

    var intentRouter: MainIntentRouter? = null

    private val serviceConnection =
        object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (re.muwmix.yuma.BuildConfig.DEBUG) {
                    re.muwmix.yuma.playback.PlaybackTiming.log("BINDER_CONNECTED")
                }
                isMusicServiceBound = true
                if (service is MusicBinder) {
                    val conn = PlayerConnection(activity, service, activity.database, activity.lifecycleScope)
                    playerConnection = conn
                    activity.playerConnectionHolder.connection.value = conn

                    intentRouter?.onServiceConnected(conn)
                    conn.service.onAppForegrounded()
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                isMusicServiceBound = false
                intentRouter?.onServiceDisconnected()
                playerConnection?.dispose()
                playerConnection = null
                activity.playerConnectionHolder.connection.value = null
            }
        }

    fun onStart() {
        isMusicServiceBound =
            activity.bindService(
                Intent(activity, MusicService::class.java),
                serviceConnection,
                Context.BIND_AUTO_CREATE,
            )
        intentRouter?.onStart()
        playerConnection?.service?.onAppForegrounded()
    }

    fun safeUnbindMusicService() {
        if (!isMusicServiceBound) return
        try {
            activity.unbindService(serviceConnection)
        } catch (e: IllegalArgumentException) {
        } catch (e: Exception) {
            reportException(e)
        } finally {
            isMusicServiceBound = false
        }
    }

    fun onStop() {
        safeUnbindMusicService()
    }

    fun onDestroy() {
        val conn = playerConnection
        conn?.dispose()
        playerConnection = null
        if (activity.playerConnectionHolder.connection.value === conn) {
            activity.playerConnectionHolder.connection.value = null
        }

        val shouldStopOnTaskClear =
            if (!activity.isFinishing) {
                false
            } else {
                activity.dataStore.get(StopMusicOnTaskClearKey, false)
            }

        if (shouldStopOnTaskClear) {
            val service = conn?.service
            service?.player?.pause()
            service?.player?.stop()
            safeUnbindMusicService()
            activity.stopService(Intent(activity, MusicService::class.java))
        }
    }
}
