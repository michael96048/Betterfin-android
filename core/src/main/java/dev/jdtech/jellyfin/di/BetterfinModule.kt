package dev.jdtech.jellyfin.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.betterfin.BetterfinLibraryService
import dev.jdtech.jellyfin.betterfin.api.BetterfinApiClient
import dev.jdtech.jellyfin.betterfin.errors.AutoErrorReporter
import dev.jdtech.jellyfin.betterfin.prefs.BetterfinLocalStore
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object BetterfinModule {
    @Singleton
    @Provides
    fun provideBetterfinLocalStore(@ApplicationContext context: Context): BetterfinLocalStore {
        return BetterfinLocalStore(context)
    }

    @Singleton
    @Provides
    fun provideBetterfinApiClient(): BetterfinApiClient {
        return BetterfinApiClient()
    }

    @Singleton
    @Provides
    fun provideBetterfinLibraryService(
        jellyfinApi: JellyfinApi,
        repository: JellyfinRepository,
        database: ServerDatabaseDao,
        localStore: BetterfinLocalStore,
    ): BetterfinLibraryService {
        return BetterfinLibraryService(jellyfinApi, repository, database, localStore)
    }

    @Singleton
    @Provides
    fun provideAutoErrorReporter(
        api: BetterfinApiClient,
        appPreferences: AppPreferences,
    ): AutoErrorReporter {
        return AutoErrorReporter(api, appPreferences)
    }
}
