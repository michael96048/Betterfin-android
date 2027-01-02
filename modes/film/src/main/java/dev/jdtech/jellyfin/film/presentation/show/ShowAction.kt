package dev.jdtech.jellyfin.film.presentation.show

import dev.jdtech.jellyfin.models.FindroidItem
import java.util.UUID

sealed interface ShowAction {
    data class Play(val startFromBeginning: Boolean = false) : ShowAction

    data class PlayTrailer(val trailer: String) : ShowAction

    data object MarkAsPlayed : ShowAction

    data object UnmarkAsPlayed : ShowAction

    data object MarkAsFavorite : ShowAction

    data object UnmarkAsFavorite : ShowAction

    data object OnBackClick : ShowAction

    data object OnHomeClick : ShowAction

    data class NavigateToItem(val item: FindroidItem) : ShowAction

    data class NavigateToPerson(val personId: UUID) : ShowAction

    data object ResetForRewatch : ShowAction

    data object Shuffle : ShowAction

    data object ShuffleShows : ShowAction

    data object RemoveFromNextUp : ShowAction

    data class MarkSeasonPlayed(val seasonId: UUID) : ShowAction

    data class MarkSeasonUnplayed(val seasonId: UUID) : ShowAction

    data class ToggleSeasonFavorite(val seasonId: UUID, val favorite: Boolean) : ShowAction

    data object ToggleWatchLater : ShowAction
}
