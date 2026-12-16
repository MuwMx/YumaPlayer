/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.download

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.playback.resolvers.LosslessStreamResolver

@EntryPoint
@InstallIn(SingletonComponent::class)
interface FlacDownloaderEntryPoint {
    fun losslessStreamResolver(): LosslessStreamResolver

    fun database(): MusicDatabase

    fun okHttpClient(): OkHttpClient
}
