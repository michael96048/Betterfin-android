package dev.jdtech.jellyfin.betterfin.playlist

/**
 * Playlist tile posters, matching Roku 1.0.6 playlistArt: up to 4 unique series or movie ids, with
 * episodes contributing their series id.
 */
object PlaylistArt {
    const val POSTER_LIMIT = 4

    data class PlaylistArtItem(
        val type: String?,
        val id: String?,
        val seriesId: String?,
    )

    fun artId(item: PlaylistArtItem): String {
        val type = item.type?.lowercase().orEmpty()
        if (type == "series" || type == "movie" || type == "video" || type == "musicvideo") {
            return item.id.orEmpty()
        }
        if (type == "episode") {
            return item.seriesId.orEmpty()
        }
        return ""
    }

    fun uniqueArtIds(items: List<PlaylistArtItem>, limit: Int = POSTER_LIMIT): List<String> {
        val ids = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        for (item in items) {
            val itemId = artId(item)
            if (itemId.isBlank()) continue
            val key = itemId.lowercase()
            if (!seen.add(key)) continue
            ids += itemId
            if (ids.size >= limit) break
        }
        return ids
    }

    fun posterUrl(baseUrl: String, itemId: String): String {
        if (baseUrl.isBlank() || itemId.isBlank()) return ""
        val root = baseUrl.trimEnd('/')
        return "$root/Items/$itemId/Images/Primary?maxHeight=180&maxWidth=120&quality=80"
    }
}
