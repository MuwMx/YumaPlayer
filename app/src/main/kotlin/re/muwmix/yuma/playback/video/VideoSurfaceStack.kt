/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.video

import android.graphics.SurfaceTexture
import android.view.Surface
import androidx.media3.exoplayer.ExoPlayer

internal class VideoSurfaceStack {
    private val textures = ArrayList<SurfaceTexture>()
    private val surfaces = HashMap<SurfaceTexture, Surface>()
    private var owner: SurfaceTexture? = null

    @Volatile
    var frameSurface: Surface? = null
        private set

    fun attach(texture: SurfaceTexture, player: ExoPlayer?) {
        if (texture in textures) return
        textures.add(texture)
        surfaces[texture] = Surface(texture)
        showOn(texture, player)
    }

    fun detach(texture: SurfaceTexture, player: ExoPlayer?) {
        textures.remove(texture)
        val surface = surfaces.remove(texture)
        if (owner === texture) {
            val next = textures.lastOrNull()
            if (next != null) {
                showOn(next, player)
            } else {
                surface?.let { player?.clearVideoSurface(it) }
                owner = null
                frameSurface = null
            }
        }
        surface?.release()
    }

    fun bindTo(player: ExoPlayer) {
        frameSurface?.let(player::setVideoSurface)
    }

    fun release() {
        frameSurface = null
        surfaces.values.forEach { it.release() }
        surfaces.clear()
        textures.clear()
        owner = null
    }

    private fun showOn(texture: SurfaceTexture, player: ExoPlayer?) {
        owner = texture
        val surface = surfaces[texture]
        frameSurface = surface
        surface?.let { player?.setVideoSurface(it) }
    }
}
