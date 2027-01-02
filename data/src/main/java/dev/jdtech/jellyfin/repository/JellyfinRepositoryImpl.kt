package dev.jdtech.jellyfin.repository

import android.content.Context
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.betterfin.quality.SessionBitrateStore
import dev.jdtech.jellyfin.betterfin.shuffle.ShowShuffleSession
import dev.jdtech.jellyfin.betterfin.shuffle.ShowShuffleStopState
import dev.jdtech.jellyfin.betterfin.shuffle.ShowShuffleWatchFilter
import dev.jdtech.jellyfin.betterfin.shuffle.ShowShuffleWatchStore
import dev.jdtech.jellyfin.betterfin.shuffle.ShuffleWatchSnapshot
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.FindroidCollection
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidPerson
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidSegment
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.FindroidSource
import dev.jdtech.jellyfin.models.SortBy
import dev.jdtech.jellyfin.models.SortOrder
import dev.jdtech.jellyfin.models.toFindroidCollection
import dev.jdtech.jellyfin.models.toFindroidEpisode
import dev.jdtech.jellyfin.models.toFindroidItem
import dev.jdtech.jellyfin.models.toFindroidMovie
import dev.jdtech.jellyfin.models.toFindroidPerson
import dev.jdtech.jellyfin.models.toFindroidSeason
import dev.jdtech.jellyfin.models.toFindroidSegment
import dev.jdtech.jellyfin.models.toFindroidShow
import dev.jdtech.jellyfin.models.toFindroidSource
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.DeviceOptionsDto
import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.GeneralCommandType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackInfoDto
import org.jellyfin.sdk.model.api.PlaybackOrder
import org.jellyfin.sdk.model.api.PlaybackProgressInfo
import org.jellyfin.sdk.model.api.PlaybackStartInfo
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import org.jellyfin.sdk.model.api.PublicSystemInfo
import org.jellyfin.sdk.model.api.RepeatMode
import org.jellyfin.sdk.model.api.SortOrder as ItemSortOrder
import org.jellyfin.sdk.model.api.SubtitleDeliveryMethod
import org.jellyfin.sdk.model.api.SubtitleProfile
import org.jellyfin.sdk.model.api.UpdateUserItemDataDto
import org.jellyfin.sdk.model.api.UserConfiguration
import timber.log.Timber

