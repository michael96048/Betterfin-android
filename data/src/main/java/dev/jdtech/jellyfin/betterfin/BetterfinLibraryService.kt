package dev.jdtech.jellyfin.betterfin

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.betterfin.genre.GenreFilter
import dev.jdtech.jellyfin.betterfin.prefs.BetterfinLocalStore
import dev.jdtech.jellyfin.betterfin.quality.LowQualityDetector
import dev.jdtech.jellyfin.betterfin.quality.QualityUpgradePinning
import dev.jdtech.jellyfin.betterfin.recommendations.PlayedEpisodeSeed
import dev.jdtech.jellyfin.betterfin.recommendations.RecommendationCandidate
import dev.jdtech.jellyfin.betterfin.recommendations.RecommendationEngine
import dev.jdtech.jellyfin.betterfin.recommendations.RecommendationSeed
import dev.jdtech.jellyfin.betterfin.recommendations.SeriesSeedState
import dev.jdtech.jellyfin.betterfin.search.SearchMatcher
import dev.jdtech.jellyfin.betterfin.search.SearchResultFilter
import dev.jdtech.jellyfin.betterfin.showshuffle.ShowShuffleEngine
import dev.jdtech.jellyfin.betterfin.showshuffle.ShuffleEpisode
import dev.jdtech.jellyfin.betterfin.watch.EpisodeJump
import dev.jdtech.jellyfin.betterfin.watch.WatchEpisode
import dev.jdtech.jellyfin.betterfin.watch.WatchStateEngine
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.toEpochMs
import dev.jdtech.jellyfin.models.toFindroidEpisode
import dev.jdtech.jellyfin.models.toFindroidItem
import dev.jdtech.jellyfin.repository.JellyfinRepository
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.extensions.displayPreferenceApi
import org.jellyfin.sdk.api.client.extensions.genreApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.playlistApi
import org.jellyfin.sdk.api.client.extensions.showApi
import org.jellyfin.sdk.api.client.extensions.userDataApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CreatePlaylistDto
import org.jellyfin.sdk.model.api.DisplayPreferencesDto
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.PlayAccess
import org.jellyfin.sdk.model.api.ScrollDirection
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.UpdateUserItemDataDto
import org.jellyfin.sdk.model.serializer.toUUID
import timber.log.Timber

data class RecommendedFindroidItem(val item: FindroidItem, val reason: String)

data class BetterfinPlaylist(val id: UUID, val name: String, val seriesIds: List<String>)

