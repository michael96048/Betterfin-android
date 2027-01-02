package dev.jdtech.jellyfin.film.presentation.home

import dev.jdtech.jellyfin.models.FindroidCollection
import dev.jdtech.jellyfin.models.FindroidItem

sealed interface HomeAction {
    data class OnItemClick(val item: FindroidItem) : HomeAction

    data class OnLibraryClick(val library: FindroidCollection) : HomeAction

    data object OnRetryClick : HomeAction

    data object OnSearchClick : HomeAction

    data object OnSettingsClick : HomeAction

    data object OnManageServers : HomeAction

    data class OnRemoveFromContinueWatching(val item: FindroidItem) : HomeAction

    data class OnRemoveFromNextUp(val item: FindroidItem) : HomeAction

    data class OnMarkPlayed(val item: FindroidItem) : HomeAction

    data class OnMarkUnplayed(val item: FindroidItem) : HomeAction

    data class OnToggleFavorite(val item: FindroidItem) : HomeAction
}
