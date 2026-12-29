package dev.jdtech.jellyfin.betterfin.home

import android.net.Uri
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidImages
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidShow
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

data class HomeRowSnapshotItem(
    val id: String,
    val type: String,
    val name: String,
    val seriesId: String? = null,
    val seriesName: String? = null,
    val seasonId: String? = null,
    val parentIndexNumber: Int = 0,
    val indexNumber: Int = 0,
    val productionYear: Int? = null,
    val runtimeTicks: Long = 0L,
    val playbackPositionTicks: Long = 0L,
    val playedPercentage: Double? = null,
    val played: Boolean = false,
    val favorite: Boolean = false,
    val lastPlayedEpochMs: Long = 0L,
    val primaryImage: String? = null,
    val backdropImage: String? = null,
    val showPrimaryImage: String? = null,
)

object HomeRowSnapshot {
    fun encode(items: List<FindroidItem>): String {
        val array = JSONArray()
        items.forEach { array.put(toJson(fromItem(it))) }
        return array.toString()
    }

    fun decode(raw: String?): List<FindroidItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
                val array = JSONArray(raw)
                buildList {
                    for (index in 0 until array.length()) {
                        fromJson(array.getJSONObject(index))?.let { add(it.toFindroidItem()) }
                    }
                }
            }
            .getOrDefault(emptyList())
    }

    fun fromItem(item: FindroidItem): HomeRowSnapshotItem {
        val type =
            when (item) {
                is FindroidEpisode -> "Episode"
                is FindroidShow -> "Series"
                else -> "Movie"
            }
        return HomeRowSnapshotItem(
            id = item.id.toString(),
            type = type,
            name = item.name,
            seriesId = (item as? FindroidEpisode)?.seriesId?.toString(),
            seriesName = (item as? FindroidEpisode)?.seriesName,
            seasonId = (item as? FindroidEpisode)?.seasonId?.toString(),
            parentIndexNumber = (item as? FindroidEpisode)?.parentIndexNumber ?: 0,
            indexNumber = (item as? FindroidEpisode)?.indexNumber ?: 0,
            productionYear =
                (item as? FindroidMovie)?.productionYear ?: (item as? FindroidShow)?.productionYear,
            runtimeTicks = item.runtimeTicks,
            playbackPositionTicks = item.playbackPositionTicks,
            playedPercentage =
                if (item.runtimeTicks > 0L) {
                    item.playbackPositionTicks.toDouble() / item.runtimeTicks.toDouble() * 100.0
                } else {
                    null
                },
            played = item.played,
            favorite = item.favorite,
            lastPlayedEpochMs = item.lastPlayedEpochMs,
            primaryImage = item.images.primary?.toString(),
            backdropImage = item.images.backdrop?.toString(),
            showPrimaryImage = item.images.showPrimary?.toString(),
        )
    }

    private fun toJson(item: HomeRowSnapshotItem): JSONObject =
        JSONObject()
            .put("id", item.id)
            .put("type", item.type)
            .put("name", item.name)
            .put("seriesId", item.seriesId)
            .put("seriesName", item.seriesName)
            .put("seasonId", item.seasonId)
            .put("parentIndexNumber", item.parentIndexNumber)
            .put("indexNumber", item.indexNumber)
            .put("productionYear", item.productionYear)
            .put("runtimeTicks", item.runtimeTicks)
            .put("playbackPositionTicks", item.playbackPositionTicks)
            .put("playedPercentage", item.playedPercentage)
            .put("played", item.played)
            .put("favorite", item.favorite)
            .put("lastPlayedEpochMs", item.lastPlayedEpochMs)
            .put("primaryImage", item.primaryImage)
            .put("backdropImage", item.backdropImage)
            .put("showPrimaryImage", item.showPrimaryImage)

    private fun fromJson(json: JSONObject): HomeRowSnapshotItem? {
        val id = json.optString("id")
        if (id.isBlank()) return null
        return HomeRowSnapshotItem(
            id = id,
            type = json.optString("type", "Movie"),
            name = json.optString("name"),
            seriesId = json.optString("seriesId").ifBlank { null },
            seriesName = json.optString("seriesName").ifBlank { null },
            seasonId = json.optString("seasonId").ifBlank { null },
            parentIndexNumber = json.optInt("parentIndexNumber"),
            indexNumber = json.optInt("indexNumber"),
            productionYear =
                json.optInt("productionYear").takeIf {
                    json.has("productionYear") && !json.isNull("productionYear")
                },
            runtimeTicks = json.optLong("runtimeTicks"),
            playbackPositionTicks = json.optLong("playbackPositionTicks"),
            playedPercentage =
                if (json.has("playedPercentage") && !json.isNull("playedPercentage")) {
                    json.optDouble("playedPercentage")
                } else {
                    null
                },
            played = json.optBoolean("played"),
            favorite = json.optBoolean("favorite"),
            lastPlayedEpochMs = json.optLong("lastPlayedEpochMs"),
            primaryImage = json.optString("primaryImage").ifBlank { null },
            backdropImage = json.optString("backdropImage").ifBlank { null },
            showPrimaryImage = json.optString("showPrimaryImage").ifBlank { null },
        )
    }
}

