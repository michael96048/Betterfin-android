package dev.jdtech.jellyfin.presentation.film

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jdtech.jellyfin.betterfin.search.SearchScope
import dev.jdtech.jellyfin.film.presentation.search.SearchAction
import dev.jdtech.jellyfin.film.presentation.search.SearchViewModel
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.presentation.film.components.FilmSearchBar

@Composable
fun LibrarySearchScreen(
    onItemClick: (FindroidItem) -> Unit,
    onBackClick: () -> Unit,
    searchViewModel: SearchViewModel = hiltViewModel(),
) {
    val searchState by searchViewModel.state.collectAsStateWithLifecycle()
    val searchKind by SearchScope.kind.collectAsStateWithLifecycle()
    val searchBarState = rememberSearchBarState(initialValue = SearchBarValue.Expanded)

    LaunchedEffect(searchKind) { searchViewModel.onScopeChanged() }

    FilmSearchBar(
        state = searchState,
        searchBarState = searchBarState,
        onAction = { action ->
            when (action) {
                is SearchAction.OnItemClick -> onItemClick(action.item)
                else -> Unit
            }
            searchViewModel.onAction(action)
        },
        modifier = Modifier.fillMaxWidth().fillMaxSize(),
        placeholder = SearchScope.title(searchKind),
        onExpandedBack = onBackClick,
    )
}
