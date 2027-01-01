package dev.jdtech.jellyfin.presentation.betterfin

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jdtech.jellyfin.betterfin.BetterfinLibraryService
import dev.jdtech.jellyfin.betterfin.api.BetterfinApiClient
import dev.jdtech.jellyfin.betterfin.prefs.BetterfinLocalStore
import javax.inject.Inject

@HiltViewModel
class BetterfinViewModel
@Inject
constructor(
    val api: BetterfinApiClient,
    val localStore: BetterfinLocalStore,
    val libraryService: BetterfinLibraryService,
    val searchIndexCoordinator: dev.jdtech.jellyfin.betterfin.search.SearchIndexCoordinator,
) : ViewModel()