class BetterfinLibraryService
constructor(
    private val jellyfinApi: JellyfinApi,
    private val repository: JellyfinRepository,
    private val database: ServerDatabaseDao,
    private val localStore: BetterfinLocalStore,
    private val shuffleWatchStore: dev.jdtech.jellyfin.betterfin.shuffle.ShowShuffleWatchStore,
) {
    suspend fun searchMoviesAndShows(
        query: String,
        kind: dev.jdtech.jellyfin.betterfin.search.SearchScope.Kind =
            dev.jdtech.jellyfin.betterfin.search.SearchScope.kind.value,
    ): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            if (query.isBlank()) return@withContext emptyList()
            val collected = linkedMapOf<UUID, FindroidItem>()
            for (fallback in SearchMatcher.fallbackQueries(query)) {
                val items = runCatching {
                    jellyfinApi.libraryApi
                        .getItems(
                            jellyfinApi.userId!!,
                            searchTerm = fallback,
                            includeItemTypes =
                                dev.jdtech.jellyfin.betterfin.search.SearchScope.includeItemTypes(
                                    kind,
                                ),
                            recursive = true,
                            limit = 50,
                        )
                        .content
                        .items
                }
                    .getOrDefault(emptyList())
                for (dto in items) {
                    val item = dto.toFindroidItem(repository, database) ?: continue
                    if (dev.jdtech.jellyfin.betterfin.search.SearchScope.matches(item, kind)) {
                        collected.putIfAbsent(item.id, item)
                    }
                }
                if (!SearchResultFilter.shouldContinueFallbackQueries(collected.size, 12)) break
            }
            collected.values
                .filter { SearchResultFilter.matches(query, it.name, it.originalTitle) }
                .sortedByDescending { SearchResultFilter.score(query, it.name, it.originalTitle) }
        }

    suspend fun hideFromContinueWatching(itemId: UUID): Boolean =
        withContext(Dispatchers.IO) {
            val userId = jellyfinApi.userId ?: return@withContext false
            val updated = runCatching {
                jellyfinApi.userDataApi.updateItemUserData(
                    itemId = itemId,
                    userId = userId,
                    data = UpdateUserItemDataDto(playbackPositionTicks = 0, played = false),
                )
            }
                .isSuccess
            if (updated) {
                database.setPlaybackPositionTicks(itemId, userId, 0)
                database.setPlayed(userId, itemId, false)
            }
            updated
        }

    suspend fun hideFromNextUp(item: FindroidItem): Boolean {
        val hiddenFromServer = hideFromContinueWatching(item.id)
        val seriesId =
            when (item) {
                is FindroidEpisode -> item.seriesId
                is FindroidShow -> item.id
                else -> null
            }
        if (seriesId != null) {
            val hidden = hiddenNextUpSeriesIds().toMutableList()
            if (hidden.none { it.equals(seriesId.toString(), ignoreCase = true) }) {
                hidden += seriesId.toString()
            }
            writeIds(
                BetterfinConstants.HIDDEN_NEXT_UP_PREFS_ID,
                BetterfinConstants.HIDDEN_NEXT_UP_PREF_KEY,
                hidden,
            )
        }
        return hiddenFromServer || seriesId != null
    }

    data class ContinueWatchingLoad(val items: List<FindroidItem>, val ok: Boolean)

    suspend fun loadUnifiedContinueWatching(): ContinueWatchingLoad = coroutineScope {
        val resumeDeferred = async {
            runCatching { repository.getResumeItems() }
        }
        val nextUpDeferred = async {
            runCatching { filterHiddenNextUp(repository.getNextUp()) }
        }
        val resumeResult = resumeDeferred.await()
        val nextUpResult = nextUpDeferred.await()
        val resume = resumeResult.getOrDefault(emptyList())
        val nextUp = nextUpResult.getOrDefault(emptyList())
        val missingSeriesIds =
            nextUp.filter { it.lastPlayedEpochMs <= 0L }.map { it.seriesId }.distinct()
        val seriesPlayed =
            if (missingSeriesIds.isEmpty()) {
                emptyMap()
            } else {
                runCatching {
                        kotlinx.coroutines.withTimeoutOrNull(4_000L) {
                            loadSeriesLastPlayed(missingSeriesIds)
                        } ?: emptyMap()
                    }
                    .getOrDefault(emptyMap())
            }
        val filledNextUp = nextUp.map { episode ->
            if (episode.lastPlayedEpochMs > 0L) {
                episode
            } else {
                episode.copy(lastPlayedEpochMs = seriesPlayed[episode.seriesId] ?: 0L)
            }
        }
        ContinueWatchingLoad(
            items =
                shuffleWatchStore.filterContinueWatching(
                    dev.jdtech.jellyfin.betterfin.home.UnifiedContinueWatching.merge(
                        resume,
                        filledNextUp,
                    ),
                ),
            ok = resumeResult.isSuccess || nextUpResult.isSuccess,
        )
    }

    private suspend fun loadSeriesLastPlayed(seriesIds: List<UUID>): Map<UUID, Long> =
        withContext(Dispatchers.IO) {
            val userId = jellyfinApi.userId ?: return@withContext emptyMap()
            runCatching {
                    jellyfinApi.libraryApi
                        .getItems(userId = userId, ids = seriesIds)
                        .content
                        .items
                        .associate { dto ->
                            dto.id to dto.userData?.lastPlayedDate.toEpochMs()
                        }
                }
                .getOrDefault(emptyMap())
        }

    suspend fun loadItemsByIds(ids: List<UUID>): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            if (ids.isEmpty()) return@withContext emptyList()
            val userId = jellyfinApi.userId ?: return@withContext emptyList()
            runCatching {
                    jellyfinApi.libraryApi
                        .getItems(userId = userId, ids = ids)
                        .content
                        .items
                        .mapNotNull { it.toFindroidItem(repository, database) }
                }
                .getOrDefault(emptyList())
        }

    suspend fun filterHiddenNextUp(items: List<FindroidEpisode>): List<FindroidEpisode> {
        val hidden = hiddenNextUpSeriesIds().map { it.lowercase() }.toSet()
        val visible =
            if (hidden.isEmpty()) items
            else items.filter { it.seriesId.toString().lowercase() !in hidden }
        return shuffleWatchStore.filterContinueWatching(visible).filterIsInstance<FindroidEpisode>()
    }

    suspend fun resetSeriesForRewatch(seriesId: UUID): Boolean =
        withContext(Dispatchers.IO) {
            try {
                jellyfinApi.userDataApi.markUnplayedItem(seriesId, jellyfinApi.userId)
                val episodes = loadSeriesEpisodeDtos(seriesId)
                for (episode in episodes) {
                    val played = episode.userData?.played == true
                    val position = episode.userData?.playbackPositionTicks ?: 0L
                    if (played || position > 0L) {
                        jellyfinApi.userDataApi.markUnplayedItem(episode.id, jellyfinApi.userId)
                        hideFromContinueWatching(episode.id)
                    }
                }
                unhideNextUpSeries(seriesId)
                true
            } catch (error: Exception) {
                Timber.e(error, "Unable to reset series for rewatch")
                false
            }
        }

    suspend fun detectJump(episode: FindroidEpisode): EpisodeJump? {
        if (WatchStateEngine.isSpecialEpisode(episode.parentIndexNumber)) return null
        val ordered =
            WatchStateEngine.orderedRegularEpisodes(
                loadSeriesEpisodes(episode.seriesId).map { it.toWatchEpisode() },
            )
        return WatchStateEngine.detectEpisodeJump(ordered, episode.id.toString())
    }

    suspend fun applyJump(episode: FindroidEpisode, jump: EpisodeJump) {
        val ordered =
            WatchStateEngine.orderedRegularEpisodes(
                loadSeriesEpisodes(episode.seriesId).map { it.toWatchEpisode() },
            )
        if (jump.direction == "forward" || jump.direction == "backward") {
            for (id in WatchStateEngine.episodesNeedingPlayedMark(ordered, jump.selectedIndex)) {
                runCatching { repository.markAsPlayed(UUID.fromString(id)) }
            }
        }
        if (jump.direction == "backward") {
            for (id in WatchStateEngine.episodeIdsFromInclusive(ordered, jump.selectedIndex + 1)) {
                runCatching {
                    repository.markAsUnplayed(UUID.fromString(id))
                    hideFromContinueWatching(UUID.fromString(id))
                }
            }
        }
        unhideNextUpSeries(episode.seriesId)
    }

    suspend fun loadSeriesEpisodes(seriesId: UUID): List<FindroidEpisode> =
        withContext(Dispatchers.IO) {
            loadSeriesEpisodeDtos(seriesId).mapNotNull {
                it.toFindroidEpisode(repository, database)
            }
        }

    private val playlistArtCache = mutableMapOf<String, List<String>>()

    suspend fun playlistPosterUrls(playlistId: UUID): List<String> {
        val key = playlistId.toString().lowercase()
        playlistArtCache[key]?.let {
            return it
        }
        val items = runCatching {
            withContext(Dispatchers.IO) {
                jellyfinApi.api.playlistApi
                    .getPlaylistItems(playlistId = playlistId, userId = jellyfinApi.userId)
                    .content
                    .items
            }
        }
            .getOrDefault(emptyList())
        val serverIds =
            dev.jdtech.jellyfin.betterfin.playlist.PlaylistArt.uniqueArtIds(
                items.map { item ->
                    dev.jdtech.jellyfin.betterfin.playlist.PlaylistArt.PlaylistArtItem(
                        type = item.type?.serialName ?: item.type?.name,
                        id = item.id.toString(),
                        seriesId = item.seriesId?.toString(),
                    )
                },
            )
        val ids =
            dev.jdtech.jellyfin.betterfin.playlist.PlaylistArt.artIdsOrLocalSeries(
                serverIds,
                if (serverIds.isEmpty()) getSeriesIds(playlistId) else emptyList(),
            )
        val baseUrl = repository.getBaseUrl()
        val urls =
            ids.map { dev.jdtech.jellyfin.betterfin.playlist.PlaylistArt.posterUrl(baseUrl, it) }
                .filter { it.isNotBlank() }
        playlistArtCache[key] = urls
        return urls
    }

    suspend fun listPlaylists(): List<BetterfinPlaylist> =
        withContext(Dispatchers.IO) {
            val items = runCatching {
                jellyfinApi.libraryApi
                    .getItems(
                        jellyfinApi.userId!!,
                        includeItemTypes = listOf(BaseItemKind.PLAYLIST),
                        recursive = true,
                    )
                    .content
                    .items
            }
                .getOrDefault(emptyList())
            items.map { dto ->
                BetterfinPlaylist(
                    id = dto.id,
                    name = dto.name.orEmpty(),
                    seriesIds = getSeriesIds(dto.id),
                )
            }
        }

    suspend fun createPlaylist(name: String): UUID? =
        withContext(Dispatchers.IO) {
            runCatching {
                jellyfinApi.api.playlistApi
                    .createPlaylist(
                        CreatePlaylistDto(
                            name = name,
                            ids = emptyList(),
                            userId = jellyfinApi.userId,
                            mediaType = org.jellyfin.sdk.model.api.MediaType.VIDEO,
                            users = emptyList(),
                            isPublic = false,
                        ),
                    )
                    .content
                    .id
                    .toUUID()
            }
                .getOrNull()
        }

    suspend fun getSeriesIds(playlistId: UUID): List<String> {
        val serverIds = readShowPlaylistIds(playlistId.toString())
        val localIds = localStore.localShowPlaylistIds(playlistId.toString())
        val nativeIds = readNativePlaylistSeriesIds(playlistId)
        return ShowShuffleEngine.mergeSeriesIds(serverIds + localIds, nativeIds)
    }

    suspend fun addSeriesToPlaylist(playlistId: UUID, seriesId: UUID): Boolean {
        val ids = getSeriesIds(playlistId).toMutableList()
        if (ids.none { it.equals(seriesId.toString(), ignoreCase = true) }) {
            ids += seriesId.toString()
        }
        localStore.setLocalShowPlaylistIds(playlistId.toString(), ids)
        playlistArtCache.remove(playlistId.toString().lowercase())
        return writeShowPlaylistIds(playlistId.toString(), ids)
    }

    suspend fun pinPlaylist(playlistId: UUID) {
        val ids = pinnedPlaylistIds().toMutableList()
        if (ids.none { it.equals(playlistId.toString(), ignoreCase = true) }) {
            ids += playlistId.toString()
        }
        localStore.setLocalPinnedPlaylistIds(ids)
        writeIds(
            BetterfinConstants.PINNED_PLAYLISTS_PREFS_ID,
            BetterfinConstants.PINNED_PLAYLISTS_PREF_KEY,
            ids,
        )
    }

    suspend fun unpinPlaylist(playlistId: UUID) {
        val remaining =
            pinnedPlaylistIds().filterNot { it.equals(playlistId.toString(), ignoreCase = true) }
        localStore.setLocalPinnedPlaylistIds(remaining)
        writeIds(
            BetterfinConstants.PINNED_PLAYLISTS_PREFS_ID,
            BetterfinConstants.PINNED_PLAYLISTS_PREF_KEY,
            remaining,
        )
    }

    suspend fun pinnedPlaylistIds(): List<String> {
        val server =
            readIds(
                BetterfinConstants.PINNED_PLAYLISTS_PREFS_ID,
                BetterfinConstants.PINNED_PLAYLISTS_PREF_KEY,
            )
        return ShowShuffleEngine.mergeSeriesIds(server, localStore.localPinnedPlaylistIds())
    }

    suspend fun loadPinnedPlaylistShows(): List<FindroidShow> {
        val shows = mutableListOf<FindroidShow>()
        for (playlistId in pinnedPlaylistIds()) {
            val uuid = runCatching { UUID.fromString(playlistId) }.getOrNull() ?: continue
            for (seriesId in getSeriesIds(uuid)) {
                val show =
                    runCatching { repository.getShow(UUID.fromString(seriesId)) }.getOrNull()
                        ?: continue
                if (shows.none { it.id == show.id }) shows += show
            }
        }
        return shows
    }

    suspend fun buildLibraryShuffleQueue(libraryId: UUID): List<FindroidEpisode> {
        val series =
            repository.getItems(
                parentId = libraryId,
                includeTypes = listOf(BaseItemKind.SERIES),
                recursive = true,
            )
        return buildShuffleQueue(series.map { it.id.toString() })
    }

    suspend fun buildPlaylistShuffleQueue(playlistId: UUID): List<FindroidEpisode> =
        buildShuffleQueue(getSeriesIds(playlistId))

    suspend fun buildShowShuffleQueue(seriesId: UUID): List<FindroidEpisode> =
        buildShuffleQueue(listOf(seriesId.toString()))

    suspend fun buildSeasonShuffleQueue(seriesId: UUID, seasonId: UUID): List<FindroidEpisode> {
        val episodes =
            loadSeriesEpisodes(seriesId).filter {
                it.seasonId == seasonId && it.canPlay && !it.missing && it.parentIndexNumber > 0
            }
        return episodes.shuffled()
    }

    suspend fun buildShowRandomQueue(seriesId: UUID): List<FindroidEpisode> {
        return loadSeriesEpisodes(seriesId)
            .filter { it.canPlay && !it.missing && it.parentIndexNumber > 0 }
            .shuffled()
    }

    suspend fun buildShuffleQueue(seriesIds: List<String>): List<FindroidEpisode> {
        val grouped = linkedMapOf<String, List<FindroidEpisode>>()
        val index = mutableMapOf<String, FindroidEpisode>()
        for (seriesId in seriesIds) {
            val uuid = runCatching { UUID.fromString(seriesId) }.getOrNull() ?: continue
            val episodes = loadSeriesEpisodes(uuid).filter { it.canPlay && !it.missing }
            grouped[seriesId] = episodes
            episodes.forEach { index[it.id.toString().lowercase()] = it }
        }
        val shuffleInput = grouped.mapValues { (_, episodes) ->
            episodes.map { episode ->
                ShuffleEpisode(
                    id = episode.id.toString(),
                    seriesId = episode.seriesId.toString(),
                    seasonNumber = episode.parentIndexNumber,
                    lastPlayedEpochSeconds =
                        localStore.lastShuffledEpochSeconds(episode.id.toString()),
                )
            }
        }
        val queue =
            ShowShuffleEngine.buildFairShowQueue(shuffleInput, System.currentTimeMillis() / 1000L)
        return queue.mapNotNull { index[it.id.lowercase()] }
    }

    data class RecommendationsLoad(
        val items: List<RecommendedFindroidItem>,
        val ok: Boolean,
    )

    suspend fun loadRecommendations(
        resumeIds: Set<String> = emptySet(),
    ): RecommendationsLoad = coroutineScope {
        val pendingWatched = localStore.pendingWatchedIds()
        val seedLoad = runCatching { loadSeeds() }
        val seeds =
            RecommendationEngine.preferFeatureLengthMovieSeeds(seedLoad.getOrDefault(emptyList()))
        val collected = mutableListOf<Pair<FindroidItem, RecommendationCandidate>>()
        val similar =
            seeds.take(3).map { seed ->
                async {
                    val items = runCatching {
                        kotlinx.coroutines.withTimeoutOrNull(20_000L) {
                            withContext(Dispatchers.IO) {
                                jellyfinApi.libraryApi
                                    .getSimilarItems(
                                        itemId = UUID.fromString(seed.id),
                                        userId = jellyfinApi.userId,
                                        limit = 6,
                                    )
                                    .content
                                    .items
                            }
                        } ?: emptyList()
                    }
                        .getOrDefault(emptyList())
                    val reason =
                        RecommendationEngine.reasonForRecommendationType(
                            if (seed.liked) "SimilarToLikedItem" else "SimilarToRecentlyPlayed",
                            seed.name,
                        )
                    val key = RecommendationEngine.seedKey(seed.name, seed.id)
                    items.mapNotNull { dto ->
                        val item =
                            dto.toFindroidItem(repository, database) ?: return@mapNotNull null
                        if (item.played || item.id.toString().lowercase() in pendingWatched) {
                            return@mapNotNull null
                        }
                        item to item.toCandidate(reason, key)
                    }
                }
            }
        collected += similar.awaitAll().flatten()

        if (collected.isEmpty()) {
            collected += loadGenreFallback(seeds, resumeIds, pendingWatched)
        }

        val selected = RecommendationEngine.collectBalanced(collected.map { it.second }, resumeIds)
        val byId = collected.associateBy { it.first.id.toString().lowercase() }
        val recommended = selected.mapNotNull { candidate ->
            val item = byId[candidate.id.lowercase()]?.first ?: return@mapNotNull null
            if (item.played || item.id.toString().lowercase() in pendingWatched) {
                return@mapNotNull null
            }
            RecommendedFindroidItem(item, candidate.reason)
        }
        val pinned =
            applyQualityUpgradePins(recommended).filter {
                !it.item.played && it.item.id.toString().lowercase() !in pendingWatched
            }
        RecommendationsLoad(items = pinned, ok = seedLoad.isSuccess || pinned.isNotEmpty())
    }

    private suspend fun loadGenreFallback(
        seeds: List<RecommendationSeed>,
        resumeIds: Set<String>,
        pendingWatched: Set<String>,
    ): List<Pair<FindroidItem, RecommendationCandidate>> {
        val genres = recentSeedGenres()
        if (genres.isEmpty()) return emptyList()
        val items = runCatching {
            withContext(Dispatchers.IO) {
                jellyfinApi.libraryApi
                    .getItems(
                        jellyfinApi.userId!!,
                        includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                        recursive = true,
                        filters = listOf(ItemFilter.IS_UNPLAYED),
                        genres = genres,
                        fields = listOf(ItemFields.GENRES),
                        limit = 18,
                    )
                    .content
                    .items
            }
        }
            .getOrDefault(emptyList())
        return items.mapNotNull { dto ->
            val item = dto.toFindroidItem(repository, database) ?: return@mapNotNull null
            val id = item.id.toString().lowercase()
            if (item.played || id in pendingWatched || id in resumeIds) return@mapNotNull null
            val seedName = seeds.firstOrNull()?.name ?: genres.first()
            item to
                item.toCandidate(
                    RecommendationEngine.reasonForRecommendationType(
                        "SimilarToRecentlyPlayed",
                        seedName,
                    ),
                    RecommendationEngine.seedKey(seedName, item.id.toString()),
                )
        }
    }

    private suspend fun recentSeedGenres(): List<String> =
        withContext(Dispatchers.IO) {
            val movies = runCatching {
                jellyfinApi.libraryApi
                    .getItems(
                        jellyfinApi.userId!!,
                        includeItemTypes = listOf(BaseItemKind.MOVIE),
                        recursive = true,
                        filters = listOf(ItemFilter.IS_PLAYED),
                        sortBy = listOf(ItemSortBy.DATE_PLAYED),
                        sortOrder = listOf(SortOrder.DESCENDING),
                        fields = listOf(ItemFields.GENRES),
                        limit = 8,
                    )
                    .content
                    .items
            }
                .getOrDefault(emptyList())
            val series = runCatching {
                jellyfinApi.libraryApi
                    .getItems(
                        jellyfinApi.userId!!,
                        includeItemTypes = listOf(BaseItemKind.SERIES),
                        recursive = true,
                        filters = listOf(ItemFilter.IS_PLAYED),
                        sortBy = listOf(ItemSortBy.DATE_PLAYED),
                        sortOrder = listOf(SortOrder.DESCENDING),
                        fields = listOf(ItemFields.GENRES),
                        limit = 8,
                    )
                    .content
                    .items
            }
                .getOrDefault(emptyList())
            (movies + series)
                .flatMap { it.genres.orEmpty() }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .map { it.key }
                .take(3)
        }

    suspend fun applyQualityUpgradePins(
        items: List<RecommendedFindroidItem>,
    ): List<RecommendedFindroidItem> {
        val watchIds = localStore.upgradeWatchIds()
        if (watchIds.isEmpty()) return items
        val upgraded = mutableListOf<RecommendedFindroidItem>()
        for (id in watchIds) {
            val uuid = runCatching { UUID.fromString(id) }.getOrNull() ?: continue
            val movie = runCatching { repository.getMovie(uuid) }.getOrNull() ?: continue
            if (movie.played) {
                localStore.removeUpgradeWatch(id)
                continue
            }
            if (!isLowQualityMovie(movie)) {
                upgraded += RecommendedFindroidItem(movie, "Full quality now available")
            }
        }
        return QualityUpgradePinning.prependUpgraded(items, upgraded) { it.item.id.toString() }
    }

    fun isLowQualityMovie(movie: FindroidMovie): Boolean {
        val signals = mutableListOf<String>()
        movie.sources.forEach { source ->
            signals += source.name
            signals += source.path
            source.mediaStreams.mapNotNull { it.displayTitle }.forEach(signals::add)
        }
        signals += movie.name
        return signals.any(LowQualityDetector::containsLowQualityToken)
    }

    suspend fun loadGenres(): List<String> =
        withContext(Dispatchers.IO) {
            val names = runCatching {
                jellyfinApi.api.genreApi
                    .getGenres(userId = jellyfinApi.userId)
                    .content
                    .items
                    .mapNotNull { it.name }
            }
                .getOrDefault(emptyList())
            GenreFilter.ensureAnimeOption(names.sortedBy { it.lowercase() }, hasAnimeItems = true)
        }

    suspend fun loadItemsByGenre(
        parentId: UUID?,
        includeTypes: List<BaseItemKind>,
        genre: String,
        selectedGenres: Collection<String> = listOf(genre),
    ): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            val queryGenre = if (genre.equals("Anime", true)) null else genre
            val items =
                jellyfinApi.libraryApi
                    .getItems(
                        jellyfinApi.userId!!,
                        parentId = parentId,
                        includeItemTypes = includeTypes,
                        recursive = true,
                        genres = queryGenre?.let { listOf(it) },
                        fields = listOf(ItemFields.GENRES, ItemFields.TAGS),
                        limit = 200,
                    )
                    .content
                    .items
            items
                .filter { dto ->
                    GenreFilter.matchesSelectedGenre(
                        selectedGenre = genre,
                        genres = dto.genres,
                        tags = dto.tags,
                        selectedGenres = selectedGenres,
                    )
                }
                .mapNotNull { it.toFindroidItem(repository, database) }
        }

    private suspend fun loadSeeds(): List<RecommendationSeed> = coroutineScope {
        val movies = async { loadPlayedOrFavorite(BaseItemKind.MOVIE, ItemFilter.IS_PLAYED, 8) }
        val series = async { loadPlayedOrFavorite(BaseItemKind.SERIES, ItemFilter.IS_PLAYED, 8) }
        val favorites = async {
            loadPlayedOrFavorite(BaseItemKind.MOVIE, ItemFilter.IS_FAVORITE, 4) +
                loadPlayedOrFavorite(BaseItemKind.SERIES, ItemFilter.IS_FAVORITE, 4)
        }
        val favoriteItems = favorites.await()
        val favoriteIds = favoriteItems.map { it.id }.toSet()
        val primary =
            (movies.await() + series.await() + favoriteItems).map { item ->
                RecommendationSeed(
                    id = item.id.toString(),
                    name = item.name.orEmpty(),
                    type = item.type?.serialName ?: item.type?.name.orEmpty(),
                    runTimeTicks = item.runTimeTicks ?: 0L,
                    liked = item.id in favoriteIds,
                )
            }
        RecommendationEngine.mergeSeeds(primary, episodeParentSeeds())
    }

    private suspend fun loadPlayedOrFavorite(
        kind: BaseItemKind,
        filter: ItemFilter,
        limit: Int,
    ): List<BaseItemDto> = runCatching {
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItems(
                    jellyfinApi.userId!!,
                    includeItemTypes = listOf(kind),
                    recursive = true,
                    filters = listOf(filter),
                    sortBy = listOf(ItemSortBy.DATE_PLAYED),
                    sortOrder = listOf(SortOrder.DESCENDING),
                    fields = listOf(ItemFields.GENRES),
                    limit = limit,
                )
                .content
                .items
        }
    }
        .getOrDefault(emptyList())

    private suspend fun episodeParentSeeds(): List<RecommendationSeed> {
        val episodes = runCatching {
            withContext(Dispatchers.IO) {
                jellyfinApi.libraryApi
                    .getItems(
                        jellyfinApi.userId!!,
                        includeItemTypes = listOf(BaseItemKind.EPISODE),
                        recursive = true,
                        filters = listOf(ItemFilter.IS_PLAYED),
                        sortBy = listOf(ItemSortBy.DATE_PLAYED),
                        sortOrder = listOf(SortOrder.DESCENDING),
                        fields = listOf(ItemFields.GENRES),
                        limit = 12,
                    )
                    .content
                    .items
            }
        }
            .getOrDefault(emptyList())
        val refs = episodes.mapNotNull { episode ->
            val seriesId = episode.seriesId?.toString() ?: return@mapNotNull null
            PlayedEpisodeSeed(seriesId, episode.seriesName.orEmpty())
        }
        if (refs.isEmpty()) return emptyList()
        val seriesIds =
            refs.mapNotNull { runCatching { UUID.fromString(it.seriesId) }.getOrNull() }.distinct()
        val seriesItems = loadItemsByIds(seriesIds)
        val seriesById = seriesItems.associate { series ->
            series.id.toString().lowercase() to
                SeriesSeedState(
                    id = series.id.toString(),
                    name = series.name,
                    played = series.played,
                    playedPercentage = null,
                    unplayedItemCount = series.unplayedItemCount,
                )
        }
        return RecommendationEngine.seriesSeedsFromPlayedEpisodes(refs, seriesById)
    }

    private fun FindroidItem.toCandidate(reason: String, seedKey: String) =
        RecommendationCandidate(
            id = id.toString(),
            name = name,
            type =
                when (this) {
                    is FindroidShow -> "Series"
                    is FindroidMovie -> "Movie"
                    else -> "Movie"
                },
            year =
                when (this) {
                    is FindroidMovie -> productionYear
                    is FindroidShow -> productionYear
                    else -> null
                },
            played = played,
            playbackPositionTicks = playbackPositionTicks,
            reason = reason,
            seedKey = seedKey,
        )

    private suspend fun loadSeriesEpisodeDtos(seriesId: UUID): List<BaseItemDto> = runCatching {
        withContext(Dispatchers.IO) {
            jellyfinApi.showApi
                .getEpisodes(
                    seriesId = seriesId,
                    userId = jellyfinApi.userId,
                    isMissing = false,
                    limit = BetterfinConstants.MAX_EPISODES_PER_SHOW,
                )
                .content
                .items
                .filter { it.playAccess != PlayAccess.NONE }
        }
    }
        .getOrDefault(emptyList())

    private suspend fun hiddenNextUpSeriesIds(): List<String> =
        readIds(
            BetterfinConstants.HIDDEN_NEXT_UP_PREFS_ID,
            BetterfinConstants.HIDDEN_NEXT_UP_PREF_KEY,
        )

    private suspend fun unhideNextUpSeries(seriesId: UUID) {
        val remaining =
            hiddenNextUpSeriesIds().filterNot { it.equals(seriesId.toString(), ignoreCase = true) }
        writeIds(
            BetterfinConstants.HIDDEN_NEXT_UP_PREFS_ID,
            BetterfinConstants.HIDDEN_NEXT_UP_PREF_KEY,
            remaining,
        )
    }

    private suspend fun readShowPlaylistIds(playlistId: String): List<String> =
        readIds(BetterfinConstants.SHOW_PLAYLISTS_PREFS_ID, playlistId)

    private suspend fun writeShowPlaylistIds(playlistId: String, ids: List<String>): Boolean =
        writeIds(BetterfinConstants.SHOW_PLAYLISTS_PREFS_ID, playlistId, ids)

    private suspend fun readNativePlaylistSeriesIds(playlistId: UUID): List<String> {
        val ids = mutableListOf<String>()
        val items = runCatching {
            withContext(Dispatchers.IO) {
                jellyfinApi.api.playlistApi
                    .getPlaylistItems(playlistId = playlistId, userId = jellyfinApi.userId)
                    .content
                    .items
            }
        }
            .getOrDefault(emptyList())
        for (item in items) {
            ShowShuffleEngine.seriesIdFromPlaylistItem(
                    type = item.type?.serialName ?: item.type?.name,
                    id = item.id.toString(),
                    seriesId = item.seriesId?.toString(),
                )
                ?.let(ids::add)
        }
        return ShowShuffleEngine.uniqueIds(ids)
    }

    private suspend fun readIds(prefsId: String, prefKey: String): List<String> {
        val prefs = loadDisplayPreferences(prefsId) ?: return emptyList()
        return ShowShuffleEngine.parseIdList(prefs.customPrefs[prefKey])
    }

    private suspend fun writeIds(prefsId: String, prefKey: String, ids: List<String>): Boolean {
        val prefs = loadDisplayPreferences(prefsId) ?: emptyPreferences()
        val custom = prefs.customPrefs.toMutableMap()
        custom[prefKey] = ShowShuffleEngine.encodeIdList(ids)
        return saveDisplayPreferences(prefsId, prefs.copy(customPrefs = custom))
    }

    private suspend fun loadDisplayPreferences(prefsId: String): DisplayPreferencesDto? =
        try {
            withContext(Dispatchers.IO) {
                jellyfinApi.api.displayPreferenceApi
                    .getDisplayPreferences(
                        displayPreferencesId = prefsId,
                        userId = jellyfinApi.userId,
                        client = BetterfinConstants.DISPLAY_PREFERENCES_CLIENT,
                    )
                    .content
            }
        } catch (error: Exception) {
            Timber.w(error, "Unable to read Betterfin display preferences $prefsId")
            null
        }

    private suspend fun saveDisplayPreferences(
        prefsId: String,
        prefs: DisplayPreferencesDto,
    ): Boolean =
        try {
            withContext(Dispatchers.IO) {
                jellyfinApi.api.displayPreferenceApi.updateDisplayPreferences(
                    displayPreferencesId = prefsId,
                    data = prefs,
                    userId = jellyfinApi.userId,
                    client = BetterfinConstants.DISPLAY_PREFERENCES_CLIENT,
                )
            }
            true
        } catch (error: Exception) {
            Timber.e(error, "Unable to save Betterfin display preferences $prefsId")
            false
        }

    private fun emptyPreferences() =
        DisplayPreferencesDto(
            primaryImageHeight = 0,
            primaryImageWidth = 0,
            customPrefs = emptyMap(),
            rememberIndexing = false,
            scrollDirection = ScrollDirection.HORIZONTAL,
            rememberSorting = false,
            showBackdrop = false,
            showSidebar = false,
            sortOrder = SortOrder.ASCENDING,
        )

    private fun FindroidEpisode.toWatchEpisode() =
        WatchEpisode(
            id = id.toString(),
            seasonNumber = parentIndexNumber,
            episodeNumber = indexNumber,
            played = played,
            playbackPositionTicks = playbackPositionTicks,
        )
}
