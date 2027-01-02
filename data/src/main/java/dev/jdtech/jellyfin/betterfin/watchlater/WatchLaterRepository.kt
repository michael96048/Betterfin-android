package dev.jdtech.jellyfin.betterfin.watchlater

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.toFindroidItem
import dev.jdtech.jellyfin.repository.JellyfinRepository
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.extensions.playlistApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CreatePlaylistDto
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.serializer.toUUID
import timber.log.Timber

object WatchLaterRemoval {
    fun entryIds(items: List<BaseItemDto>, itemId: UUID): List<String>? {
        val matches = items.filter { it.id == itemId }
        if (matches.isEmpty()) return null
        val entryIds = matches.mapNotNull { it.playlistItemId?.takeIf(String::isNotBlank) }
        return entryIds.takeIf { it.size == matches.size }
    }
}

object WatchLaterNames {
    const val SERVER_PLAYLIST = "|My List|"

    fun displayName(name: String?): String? =
        if (name?.startsWith(SERVER_PLAYLIST) == true) "Watch Later" else name
}

class WatchLaterRepository(
    private val jellyfinApi: JellyfinApi,
    private val repository: JellyfinRepository,
    private val database: ServerDatabaseDao,
) {
    suspend fun playlistId(): UUID? = findPlaylist() ?: createPlaylist()

    suspend fun items(): List<FindroidItem> {
        val id = findPlaylist() ?: return emptyList()
        return playlistItems(id).mapNotNull { it.toFindroidItem(repository, database) }
    }

    suspend fun contains(itemId: UUID): Boolean =
        playlistItems(findPlaylist() ?: return false).any { it.id == itemId }

    suspend fun setSaved(itemId: UUID, saved: Boolean): Boolean {
        val playlistId = playlistId() ?: return false
        return try {
            if (saved) {
                withContext(Dispatchers.IO) {
                    jellyfinApi.api.playlistApi.addItemToPlaylist(
                        playlistId = playlistId,
                        ids = listOf(itemId),
                    )
                }
                true
            } else {
                val entryIds =
                    WatchLaterRemoval.entryIds(playlistItems(playlistId), itemId) ?: return false
                withContext(Dispatchers.IO) {
                    jellyfinApi.api.playlistApi.removeItemFromPlaylist(
                        playlistId = playlistId.toString(),
                        entryIds = entryIds,
                    )
                }
                true
            }
        } catch (error: Exception) {
            Timber.w(error, "Unable to update Watch Later")
            false
        }
    }

    private suspend fun playlistItems(playlistId: UUID): List<BaseItemDto> =
        try {
            withContext(Dispatchers.IO) {
                jellyfinApi.api.playlistApi
                    .getPlaylistItems(playlistId = playlistId, userId = jellyfinApi.userId)
                    .content
                    .items
            }
        } catch (error: Exception) {
            Timber.w(error, "Unable to load Watch Later")
            emptyList()
        }

    private suspend fun findPlaylist(): UUID? =
        try {
            withContext(Dispatchers.IO) {
                jellyfinApi.libraryApi
                    .getItems(
                        jellyfinApi.userId!!,
                        includeItemTypes = listOf(BaseItemKind.PLAYLIST),
                        recursive = true,
                        searchTerm = WatchLaterNames.SERVER_PLAYLIST,
                    )
                    .content
                    .items
                    .firstOrNull { it.name?.startsWith(WatchLaterNames.SERVER_PLAYLIST) == true }
                    ?.id
            }
        } catch (error: Exception) {
            Timber.w(error, "Unable to find Watch Later playlist")
            null
        }

    private suspend fun createPlaylist(): UUID? =
        try {
            withContext(Dispatchers.IO) {
                jellyfinApi.api.playlistApi
                    .createPlaylist(
                        CreatePlaylistDto(
                            name = WatchLaterNames.SERVER_PLAYLIST,
                            ids = emptyList(),
                            userId = jellyfinApi.userId,
                            mediaType = MediaType.VIDEO,
                            users = emptyList(),
                            isPublic = false,
                        ),
                    )
                    .content
                    .id
                    .toUUID()
            }
        } catch (error: Exception) {
            Timber.w(error, "Unable to create Watch Later playlist")
            null
        }
}
