package dev.jdtech.jellyfin.betterfin.search

import android.net.Uri
import dev.jdtech.jellyfin.models.FindroidImages
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidShow
import java.util.UUID
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType

data class SearchIndexEntry(
    val id: String,
    val name: String,
    val originalTitle: String? = null,
    val sortName: String? = null,
    val year: Int? = null,
    val type: String,
    val primaryImageTag: String? = null,
)

data class SearchIndexSnapshot(
    val serverId: String,
    val userId: String,
    val lastSyncEpochMs: Long = 0L,
    val entries: List<SearchIndexEntry> = emptyList(),
)

fun BaseItemDto.toSearchIndexEntry(): SearchIndexEntry? {
    val kind =
        when (type) {
            BaseItemKind.MOVIE -> "Movie"
            BaseItemKind.SERIES -> "Series"
            else -> return null
        }
    return SearchIndexEntry(
        id = id.toString(),
        name = name.orEmpty(),
        originalTitle = originalTitle,
        sortName = sortName,
        year = productionYear,
        type = kind,
        primaryImageTag = imageTags?.get(ImageType.PRIMARY),
    )
}

fun SearchIndexEntry.toFindroidItem(baseUrl: String): FindroidItem? {
    val itemId = runCatching { UUID.fromString(id) }.getOrNull() ?: return null
    val images =
        FindroidImages(
            primary =
                primaryImageTag?.let { tag ->
                    Uri.parse(baseUrl.trimEnd('/'))
                        .buildUpon()
                        .appendEncodedPath("Items/$itemId/Images/Primary")
                        .appendQueryParameter("tag", tag)
                        .build()
                },
        )
    return if (type == "Series") {
        FindroidShow(
            id = itemId,
            name = name,
            originalTitle = originalTitle,
            overview = "",
            sources = emptyList(),
            seasons = emptyList(),
            played = false,
            favorite = false,
            canPlay = true,
            canDownload = false,
            unplayedItemCount = null,
            genres = emptyList(),
            people = emptyList(),
            runtimeTicks = 0L,
            communityRating = null,
            officialRating = null,
            status = "",
            productionYear = year,
            endDate = null,
            trailer = null,
            images = images,
        )
    } else {
        FindroidMovie(
            id = itemId,
            name = name,
            originalTitle = originalTitle,
            overview = "",
            sources = emptyList(),
            played = false,
            favorite = false,
            canPlay = true,
            canDownload = false,
            runtimeTicks = 0L,
            playbackPositionTicks = 0L,
            premiereDate = null,
            people = emptyList(),
            genres = emptyList(),
            communityRating = null,
            officialRating = null,
            status = "",
            productionYear = year,
            endDate = null,
            trailer = null,
            images = images,
            chapters = emptyList(),
            trickplayInfo = null,
        )
    }
}
