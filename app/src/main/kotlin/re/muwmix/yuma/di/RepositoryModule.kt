/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.di

import re.muwmix.yuma.data.repository.AccountRepository
import re.muwmix.yuma.data.repository.AccountRepositoryImpl
import re.muwmix.yuma.data.repository.SettingsRepository
import re.muwmix.yuma.data.repository.SettingsRepositoryImpl
import re.muwmix.yuma.downloads.DownloadRepository
import re.muwmix.yuma.downloads.Media3DownloadRepository
import re.muwmix.yuma.lyrics.language.LyricsTranslationUseCase
import re.muwmix.yuma.lyrics.language.LyricsTranslationUseCaseImpl
import re.muwmix.yuma.repository.LyricsRepository
import re.muwmix.yuma.repository.LyricsRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindSettingsRepository(
        impl: SettingsRepositoryImpl
    ): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindAccountRepository(
        impl: AccountRepositoryImpl
    ): AccountRepository

    @Binds
    @Singleton
    abstract fun bindLyricsRepository(
        impl: LyricsRepositoryImpl
    ): LyricsRepository

    @Binds
    @Singleton
    abstract fun bindLyricsTranslationUseCase(
        impl: LyricsTranslationUseCaseImpl
    ): LyricsTranslationUseCase

    @Binds
    @Singleton
    abstract fun bindDownloadRepository(
        impl: Media3DownloadRepository
    ): DownloadRepository
}