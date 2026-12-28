package dev.jdtech.jellyfin.film.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jdtech.jellyfin.betterfin.BetterfinLibraryService
import dev.jdtech.jellyfin.betterfin.home.HomeRowCatalog
import dev.jdtech.jellyfin.betterfin.prefs.BetterfinLocalStore
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.film.R as FilmR
import dev.jdtech.jellyfin.models.CollectionType
import dev.jdtech.jellyfin.models.HomeItem
import dev.jdtech.jellyfin.models.HomeSection
import dev.jdtech.jellyfin.models.UiText
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.utils.toView
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

@HiltViewModel
class HomeViewModel
@Inject
constructor(
    val repository: JellyfinRepository,
    val appPreferences: AppPreferences,
    val database: ServerDatabaseDao,
    private val betterfinLibraryService: BetterfinLibraryService,
    private val betterfinLocalStore: BetterfinLocalStore,
) : ViewModel() {
    private val _state = MutableStateFlow(HomeState())
    val state = _state.asStateFlow()

    private val eventsChannel = Channel<HomeEvent>()
    val events = eventsChannel.receiveAsFlow()

    private val pendingHiddenIds = mutableSetOf<UUID>()

    private val uuidSuggestions = UUID.fromString("31e47044-9b79-4bb0-99d0-0e477ed65420")
    private val uuidContinueWatching =
        UUID(4937169328197226115, -4704919157662094443) // 44845958-8326-4e83-beb4-c4f42e9eeb95
    private val uuidNextUp =
        UUID(1783371395749072194, -6164625418200444295) // 18bfced5-f237-4d42-aa72-d9d7fed19279

    private val uiTextContinueWatching = UiText.StringResource(FilmR.string.continue_watching)
    private val uiTextNextUp = UiText.StringResource(FilmR.string.next_up)

    fun loadData() {
        Timber.i("Loading data")
        viewModelScope.launch(Dispatchers.Default) {
            _state.emit(_state.value.copy(isLoading = true, error = null))
            try {
                appPreferences.getValue(appPreferences.currentServer)?.let { serverId ->
                    loadServerName(serverId)
                }

                val rows = betterfinLocalStore.homeRows()
                _state.update {
                    it.copy(rowOrder = rows.filter { row -> row.visible }.map { row -> row.id })
                }

                val results = coroutineScope {
                    listOf(
                            async { loadSection("suggestions", core = true) { loadSuggestions() } },
                            async {
                                loadSection("recommended", core = false) { loadRecommended() }
                            },
                            async { loadSection("resume", core = true) { loadResumeItems() } },
                            async {
                                loadSection("pinned", core = false) { loadPinnedPlaylists() }
                            },
                            async { loadSection("views", core = true) { loadViews() } },
                        )
                        .awaitAll()
                }

                val coreResults = results.filter { it.core }
                val allCoreFailed = coreResults.isNotEmpty() && coreResults.all { !it.ok }
                val hasContent =
                    _state.value.suggestionsSection != null ||
                        _state.value.resumeSection != null ||
                        _state.value.views.isNotEmpty()
                if (allCoreFailed && !hasContent) {
                    _state.update {
                        it.copy(
                            error =
                                Exception(
                                    "Home could not be loaded. Check the connection and retry.",
                                ),
                        )
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Home load failed")
                val hasContent =
                    _state.value.suggestionsSection != null ||
                        _state.value.resumeSection != null ||
                        _state.value.views.isNotEmpty()
                if (!hasContent) {
                    _state.emit(
                        _state.value.copy(
                            error =
                                Exception(
                                    "Home could not be loaded. Check the connection and retry.",
                                ),
                        ),
                    )
                }
            }
            _state.emit(_state.value.copy(isLoading = false))
        }
    }

    private data class SectionResult(val core: Boolean, val ok: Boolean)

    private suspend fun loadSection(
        name: String,
        core: Boolean,
        load: suspend () -> Unit,
    ): SectionResult {
        return try {
            load()
            SectionResult(core = core, ok = true)
        } catch (e: Exception) {
            Timber.e(e, "Home section $name failed")
            SectionResult(core = core, ok = false)
        }
    }

    private suspend fun loadServerName(serverId: String) {
        val server = database.getServer(serverId)
        if (server != null) {
            _state.emit(_state.value.copy(server = server))
        }
    }

    private suspend fun loadSuggestions() {
        Timber.i("Loading suggestions")
        if (!appPreferences.getValue(appPreferences.homeSuggestions)) {
            _state.emit(_state.value.copy(suggestionsSection = null))
            return
        }

        val items = repository.getSuggestions()

        val section =
            if (items.isEmpty()) {
                null
            } else {
                HomeItem.Suggestions(id = uuidSuggestions, items = items)
            }

        _state.emit(_state.value.copy(suggestionsSection = section))
    }

    private suspend fun loadResumeItems() {
        Timber.i("Loading resume items")
        if (!appPreferences.getValue(appPreferences.homeContinueWatching)) {
            _state.emit(_state.value.copy(resumeSection = null))
            return
        }

        val loaded = betterfinLibraryService.loadUnifiedContinueWatching()
        pendingHiddenIds.removeAll { id -> loaded.none { it.id == id } }
        val resumeItems = loaded.filter { it.id !in pendingHiddenIds }
        if (
            !betterfinLocalStore
                .homeRows()
                .first { it.id == HomeRowCatalog.CONTINUE_WATCHING }
                .visible
        ) {
            _state.emit(_state.value.copy(resumeSection = null))
            return
        }

        val section =
            if (resumeItems.isEmpty()) {
                null
            } else {
                HomeItem.Section(
                    HomeSection(uuidContinueWatching, uiTextContinueWatching, resumeItems),
                )
            }

        _state.emit(_state.value.copy(resumeSection = section))
    }

    private suspend fun loadNextUpItems() {
        _state.emit(_state.value.copy(nextUpSection = null))
    }

    private suspend fun loadRecommended() {
        if (!appPreferences.getValue(appPreferences.homeRecommended)) {
            _state.emit(_state.value.copy(recommendedSection = null))
            return
        }
        if (!betterfinLocalStore.homeRows().first { it.id == HomeRowCatalog.RECOMMENDED }.visible) {
            _state.emit(_state.value.copy(recommendedSection = null))
            return
        }
        val items = betterfinLibraryService.loadRecommendations().map { it.item }
        val section =
            if (items.isEmpty()) {
                null
            } else {
                HomeItem.Section(
                    HomeSection(
                        UUID.fromString("7c2d1a90-4b11-4f0a-9d3e-2f6a8c1b0e55"),
                        UiText.StringResource(FilmR.string.recommended_for_you),
                        items,
                    ),
                )
            }
        _state.emit(_state.value.copy(recommendedSection = section))
    }

    private suspend fun loadPinnedPlaylists() {
        if (
            !betterfinLocalStore
                .homeRows()
                .first { it.id == HomeRowCatalog.PINNED_PLAYLISTS }
                .visible
        ) {
            _state.emit(_state.value.copy(pinnedSection = null))
            return
        }
        val items = betterfinLibraryService.loadPinnedPlaylistShows()
        val section =
            if (items.isEmpty()) {
                null
            } else {
                HomeItem.Section(
                    HomeSection(
                        UUID.fromString("0b7e4c21-9a55-4d18-8f02-6c1d9a7b3e44"),
                        UiText.StringResource(FilmR.string.pinned_playlists),
                        items,
                    ),
                )
            }
        _state.emit(_state.value.copy(pinnedSection = section))
    }

    private suspend fun loadViews() {
        Timber.i("Loading views")
        val items =
            if (appPreferences.getValue(appPreferences.homeLatest)) {
                repository
                    .getUserViews()
                    .filter { view ->
                        CollectionType.fromString(view.collectionType?.serialName) in
                            CollectionType.supported
                    }
                    .map { view -> view to repository.getLatestMedia(view.id) }
                    .filter { (_, latest) -> latest.isNotEmpty() }
                    .map { (view, latest) -> view.toView(latest) }
                    .map { HomeItem.ViewItem(it) }
            } else {
                emptyList()
            }

        _state.emit(_state.value.copy(views = items))
    }

    fun onAction(action: HomeAction) {
        when (action) {
            is HomeAction.OnRetryClick -> {
                loadData()
            }
            is HomeAction.OnRemoveFromContinueWatching -> {
                removeFromContinueWatching(action.item)
            }
            is HomeAction.OnRemoveFromNextUp -> {
                removeFromContinueWatching(action.item)
            }
            is HomeAction.OnMarkPlayed -> {
                viewModelScope.launch {
                    repository.markAsPlayed(action.item.id)
                    loadData()
                }
            }
            is HomeAction.OnMarkUnplayed -> {
                viewModelScope.launch {
                    repository.markAsUnplayed(action.item.id)
                    loadData()
                }
            }
            else -> Unit
        }
    }

    private fun removeFromContinueWatching(item: dev.jdtech.jellyfin.models.FindroidItem) {
        val previous = _state.value.resumeSection
        pendingHiddenIds += item.id
        previous?.let { section ->
            val remaining = section.homeSection.items.filter { it.id != item.id }
            _state.update {
                it.copy(
                    resumeSection =
                        if (remaining.isEmpty()) {
                            null
                        } else {
                            HomeItem.Section(section.homeSection.copy(items = remaining))
                        },
                )
            }
        }
        viewModelScope.launch {
            val removed =
                if (
                    item is dev.jdtech.jellyfin.models.FindroidEpisode &&
                        item.playbackPositionTicks <= 0L
                ) {
                    betterfinLibraryService.hideFromNextUp(item)
                } else {
                    betterfinLibraryService.hideFromContinueWatching(item.id)
                }
            if (!removed) {
                pendingHiddenIds -= item.id
                _state.update { it.copy(resumeSection = previous) }
                eventsChannel.send(HomeEvent.RemoveFromContinueWatchingFailed)
            }
        }
    }
}