class JellyfinRepositoryImpl(
    private val context: Context,
    private val jellyfinApi: JellyfinApi,
    private val database: ServerDatabaseDao,
    private val appPreferences: AppPreferences,
) : JellyfinRepository {
    private val shuffleWatchStore = ShowShuffleWatchStore(context)

    override suspend fun getPublicSystemInfo(): PublicSystemInfo =
        withContext(Dispatchers.IO) { jellyfinApi.systemApi.getPublicSystemInfo().content }

    override suspend fun getUserViews(): List<BaseItemDto> =
        withContext(Dispatchers.IO) {
            jellyfinApi.userViewApi.getUserViews(jellyfinApi.userId!!).content.items
        }

    override suspend fun getEpisode(itemId: UUID): FindroidEpisode =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(itemId, jellyfinApi.userId!!)
                .content
                .toFindroidEpisode(this@JellyfinRepositoryImpl, database)!!
        }

    override suspend fun getMovie(itemId: UUID): FindroidMovie =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(itemId, jellyfinApi.userId!!)
                .content
                .toFindroidMovie(this@JellyfinRepositoryImpl, database)
        }

    override suspend fun getShow(itemId: UUID): FindroidShow =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(itemId, jellyfinApi.userId!!)
                .content
                .toFindroidShow(this@JellyfinRepositoryImpl)
        }

    override suspend fun getSeason(itemId: UUID): FindroidSeason =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(itemId, jellyfinApi.userId!!)
                .content
                .toFindroidSeason(this@JellyfinRepositoryImpl)
        }

    override suspend fun getLibraries(): List<FindroidCollection> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi.getItems(jellyfinApi.userId!!).content.items.mapNotNull {
                it.toFindroidCollection(this@JellyfinRepositoryImpl)
            }
        }

    override suspend fun getItem(itemId: UUID): FindroidItem? =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(itemId = itemId, userId = jellyfinApi.userId!!)
                .content
                .toFindroidItem(this@JellyfinRepositoryImpl)
        }

    override suspend fun getItems(
        parentId: UUID?,
        includeTypes: List<BaseItemKind>?,
        recursive: Boolean,
        sortBy: SortBy,
        sortOrder: SortOrder,
        startIndex: Int?,
        limit: Int?,
    ): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItems(
                    jellyfinApi.userId!!,
                    parentId = parentId,
                    includeItemTypes = includeTypes,
                    recursive = recursive,
                    sortBy = listOf(ItemSortBy.fromName(sortBy.sortString)),
                    sortOrder = listOf(ItemSortOrder.fromName(sortOrder.sortString)),
                    startIndex = startIndex,
                    limit = limit,
                )
                .content
                .items
                .mapNotNull { it.toFindroidItem(this@JellyfinRepositoryImpl, database) }
        }

    override suspend fun getItemsPaging(
        parentId: UUID?,
        includeTypes: List<BaseItemKind>?,
        recursive: Boolean,
        sortBy: SortBy,
        sortOrder: SortOrder,
    ): Flow<PagingData<FindroidItem>> {
        return Pager(
                config = PagingConfig(pageSize = 10, enablePlaceholders = false),
                pagingSourceFactory = {
                    ItemsPagingSource(this, parentId, includeTypes, recursive, sortBy, sortOrder)
                },
            )
            .flow
    }

    override suspend fun getPerson(personId: UUID): FindroidPerson =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(personId, jellyfinApi.userId!!)
                .content
                .toFindroidPerson(this@JellyfinRepositoryImpl)
        }

    override suspend fun getPersonItems(
        personIds: List<UUID>,
        includeTypes: List<BaseItemKind>?,
        recursive: Boolean,
    ): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItems(
                    jellyfinApi.userId!!,
                    personIds = personIds,
                    includeItemTypes = includeTypes,
                    recursive = recursive,
                )
                .content
                .items
                .mapNotNull { it.toFindroidItem(this@JellyfinRepositoryImpl, database) }
        }

    override suspend fun getFavoriteItems(): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItems(
                    jellyfinApi.userId!!,
                    filters = listOf(ItemFilter.IS_FAVORITE),
                    includeItemTypes =
                        listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.EPISODE),
                    recursive = true,
                )
                .content
                .items
                .mapNotNull { it.toFindroidItem(this@JellyfinRepositoryImpl, database) }
        }

    override suspend fun getSearchItems(query: String): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItems(
                    jellyfinApi.userId!!,
                    searchTerm = query,
                    includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                    recursive = true,
                )
                .content
                .items
                .mapNotNull { it.toFindroidItem(this@JellyfinRepositoryImpl, database) }
        }

    override suspend fun getSuggestions(): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.suggestionApi
                .getSuggestions(
                    jellyfinApi.userId!!,
                    limit = 6,
                    type = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                )
                .content
                .items
                .mapNotNull { it.toFindroidItem(this@JellyfinRepositoryImpl, database) }
        }

    override suspend fun getResumeItems(): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            kotlinx.coroutines.withTimeout(15_000) {
                jellyfinApi.libraryApi
                    .getResumeItems(
                        jellyfinApi.userId!!,
                        limit = 12,
                        includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE),
                    )
                    .content
                    .items
                    .mapNotNull { it.toFindroidItem(this@JellyfinRepositoryImpl, database) }
            }
        }

    override suspend fun getLatestMedia(parentId: UUID): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getLatestMedia(
                    jellyfinApi.userId!!,
                    parentId = parentId,
                    limit = 16,
                    enableUserData = true,
                )
                .content
                .mapNotNull { it.toFindroidItem(this@JellyfinRepositoryImpl, database) }
        }

    override suspend fun getSeasons(seriesId: UUID, offline: Boolean): List<FindroidSeason> =
        withContext(Dispatchers.IO) {
            if (!offline) {
                jellyfinApi.showApi.getSeasons(seriesId, jellyfinApi.userId!!).content.items.map {
                    it.toFindroidSeason(this@JellyfinRepositoryImpl)
                }
            } else {
                database.getSeasonsByShowId(seriesId).map {
                    it.toFindroidSeason(database, jellyfinApi.userId!!)
                }
            }
        }

    override suspend fun getNextUp(seriesId: UUID?): List<FindroidEpisode> =
        withContext(Dispatchers.IO) {
            kotlinx.coroutines.withTimeout(15_000) {
                jellyfinApi.showApi
                    .getNextUp(
                        jellyfinApi.userId!!,
                        limit = 24,
                        seriesId = seriesId,
                        enableResumable = false,
                    )
                    .content
                    .items
                    .mapNotNull { it.toFindroidEpisode(this@JellyfinRepositoryImpl) }
            }
        }

    override suspend fun getEpisodes(
        seriesId: UUID,
        seasonId: UUID,
        fields: List<ItemFields>?,
        startItemId: UUID?,
        limit: Int?,
        offline: Boolean,
    ): List<FindroidEpisode> =
        withContext(Dispatchers.IO) {
            if (!offline) {
                jellyfinApi.showApi
                    .getEpisodes(
                        seriesId,
                        jellyfinApi.userId!!,
                        seasonId = seasonId,
                        fields = fields,
                        startItemId = startItemId,
                        limit = limit,
                        enableUserData = true,
                    )
                    .content
                    .items
                    .mapNotNull { it.toFindroidEpisode(this@JellyfinRepositoryImpl, database) }
            } else {
                database.getEpisodesBySeasonId(seasonId).map {
                    it.toFindroidEpisode(database, jellyfinApi.userId!!)
                }
            }
        }

    override suspend fun getMediaSources(itemId: UUID, includePath: Boolean): List<FindroidSource> =
        withContext(Dispatchers.IO) {
            val sources = mutableListOf<FindroidSource>()
            val sessionCap = SessionBitrateStore.sessionMaxBitrateBps
            val streamingBitrate = SessionBitrateStore.apply(sessionCap ?: 1_000_000_000)
            sources.addAll(
                jellyfinApi.mediaInfoApi
                    .getPostedPlaybackInfo(
                        itemId,
                        PlaybackInfoDto(
                            userId = jellyfinApi.userId!!,
                            deviceProfile =
                                DeviceProfile(
                                    name = "Direct play all",
                                    maxStaticBitrate = streamingBitrate,
                                    maxStreamingBitrate = streamingBitrate,
                                    codecProfiles = emptyList(),
                                    containerProfiles = emptyList(),
                                    directPlayProfiles =
                                        listOf(
                                            org.jellyfin.sdk.model.api.DirectPlayProfile(
                                                container = "mp4,m4v,mov,mkv,webm,avi,ts,mpegts",
                                                type =
                                                    org.jellyfin.sdk.model.api.DlnaProfileType
                                                        .VIDEO,
                                                videoCodec = "h264,hevc,vp8,vp9,av1",
                                                audioCodec = "aac,mp3,ac3,eac3,opus,flac,vorbis",
                                            ),
                                        ),
                                    transcodingProfiles =
                                        listOf(
                                            org.jellyfin.sdk.model.api.TranscodingProfile(
                                                container = "ts",
                                                type =
                                                    org.jellyfin.sdk.model.api.DlnaProfileType
                                                        .VIDEO,
                                                videoCodec = "h264",
                                                audioCodec = "aac",
                                                protocol =
                                                    org.jellyfin.sdk.model.api.MediaStreamProtocol
                                                        .HLS,
                                                estimateContentLength = false,
                                                enableMpegtsM2TsMode = false,
                                                transcodeSeekInfo =
                                                    org.jellyfin.sdk.model.api.TranscodeSeekInfo
                                                        .AUTO,
                                                copyTimestamps = false,
                                                context =
                                                    org.jellyfin.sdk.model.api.EncodingContext
                                                        .STREAMING,
                                                enableSubtitlesInManifest = false,
                                                maxAudioChannels = null,
                                                minSegments = 0,
                                                segmentLength = 0,
                                                breakOnNonKeyFrames = null,
                                                conditions = emptyList(),
                                                enableAudioVbrEncoding = true,
                                            ),
                                        ),
                                    subtitleProfiles =
                                        listOf(
                                            SubtitleProfile("srt", SubtitleDeliveryMethod.EXTERNAL),
                                            SubtitleProfile("ass", SubtitleDeliveryMethod.EXTERNAL),
                                        ),
                                ),
                            maxStreamingBitrate = streamingBitrate,
                        ),
                    )
                    .content
                    .mediaSources
                    .map { it.toFindroidSource(this@JellyfinRepositoryImpl, itemId, includePath) },
            )
            sources.addAll(database.getSources(itemId).map { it.toFindroidSource(database) })
            sources
        }

    override suspend fun getDownloadUrl(
        itemId: UUID,
        mediaSourceId: String,
        quality: dev.jdtech.jellyfin.betterfin.download.DownloadQuality,
    ): String =
        withContext(Dispatchers.IO) {
            try {
                val raw =
                    if (!quality.transcodes) {
                        jellyfinApi.libraryApi.getDownloadUrl(itemId)
                    } else {
                        jellyfinApi.videoApi.getVideoStreamByContainerUrl(
                            itemId = itemId,
                            container = "mp4",
                            static = false,
                            mediaSourceId = mediaSourceId,
                            videoCodec = "h264",
                            audioCodec = "aac",
                            videoBitRate = quality.maxBitrate,
                            maxWidth = quality.maxWidth,
                            maxHeight = quality.maxHeight,
                        )
                    }
                authenticateUrl(raw)
            } catch (e: Exception) {
                Timber.e(e)
                getStreamUrl(itemId, mediaSourceId)
            }
        }

    override suspend fun getStreamUrl(itemId: UUID, mediaSourceId: String): String =
        withContext(Dispatchers.IO) {
            try {
                val sessionCap = SessionBitrateStore.sessionMaxBitrateBps
                if (sessionCap != null) {
                    jellyfinApi.videoApi.getVideoStreamUrl(
                        itemId = itemId,
                        static = false,
                        mediaSourceId = mediaSourceId,
                        videoCodec = "h264",
                        audioCodec = "aac",
                    )
                } else {
                    jellyfinApi.videoApi.getVideoStreamUrl(
                        itemId,
                        static = true,
                        mediaSourceId = mediaSourceId,
                    )
                }
            } catch (e: Exception) {
                Timber.e(e)
                ""
            }
        }

    override suspend fun resolvePlaybackStream(
        itemId: UUID,
        mediaSourceId: String,
        startPositionMs: Long,
        forceServerStream: Boolean,
    ): dev.jdtech.jellyfin.betterfin.playback.ResolvedPlaybackStream =
        withContext(Dispatchers.IO) {
            val savedMs = startPositionMs.coerceAtLeast(0L)
            val initial =
                postedPlaybackInfo(
                    itemId,
                    mediaSourceId,
                    startTimeTicks =
                        dev.jdtech.jellyfin.betterfin.playback.ResumeStart.msToTicks(savedMs),
                    enableDirectPlay = !forceServerStream,
                )
            val initialSource =
                initial.mediaSources.firstOrNull { it.id == mediaSourceId }
                    ?: initial.mediaSources.firstOrNull()
            val container = initialSource?.container.orEmpty()
            val serverStart =
                dev.jdtech.jellyfin.betterfin.playback.ResumeStart.shouldServerStart(
                    supportsDirectPlay = initialSource?.supportsDirectPlay == true,
                    container = container,
                    positionMs = savedMs,
                    forceServerStream = forceServerStream,
                )
            val requestStartMs =
                dev.jdtech.jellyfin.betterfin.playback.ResumeStart.requestStartMs(
                    savedMs,
                    directPlay = !serverStart,
                )
            val info =
                if (serverStart && requestStartMs != savedMs) {
                    postedPlaybackInfo(
                        itemId,
                        mediaSourceId,
                        startTimeTicks =
                            dev.jdtech.jellyfin.betterfin.playback.ResumeStart.msToTicks(
                                requestStartMs,
                            ),
                        enableDirectPlay = false,
                    )
                } else if (serverStart) {
                    postedPlaybackInfo(
                        itemId,
                        mediaSourceId,
                        startTimeTicks =
                            dev.jdtech.jellyfin.betterfin.playback.ResumeStart.msToTicks(savedMs),
                        enableDirectPlay = false,
                    )
                } else {
                    initial
                }
            val source =
                info.mediaSources.firstOrNull { it.id == mediaSourceId }
                    ?: info.mediaSources.firstOrNull()
            val playSessionId = info.playSessionId.orEmpty()
            val durationMs =
                dev.jdtech.jellyfin.betterfin.playback.ResumeStart.ticksToMs(
                    source?.runTimeTicks ?: 0L,
                )
            val directPlay = !serverStart && source?.supportsDirectPlay == true
            val rawUrl =
                if (directPlay) {
                    jellyfinApi.videoApi.getVideoStreamUrl(
                        itemId = itemId,
                        static = true,
                        mediaSourceId = source?.id ?: mediaSourceId,
                        container = source?.container,
                        tag = source?.eTag,
                    )
                } else {
                    val transcodingUrl = source?.transcodingUrl
                    if (!transcodingUrl.isNullOrBlank()) {
                        jellyfinApi.api.createUrl(transcodingUrl, ignorePathParameters = true)
                    } else {
                        jellyfinApi.videoApi.getVideoStreamUrl(
                            itemId = itemId,
                            static = false,
                            mediaSourceId = source?.id ?: mediaSourceId,
                            videoCodec = "h264",
                            audioCodec = "aac",
                            playSessionId = playSessionId.ifBlank { null },
                        )
                    }
                }
            val url =
                dev.jdtech.jellyfin.betterfin.playback.StreamStart.playerUrl(rawUrl, playSessionId)
            dev.jdtech.jellyfin.betterfin.playback.ResolvedPlaybackStream(
                url = url,
                directPlay = directPlay,
                requestStartMs = if (directPlay) savedMs else requestStartMs,
                playSessionId = playSessionId,
                durationMs = durationMs,
                container = source?.container ?: container,
                mediaSourceId = source?.id ?: mediaSourceId,
            )
        }

    private suspend fun postedPlaybackInfo(
        itemId: UUID,
        mediaSourceId: String,
        startTimeTicks: Long,
        enableDirectPlay: Boolean,
    ) =
        jellyfinApi.mediaInfoApi
            .getPostedPlaybackInfo(
                itemId,
                PlaybackInfoDto(
                    userId = jellyfinApi.userId!!,
                    mediaSourceId = mediaSourceId,
                    startTimeTicks = startTimeTicks,
                    enableDirectPlay = enableDirectPlay,
                    enableDirectStream = !enableDirectPlay,
                    enableTranscoding = true,
                    allowVideoStreamCopy = true,
                    allowAudioStreamCopy = true,
                    deviceProfile = playbackDeviceProfile(),
                    maxStreamingBitrate =
                        SessionBitrateStore.apply(
                            SessionBitrateStore.sessionMaxBitrateBps ?: 1_000_000_000,
                        ),
                ),
            )
            .content

    private fun playbackDeviceProfile(): DeviceProfile {
        val streamingBitrate =
            SessionBitrateStore.apply(SessionBitrateStore.sessionMaxBitrateBps ?: 1_000_000_000)
        return DeviceProfile(
            name = "Betterfin",
            maxStaticBitrate = streamingBitrate,
            maxStreamingBitrate = streamingBitrate,
            codecProfiles = emptyList(),
            containerProfiles = emptyList(),
            directPlayProfiles =
                listOf(
                    org.jellyfin.sdk.model.api.DirectPlayProfile(
                        container = "mp4,m4v,mov,mkv,webm,avi,ts,mpegts",
                        type = org.jellyfin.sdk.model.api.DlnaProfileType.VIDEO,
                        videoCodec = "h264,hevc,vp8,vp9,av1",
                        audioCodec = "aac,mp3,ac3,eac3,opus,flac,vorbis",
                    ),
                ),
            transcodingProfiles =
                listOf(
                    org.jellyfin.sdk.model.api.TranscodingProfile(
                        container = "ts",
                        type = org.jellyfin.sdk.model.api.DlnaProfileType.VIDEO,
                        videoCodec = "h264",
                        audioCodec = "aac",
                        protocol = org.jellyfin.sdk.model.api.MediaStreamProtocol.HLS,
                        estimateContentLength = false,
                        enableMpegtsM2TsMode = false,
                        transcodeSeekInfo = org.jellyfin.sdk.model.api.TranscodeSeekInfo.AUTO,
                        copyTimestamps = false,
                        context = org.jellyfin.sdk.model.api.EncodingContext.STREAMING,
                        enableSubtitlesInManifest = false,
                        maxAudioChannels = null,
                        minSegments = 0,
                        segmentLength = 0,
                        breakOnNonKeyFrames = null,
                        conditions = emptyList(),
                        enableAudioVbrEncoding = true,
                    ),
                ),
            subtitleProfiles =
                listOf(
                    SubtitleProfile("srt", SubtitleDeliveryMethod.EXTERNAL),
                    SubtitleProfile("ass", SubtitleDeliveryMethod.EXTERNAL),
                ),
        )
    }

    override suspend fun getSegments(itemId: UUID): List<FindroidSegment> =
        withContext(Dispatchers.IO) {
            val databaseSegments = database.getSegments(itemId).map { it.toFindroidSegment() }

            if (databaseSegments.isNotEmpty()) {
                return@withContext databaseSegments
            }

            try {
                val apiSegments =
                    jellyfinApi.mediaSegmentApi.getItemSegments(itemId).content.items.map {
                        it.toFindroidSegment()
                    }

                return@withContext apiSegments
            } catch (e: Exception) {
                Timber.e(e)
                return@withContext emptyList()
            }
        }

    override suspend fun getTrickplayData(itemId: UUID, width: Int, index: Int): ByteArray? =
        withContext(Dispatchers.IO) {
            try {
                try {
                    val sources = File(context.filesDir, "trickplay/$itemId").listFiles()
                    if (sources != null) {
                        return@withContext File(sources.first(), index.toString()).readBytes()
                    }
                } catch (_: Exception) {}

                return@withContext jellyfinApi.trickPlayApi
                    .getTrickplayTileImage(itemId, width, index)
                    .content
            } catch (_: Exception) {
                return@withContext null
            }
        }

    override suspend fun postCapabilities() {
        Timber.d("Sending capabilities")
        withContext(Dispatchers.IO) {
            jellyfinApi.sessionApi.postCapabilities(
                playableMediaTypes = listOf(MediaType.VIDEO),
                supportedCommands =
                    listOf(
                        GeneralCommandType.VOLUME_UP,
                        GeneralCommandType.VOLUME_DOWN,
                        GeneralCommandType.TOGGLE_MUTE,
                        GeneralCommandType.SET_AUDIO_STREAM_INDEX,
                        GeneralCommandType.SET_SUBTITLE_STREAM_INDEX,
                        GeneralCommandType.MUTE,
                        GeneralCommandType.UNMUTE,
                        GeneralCommandType.SET_VOLUME,
                        GeneralCommandType.DISPLAY_MESSAGE,
                        GeneralCommandType.PLAY,
                        GeneralCommandType.PLAY_STATE,
                        GeneralCommandType.PLAY_NEXT,
                        GeneralCommandType.PLAY_MEDIA_SOURCE,
                    ),
                supportsMediaControl = true,
            )
        }
    }

    override suspend fun postPlaybackStart(itemId: UUID) {
        if (ShowShuffleSession.isActive()) {
            Timber.d("Skipping playback start report during Show-Shuffle")
            ShowShuffleSession.markStarted(itemId)
            rememberShuffleSnapshot(itemId)
            return
        }
        Timber.d("Sending start $itemId")
        withContext(Dispatchers.IO) {
            jellyfinApi.sessionApi.reportPlaybackStart(
                PlaybackStartInfo(
                    itemId = itemId,
                    canSeek = true,
                    isPaused = false,
                    isMuted = false,
                    playMethod = PlayMethod.DIRECT_PLAY,
                    repeatMode = RepeatMode.REPEAT_NONE,
                    playbackOrder = PlaybackOrder.DEFAULT,
                ),
            )
        }
    }

    override suspend fun postPlaybackStop(
        itemId: UUID,
        positionTicks: Long,
        playedPercentage: Int,
    ) {
        if (shuffleWatchStore.shuffleStopped(itemId.toString())) {
            return
        }
        if (ShowShuffleSession.isActive()) {
            if (!ShowShuffleSession.hasStarted(itemId)) {
                Timber.d("Ignoring Show-Shuffle stop for an episode that never started")
                return
            }
            Timber.d("Applying Show-Shuffle stop state")
            applyShuffleStop(
                itemId,
                positionTicks,
                playedPercentage,
                ShowShuffleSession.shuffleKey,
            )
            return
        }
        Timber.d("Sending stop $itemId")
        withContext(Dispatchers.IO) {
            when {
                playedPercentage < 10 -> {
                    database.setPlaybackPositionTicks(itemId, jellyfinApi.userId!!, 0)
                    database.setPlayed(jellyfinApi.userId!!, itemId, false)
                }
                playedPercentage > 90 -> {
                    database.setPlaybackPositionTicks(itemId, jellyfinApi.userId!!, 0)
                    database.setPlayed(jellyfinApi.userId!!, itemId, true)
                }
                else -> {
                    database.setPlaybackPositionTicks(itemId, jellyfinApi.userId!!, positionTicks)
                    database.setPlayed(jellyfinApi.userId!!, itemId, false)
                }
            }
            try {
                jellyfinApi.sessionApi.reportPlaybackStopped(
                    PlaybackStopInfo(
                        itemId = itemId,
                        positionTicks = positionTicks,
                        failed = false,
                    ),
                )
            } catch (_: Exception) {
                database.setUserDataToBeSynced(jellyfinApi.userId!!, itemId, true)
            }
        }
    }

    override suspend fun postPlaybackProgress(
        itemId: UUID,
        positionTicks: Long,
        isPaused: Boolean,
    ) {
        if (ShowShuffleSession.isActive()) {
            shuffleWatchStore.saveResumePoint(
                shuffleKey = ShowShuffleSession.shuffleKey,
                episodeId = itemId.toString(),
                positionTicks = positionTicks,
                runtimeTicks = 0L,
            )
            return
        }
        if (shuffleWatchStore.shuffleStopped(itemId.toString())) {
            return
        }
        Timber.d("Posting progress of $itemId, position: $positionTicks")
        withContext(Dispatchers.IO) {
            database.setPlaybackPositionTicks(itemId, jellyfinApi.userId!!, positionTicks)
            try {
                jellyfinApi.sessionApi.reportPlaybackProgress(
                    PlaybackProgressInfo(
                        itemId = itemId,
                        canSeek = true,
                        isPaused = isPaused,
                        isMuted = false,
                        playMethod = PlayMethod.DIRECT_PLAY,
                        repeatMode = RepeatMode.REPEAT_NONE,
                        playbackOrder = PlaybackOrder.DEFAULT,
                        positionTicks = positionTicks,
                    ),
                )
            } catch (_: Exception) {
                database.setUserDataToBeSynced(jellyfinApi.userId!!, itemId, true)
            }
        }
    }

    override suspend fun markAsFavorite(itemId: UUID) {
        withContext(Dispatchers.IO) {
            database.setFavorite(jellyfinApi.userId!!, itemId, true)
            try {
                jellyfinApi.userDataApi.markFavoriteItem(itemId)
            } catch (_: Exception) {
                database.setUserDataToBeSynced(jellyfinApi.userId!!, itemId, true)
            }
        }
    }

    override suspend fun unmarkAsFavorite(itemId: UUID) {
        withContext(Dispatchers.IO) {
            database.setFavorite(jellyfinApi.userId!!, itemId, false)
            try {
                jellyfinApi.userDataApi.unmarkFavoriteItem(itemId)
            } catch (_: Exception) {
                database.setUserDataToBeSynced(jellyfinApi.userId!!, itemId, true)
            }
        }
    }

    override suspend fun markAsPlayed(itemId: UUID): Boolean =
        withContext(Dispatchers.IO) {
            database.setPlayed(jellyfinApi.userId!!, itemId, true)
            try {
                jellyfinApi.userDataApi.markPlayedItem(itemId)
                true
            } catch (_: Exception) {
                database.setUserDataToBeSynced(jellyfinApi.userId!!, itemId, true)
                false
            }
        }

    override suspend fun markAsUnplayed(itemId: UUID): Boolean =
        withContext(Dispatchers.IO) {
            database.setPlayed(jellyfinApi.userId!!, itemId, false)
            try {
                jellyfinApi.userDataApi.markUnplayedItem(itemId)
                true
            } catch (_: Exception) {
                database.setUserDataToBeSynced(jellyfinApi.userId!!, itemId, true)
                false
            }
        }

    private suspend fun rememberShuffleSnapshot(itemId: UUID) {
        if (shuffleWatchStore.shuffleStopped(itemId.toString())) return
        val dto =
            runCatching {
                withContext(Dispatchers.IO) {
                    jellyfinApi.libraryApi.getItem(itemId, jellyfinApi.userId!!).content
                }
            }
                .getOrNull() ?: return
        val userData = dto.userData
        shuffleWatchStore.saveWatchSnapshot(
            episodeId = itemId.toString(),
            played = userData?.played == true,
            playCount = userData?.playCount ?: 0,
            lastPlayedDate = userData?.lastPlayedDate,
            playbackPositionTicks = userData?.playbackPositionTicks ?: 0L,
        )
        shuffleWatchStore.recordStarted(itemId.toString(), dto.seriesId?.toString())
    }

    private suspend fun applyShuffleStop(
        itemId: UUID,
        positionTicks: Long,
        playedPercentage: Int,
        shuffleKey: String,
    ) {
        shuffleWatchStore.markShuffleStopped(itemId.toString())
        val snapshot = shuffleWatchStore.watchSnapshot(itemId.toString())
        val runtimeGuess =
            if (playedPercentage > 0) (positionTicks * 100L) / playedPercentage else 0L
        val finished =
            playedPercentage >= 90 || ShowShuffleWatchFilter.finished(positionTicks, runtimeGuess)
        if (finished) {
            shuffleWatchStore.clearResumePoint(shuffleKey)
        } else {
            shuffleWatchStore.saveResumePoint(
                shuffleKey = shuffleKey,
                episodeId = itemId.toString(),
                positionTicks = positionTicks,
                runtimeTicks = runtimeGuess,
            )
        }
        withContext(Dispatchers.IO) {
            if (finished) {
                runCatching { jellyfinApi.userDataApi.markPlayedItem(itemId) }
                runCatching {
                    jellyfinApi.userDataApi.updateItemUserData(
                        itemId = itemId,
                        userId = jellyfinApi.userId,
                        data = UpdateUserItemDataDto(playbackPositionTicks = 0, played = true),
                    )
                }
                database.setPlayed(jellyfinApi.userId!!, itemId, true)
                database.setPlaybackPositionTicks(itemId, jellyfinApi.userId!!, 0)
            } else {
                val before =
                    snapshot
                        ?: ShuffleWatchSnapshot(
                            played = false,
                            playCount = 0,
                            lastPlayedDate = null,
                            playbackPositionTicks = 0L,
                        )
                val preserved = ShowShuffleStopState.afterStop(before, finished = false)
                runCatching {
                    jellyfinApi.userDataApi.updateItemUserData(
                        itemId = itemId,
                        userId = jellyfinApi.userId,
                        data =
                            UpdateUserItemDataDto(
                                playbackPositionTicks = preserved.playbackPositionTicks,
                                played = preserved.played,
                                playCount = preserved.playCount,
                                lastPlayedDate = preserved.lastPlayedDate,
                            ),
                    )
                }
                database.setPlayed(jellyfinApi.userId!!, itemId, preserved.played)
                database.setPlaybackPositionTicks(
                    itemId,
                    jellyfinApi.userId!!,
                    preserved.playbackPositionTicks,
                )
            }
        }
    }

    override fun getBaseUrl() = jellyfinApi.api.baseUrl.orEmpty()

    override suspend fun updateDeviceName(name: String) {
        withContext(Dispatchers.IO) {
            jellyfinApi.jellyfin.deviceInfo?.id?.let { id ->
                jellyfinApi.deviceApi.updateDeviceOptions(
                    id,
                    DeviceOptionsDto(0, customName = name),
                )
            }
        }
    }

    override suspend fun getUserConfiguration(): UserConfiguration =
        withContext(Dispatchers.IO) { jellyfinApi.userApi.getCurrentUser().content.configuration!! }

    override suspend fun getDownloads(): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            val items = mutableListOf<FindroidItem>()
            items.addAll(
                database
                    .getMoviesByServerId(appPreferences.getValue(appPreferences.currentServer)!!)
                    .map { it.toFindroidMovie(database, jellyfinApi.userId!!) },
            )
            items.addAll(
                database
                    .getShowsByServerId(appPreferences.getValue(appPreferences.currentServer)!!)
                    .map { it.toFindroidShow(database, jellyfinApi.userId!!) },
            )
            items
        }

    override fun getUserId(): UUID {
        return jellyfinApi.userId!!
    }

    override fun getAccessToken(): String? = jellyfinApi.api.accessToken

    override suspend fun clearRejectedSession() {
        val serverId = appPreferences.getValue(appPreferences.currentServer) ?: return
        val current = database.getServerCurrentUser(serverId)
        database.clearServerCurrentUser(serverId)
        if (current != null) database.clearUserAccessToken(current.id)
        jellyfinApi.apply {
            api.update(accessToken = null)
            userId = null
        }
    }

    private fun authenticateUrl(url: String): String {
        val token = jellyfinApi.api.accessToken ?: return url
        if (url.contains("api_key=")) return url
        val separator = if (url.contains("?")) "&" else "?"
        return "$url${separator}api_key=$token"
    }

    override suspend fun videoTranscodingAllowed(): Boolean =
        withContext(Dispatchers.IO) {
            try {
                jellyfinApi.userApi
                    .getCurrentUser()
                    .content
                    .policy
                    ?.enableVideoPlaybackTranscoding != false
            } catch (_: Exception) {
                true
            }
        }
}
