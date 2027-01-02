package dev.jdtech.jellyfin.betterfin.favorite

import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidShow

object FavoriteAction {
    fun supported(item: FindroidItem): Boolean {
        return item is FindroidMovie ||
            item is FindroidShow ||
            item is FindroidEpisode ||
            item is FindroidSeason
    }

    fun addLabel(favorite: Boolean): Boolean = !favorite
}
