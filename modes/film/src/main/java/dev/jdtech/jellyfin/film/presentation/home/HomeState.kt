package dev.jdtech.jellyfin.film.presentation.home

import dev.jdtech.jellyfin.models.HomeItem
import dev.jdtech.jellyfin.models.Server
import java.util.UUID

data class HomeState(
    val server: Server? = null,
    val serverCaption: String = "",
    val userName: String = "",
    val userId: UUID? = null,
    val suggestionsSection: HomeItem.Suggestions? = null,
    val resumeSection: HomeItem.Section? = null,
    val nextUpSection: HomeItem.Section? = null,
    val recommendedSection: HomeItem.Section? = null,
    val watchLaterSection: HomeItem.Section? = null,
    val pinnedSection: HomeItem.Section? = null,
    val rowOrder: List<String> = emptyList(),
    val views: List<HomeItem.ViewItem> = emptyList(),
    val isLoading: Boolean = false,
    val error: Exception? = null,
)
