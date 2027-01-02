package dev.jdtech.jellyfin.film.presentation.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jdtech.jellyfin.betterfin.BetterfinLibraryService
import dev.jdtech.jellyfin.betterfin.search.SearchDebounce
import dev.jdtech.jellyfin.betterfin.search.SearchIndexCoordinator
import dev.jdtech.jellyfin.betterfin.search.SearchIndexMerge
import dev.jdtech.jellyfin.betterfin.search.SearchIndexRepository
import dev.jdtech.jellyfin.repository.JellyfinRepository
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

@HiltViewModel
class SearchViewModel
@Inject
constructor(
    private val repository: JellyfinRepository,
    private val betterfinLibraryService: BetterfinLibraryService,
    private val searchIndexRepository: SearchIndexRepository,
    private val searchIndexCoordinator: SearchIndexCoordinator,
) : ViewModel() {
    private val _state = MutableStateFlow(SearchState())
    val state = _state.asStateFlow()

    private var currentJob: Job? = null
    private var searchGeneration = 0
    private var previousQuery: String? = null

    private fun search(query: String) {
        val trimmed = query.trim()
        if (trimmed == previousQuery) return
        previousQuery = trimmed
        val generation = ++searchGeneration
        currentJob?.cancel()

        if (!SearchDebounce.shouldSearch(trimmed)) {
            _state.value = SearchState(items = emptyList(), loading = false)
            return
        }

        currentJob = viewModelScope.launch {
            try {
                delay(SearchDebounce.PAUSE_MS)
                if (generation != searchGeneration) return@launch

                searchIndexCoordinator.ensureLoaded()
                val scopeKind = dev.jdtech.jellyfin.betterfin.search.SearchScope.kind.value
                val local =
                    withContext(Dispatchers.Default) {
                        searchIndexRepository.localSearch(trimmed).filter {
                            dev.jdtech.jellyfin.betterfin.search.SearchScope.matches(it, scopeKind)
                        }
                    }
                if (generation != searchGeneration) return@launch
                _state.emit(SearchState(items = local, loading = true))
                searchIndexCoordinator.syncInBackground()

                val server =
                    withTimeoutOrNull(SearchDebounce.SERVER_TIMEOUT_MS) {
                        try {
                            betterfinLibraryService.searchMoviesAndShows(trimmed, scopeKind)
                        } catch (_: Exception) {
                            repository.getSearchItems(trimmed).filter {
                                dev.jdtech.jellyfin.betterfin.search.SearchScope.matches(
                                    it,
                                    scopeKind,
                                )
                            }
                        }
                    } ?: emptyList()
                if (generation != searchGeneration) return@launch
                _state.emit(
                    SearchState(
                        items =
                            SearchIndexMerge.mergeResults(local, server, trimmed).filter {
                                dev.jdtech.jellyfin.betterfin.search.SearchScope.matches(
                                    it,
                                    scopeKind,
                                )
                            },
                        loading = false,
                    ),
                )
            } catch (_: CancellationException) {} catch (e: Exception) {
                Timber.e(e)
                if (generation == searchGeneration) {
                    _state.emit(_state.value.copy(loading = false))
                }
            }
        }
    }

    fun onScopeChanged() {
        val query = previousQuery ?: return
        previousQuery = null
        search(query)
    }

    fun onAction(action: SearchAction) {
        when (action) {
            is SearchAction.Search -> search(query = action.query)
            else -> Unit
        }
    }
}
