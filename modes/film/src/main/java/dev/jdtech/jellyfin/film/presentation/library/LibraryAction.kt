package dev.jdtech.jellyfin.film.presentation.library

import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.SortBy
import dev.jdtech.jellyfin.models.SortOrder

sealed interface LibraryAction {
    data class OnItemClick(val item: FindroidItem) : LibraryAction

    data object OnBackClick : LibraryAction

    data class ChangeSorting(val sortBy: SortBy, val sortOrder: SortOrder) : LibraryAction

    data class SelectGenre(val genre: String?) : LibraryAction

    data object ShuffleShows : LibraryAction

    data class MarkPlayed(val item: FindroidItem) : LibraryAction

    data class MarkUnplayed(val item: FindroidItem) : LibraryAction

    data class ToggleFavorite(val item: FindroidItem) : LibraryAction
}