fun HomeRowSnapshotItem.toFindroidItem(): FindroidItem {
    val itemId = UUID.fromString(id)
    val images =
        FindroidImages(
            primary = primaryImage?.let(Uri::parse),
            backdrop = backdropImage?.let(Uri::parse),
            showPrimary = showPrimaryImage?.let(Uri::parse),
        )
    return when (type) {
        "Episode" ->
            FindroidEpisode(
                id = itemId,
                name = name,
                originalTitle = null,
                overview = "",
                indexNumber = indexNumber,
                indexNumberEnd = null,
                parentIndexNumber = parentIndexNumber,
                sources = emptyList(),
                played = played,
                favorite = favorite,
                canPlay = true,
                canDownload = false,
                runtimeTicks = runtimeTicks,
                playbackPositionTicks = playbackPositionTicks,
                premiereDate = null,
                seriesId = seriesId?.let(UUID::fromString) ?: itemId,
                seriesName = seriesName.orEmpty(),
                seasonId = seasonId?.let(UUID::fromString) ?: itemId,
                seasonName = null,
                communityRating = null,
                people = emptyList(),
                images = images,
                chapters = emptyList(),
                trickplayInfo = null,
                lastPlayedEpochMs = lastPlayedEpochMs,
            )
        "Series" ->
            FindroidShow(
                id = itemId,
                name = name,
                originalTitle = null,
                overview = "",
                sources = emptyList(),
                seasons = emptyList(),
                played = played,
                favorite = favorite,
                canPlay = true,
                canDownload = false,
                unplayedItemCount = null,
                genres = emptyList(),
                people = emptyList(),
                runtimeTicks = runtimeTicks,
                communityRating = null,
                officialRating = null,
                status = "Ended",
                productionYear = productionYear,
                endDate = null,
                trailer = null,
                images = images,
                lastPlayedEpochMs = lastPlayedEpochMs,
            )
        else ->
            FindroidMovie(
                id = itemId,
                name = name,
                originalTitle = null,
                overview = "",
                sources = emptyList(),
                played = played,
                favorite = favorite,
                canPlay = true,
                canDownload = false,
                runtimeTicks = runtimeTicks,
                playbackPositionTicks = playbackPositionTicks,
                premiereDate = null,
                people = emptyList(),
                genres = emptyList(),
                communityRating = null,
                officialRating = null,
                status = "Ended",
                productionYear = productionYear,
                endDate = null,
                trailer = null,
                images = images,
                chapters = emptyList(),
                trickplayInfo = null,
                lastPlayedEpochMs = lastPlayedEpochMs,
            )
    }
}
