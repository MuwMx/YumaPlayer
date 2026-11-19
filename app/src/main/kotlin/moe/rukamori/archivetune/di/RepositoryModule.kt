package moe.rukamori.archivetune.di

import moe.rukamori.archivetune.data.repository.AccountRepository
import moe.rukamori.archivetune.data.repository.AccountRepositoryImpl
import moe.rukamori.archivetune.data.repository.AndroidPlaylistCoverPermissionManager
import moe.rukamori.archivetune.data.repository.PlaylistBadgeRepositoryImpl
import moe.rukamori.archivetune.data.repository.PlaylistTrackActionsRepositoryImpl
import moe.rukamori.archivetune.data.repository.SettingsRepository
import moe.rukamori.archivetune.data.repository.SettingsRepositoryImpl
import moe.rukamori.archivetune.downloads.DownloadRepository
import moe.rukamori.archivetune.downloads.Media3DownloadRepository
import moe.rukamori.archivetune.lyrics.language.LyricsTranslationUseCase
import moe.rukamori.archivetune.lyrics.language.LyricsTranslationUseCaseImpl
import moe.rukamori.archivetune.playback.resolvers.PlaybackTrackFormatLengthLookup
import moe.rukamori.archivetune.playlist.cache.TrackFormatLengthLookup
import moe.rukamori.archivetune.playlist.source.PlaylistBadgeRepository
import moe.rukamori.archivetune.playlist.source.PlaylistCoverPermissionManager
import moe.rukamori.archivetune.playlist.source.PlaylistTrackActionsRepository
import moe.rukamori.archivetune.repository.LyricsRepository
import moe.rukamori.archivetune.repository.LyricsRepositoryImpl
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

    @Binds
    @Singleton
    abstract fun bindTrackFormatLengthLookup(
        impl: PlaybackTrackFormatLengthLookup
    ): TrackFormatLengthLookup

    @Binds
    @Singleton
    abstract fun bindPlaylistCoverPermissionManager(
        impl: AndroidPlaylistCoverPermissionManager
    ): PlaylistCoverPermissionManager

    @Binds
    @Singleton
    abstract fun bindPlaylistBadgeRepository(
        impl: PlaylistBadgeRepositoryImpl
    ): PlaylistBadgeRepository

    @Binds
    @Singleton
    abstract fun bindPlaylistTrackActionsRepository(
        impl: PlaylistTrackActionsRepositoryImpl
    ): PlaylistTrackActionsRepository
}