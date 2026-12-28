package dev.jdtech.jellyfin.film.presentation.home

sealed interface HomeEvent {
    data object RemoveFromContinueWatchingFailed : HomeEvent

    data object MarkWatchedFailed : HomeEvent
}
