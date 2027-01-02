package dev.jdtech.jellyfin.betterfin.search

import dev.jdtech.jellyfin.models.CollectionType
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidShow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jellyfin.sdk.model.api.BaseItemKind

/**
 * Standard search scope, matching Roku searchScope: Home searches the whole library, a TV library
 * searches series, and a Movies library searches movies.
 */
object SearchScope {
    enum class Kind {
        ALL,
        SERIES,
        MOVIE,
    }

    private val _kind = MutableStateFlow(Kind.ALL)
    val kind = _kind.asStateFlow()

    fun set(kind: Kind) {
        _kind.value = kind
    }

    fun forLibrary(libraryType: CollectionType): Kind {
        return when (libraryType) {
            CollectionType.TvShows -> Kind.SERIES
            CollectionType.Movies -> Kind.MOVIE
            else -> Kind.ALL
        }
    }

    fun title(kind: Kind = _kind.value): String {
        return when (kind) {
            Kind.SERIES -> "Search TV Shows"
            Kind.MOVIE -> "Search Movies"
            Kind.ALL -> "Search"
        }
    }

    fun matches(item: FindroidItem, kind: Kind = _kind.value): Boolean {
        return when (kind) {
            Kind.SERIES -> item is FindroidShow
            Kind.MOVIE -> item is FindroidMovie
            Kind.ALL -> item is FindroidShow || item is FindroidMovie
        }
    }

    fun includeItemTypes(kind: Kind = _kind.value): List<BaseItemKind> {
        return when (kind) {
            Kind.SERIES -> listOf(BaseItemKind.SERIES)
            Kind.MOVIE -> listOf(BaseItemKind.MOVIE)
            Kind.ALL -> listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES)
        }
    }
}
