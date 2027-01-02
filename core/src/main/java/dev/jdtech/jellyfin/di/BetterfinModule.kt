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
import dev.jdtech.jellyfin.betterfin.search.SearchIndexCoordinator
import dev.jdtech.jellyfin.betterfin.search.SearchIndexRepository
import dev.jdtech.jellyfin.betterfin.search.SearchIndexStore
import dev.jdtech.jellyfin.betterfin.shuffle.ShowShuffleWatchStore
import dev.jdtech.jellyfin.betterfin.watchlater.WatchLaterRepository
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
        shuffleWatchStore: ShowShuffleWatchStore,
    ): BetterfinLibraryService {
        return BetterfinLibraryService(
            jellyfinApi,
            repository,
            database,
            localStore,
            shuffleWatchStore,
        )
    }

    @Singleton
    @Provides
    fun provideShowShuffleWatchStore(@ApplicationContext context: Context): ShowShuffleWatchStore {
        return ShowShuffleWatchStore(context)
    }

    @Singleton
    @Provides
    fun provideAutoErrorReporter(
        api: BetterfinApiClient,
        appPreferences: AppPreferences,
    ): AutoErrorReporter {
        return AutoErrorReporter(api, appPreferences)
    }

    @Singleton
    @Provides
    fun provideSearchIndexStore(@ApplicationContext context: Context): SearchIndexStore {
        return SearchIndexStore(context)
    }

    @Singleton
    @Provides
    fun provideSearchIndexRepository(
        jellyfinApi: JellyfinApi,
        store: SearchIndexStore,
        repository: JellyfinRepository,
    ): SearchIndexRepository {
        return SearchIndexRepository(jellyfinApi, store, repository)
    }

    @Singleton
    @Provides
    fun provideSearchIndexCoordinator(
        jellyfinApi: JellyfinApi,
        appPreferences: AppPreferences,
        index: SearchIndexRepository,
    ): SearchIndexCoordinator {
        return SearchIndexCoordinator(jellyfinApi, appPreferences, index)
    }

    @Singleton
    @Provides
    fun provideWatchLaterRepository(
        jellyfinApi: JellyfinApi,
        repository: JellyfinRepository,
        database: ServerDatabaseDao,
    ): WatchLaterRepository {
        return WatchLaterRepository(jellyfinApi, repository, database)
    }
}
