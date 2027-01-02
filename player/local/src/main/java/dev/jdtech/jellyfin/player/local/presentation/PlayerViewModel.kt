package dev.jdtech.jellyfin.player.local.presentation

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jdtech.jellyfin.betterfin.player.AudioTrackBadge
import dev.jdtech.jellyfin.betterfin.prefs.BetterfinLocalStore
import dev.jdtech.jellyfin.betterfin.quality.AutoQualityEngine
import dev.jdtech.jellyfin.betterfin.quality.SessionBitrateStore
import dev.jdtech.jellyfin.betterfin.shuffle.ShowShuffleSession
import dev.jdtech.jellyfin.models.FindroidSegment
import dev.jdtech.jellyfin.models.FindroidSegmentType
import dev.jdtech.jellyfin.player.core.domain.models.PlayerChapter
import dev.jdtech.jellyfin.player.core.domain.models.PlayerItem
import dev.jdtech.jellyfin.player.core.domain.models.Trickplay
import dev.jdtech.jellyfin.player.local.R
import dev.jdtech.jellyfin.player.local.domain.PlaylistManager
import dev.jdtech.jellyfin.player.local.domain.SeekForwardingPlayer
import dev.jdtech.jellyfin.player.local.mpv.MPVPlayer
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.settings.domain.Constants
import java.util.UUID
import javax.inject.Inject
import kotlin.math.ceil
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber

@HiltViewModel
class PlayerViewModel
@Inject
constructor(
    private val application: Application,
    private val playlistManager: PlaylistManager,
    private val repository: JellyfinRepository,
    private val appPreferences: AppPreferences,
    private val savedStateHandle: SavedStateHandle,
    private val betterfinLocalStore: BetterfinLocalStore,
) : ViewModel(), Player.Listener {
    private val engine: Player
    val player: Player

    private val _uiState =
        MutableStateFlow(
            UiState(
                currentItemTitle = "",
                currentSegment = null,
                currentSkipButtonStringRes = R.string.player_controls_skip_intro,
                currentTrickplay = null,
                currentChapters = emptyList(),
                fileLoaded = false,
                audioTrackBadge = "1",
            ),
        )
    val uiState = _uiState.asStateFlow()

    private val eventsChannel = Channel<PlayerEvents>()
    val eventsChannelFlow = eventsChannel.receiveAsFlow()

    data class UiState(
        val currentItemTitle: String,
        val currentSegment: FindroidSegment?,
        val currentSkipButtonStringRes: Int,
        val currentTrickplay: Trickplay?,
        val currentChapters: List<PlayerChapter>,
        val fileLoaded: Boolean,
        val audioTrackBadge: String,
    )

    private var items: MutableList<PlayerItem> = mutableListOf()

    private val trackSelector = DefaultTrackSelector(application)
    var playWhenReady = true
    private var currentMediaItemIndex = savedStateHandle["mediaItemIndex"] ?: 0
    private var playbackPosition: Long = savedStateHandle["position"] ?: 0
    private val playbackTarget = dev.jdtech.jellyfin.betterfin.playback.PlaybackTarget()
    private var resumeCorrected = false
    private var resumeTargetMs = 0L
    private var resumeSettled = false
    private var earlySeekCorrected = false
    private var relativeTimeline = false
    private var streamRestarting = false
    private var serverFallbackUsed = false
    private var pendingSeekMs: Long? = null
    private var seekWatchJob: kotlinx.coroutines.Job? = null
    private var currentMediaItemSegments: List<FindroidSegment> = emptyList()

    // Segments preferences
    var segmentsSkipButton: Boolean = false
    private var segmentsSkipButtonTypes: Set<String> = emptySet()
    var segmentsSkipButtonDuration: Long = 0L
    var segmentsAutoSkip: Boolean = false
    private var segmentsAutoSkipTypes: Set<String> = emptySet()
    private var segmentsAutoSkipMode: String = "always"

    var playbackSpeed: Float = 1f

    var isInPictureInPictureMode: Boolean = false

    private var bufferingStartedAt = 0L
    private var playbackStarted = false
    private var autoQualityReloading = false
    private val stallTimes = mutableListOf<Long>()

    init {
        segmentsSkipButton = appPreferences.getValue(appPreferences.playerMediaSegmentsSkipButton)
        segmentsSkipButtonTypes =
            appPreferences.getValue(appPreferences.playerMediaSegmentsSkipButtonType)
        segmentsSkipButtonDuration =
            appPreferences.getValue(appPreferences.playerMediaSegmentsSkipButtonDuration)
        segmentsAutoSkip = appPreferences.getValue(appPreferences.playerMediaSegmentsAutoSkip)
        segmentsAutoSkipTypes =
            appPreferences.getValue(appPreferences.playerMediaSegmentsAutoSkipType)
        segmentsAutoSkipMode =
            appPreferences.getValue(appPreferences.playerMediaSegmentsAutoSkipMode)

        val audioAttributes =
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .setUsage(C.USAGE_MEDIA)
                .build()

        trackSelector.setParameters(
            trackSelector
                .buildUponParameters()
                .setTunnelingEnabled(true)
                .setPreferredAudioLanguage(
                    appPreferences.getValue(appPreferences.preferredAudioLanguage),
                )
                .setPreferredTextLanguage(
                    appPreferences.getValue(appPreferences.preferredSubtitleLanguage),
                ),
        )

        val playerBackend = appPreferences.getValue(appPreferences.playerBackend)
        engine =
            when (playerBackend) {
                "exoplayer" -> {
                    val renderersFactory =
                        DefaultRenderersFactory(application)
                            .setExtensionRendererMode(
                                DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON,
                            )
                    ExoPlayer.Builder(application, renderersFactory)
                        .setAudioAttributes(audioAttributes, true)
                        .setTrackSelector(trackSelector)
                        .setSeekBackIncrementMs(
                            appPreferences.getValue(appPreferences.playerSeekBackInc),
                        )
                        .setSeekForwardIncrementMs(
                            appPreferences.getValue(appPreferences.playerSeekForwardInc),
                        )
                        .setPauseAtEndOfMediaItems(true)
                        .build()
                }
                "mpv" -> {
                    MPVPlayer.Builder(application)
                        .setAudioAttributes(audioAttributes, true)
                        .setTrackSelectionParameters(trackSelector.parameters)
                        .setSeekBackIncrementMs(
                            appPreferences.getValue(appPreferences.playerSeekBackInc),
                        )
                        .setSeekForwardIncrementMs(
                            appPreferences.getValue(appPreferences.playerSeekForwardInc),
                        )
                        .setPauseAtEndOfMediaItems(true)
                        .setVideoOutput(appPreferences.getValue(appPreferences.playerMpvVo))
                        .setAudioOutput(appPreferences.getValue(appPreferences.playerMpvAo))
                        .setHwDec(appPreferences.getValue(appPreferences.playerMpvHwdec))
                        .build()
                }

                else -> throw RuntimeException("$playerBackend is not a valid player backend")
            }
        player = SeekForwardingPlayer(engine) { positionMs -> handleUserSeek(positionMs) }
    }

    fun initializePlayer(itemId: UUID, itemKind: String, startFromBeginning: Boolean) {
        player.addListener(this)

        viewModelScope.launch {
            val startItem =
                try {
                    playlistManager.getInitialItem(
                        itemId = itemId,
                        itemKind = BaseItemKind.fromName(itemKind),
                        mediaSourceIndex = null,
                        startFromBeginning = startFromBeginning,
                    )
                } catch (e: Exception) {
                    Timber.e(e)
                    Toast.makeText(application, e.localizedMessage, Toast.LENGTH_LONG).show()
                    null
                }

            if (startItem == null) {
                Timber.e("No start item, stopping player initialization")
                return@launch
            }

            items = listOfNotNull(startItem).toMutableList()
            currentMediaItemIndex = items.indexOf(startItem)

            val mediaItems = mutableListOf<MediaItem>()
            try {
                for (item in items) {
                    mediaItems.add(item.toMediaItem())
                }
            } catch (e: Exception) {
                Timber.e(e)
            }

            val startPosition =
                if (playbackPosition == 0L) {
                    items.getOrNull(currentMediaItemIndex)?.playbackPosition ?: C.TIME_UNSET
                } else {
                    playbackPosition
                }

            val startItemModel = items.getOrNull(currentMediaItemIndex)
            val resumeMs = startPosition.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
            playbackTarget.beginItem(resumeMs)
            syncTargetState()
            relativeTimeline = false
            val directPlay = startItemModel?.serverSideStart != true
            val playerStart =
                dev.jdtech.jellyfin.betterfin.playback.ResumeStart.mediaStartMs(
                    resumeMs,
                    directPlay,
                )
            engine.setMediaItems(mediaItems, 0, playerStart)
            engine.prepare()
            engine.play()
            if (resumeMs > 0L) {
                scheduleSeekWatch(playbackTarget.generation, resumeMs, playWhenReady = true)
            }
        }
    }

    private fun PlayerItem.toMediaItem(): MediaItem {
        val streamUrl = mediaSourceUri
        val mediaSubtitles = externalSubtitles.map { externalSubtitle ->
            MediaItem.SubtitleConfiguration.Builder(externalSubtitle.uri)
                .setLabel(
                    externalSubtitle.title.ifBlank { application.getString(R.string.external) },
                )
                .setMimeType(externalSubtitle.mimeType)
                .setLanguage(externalSubtitle.language)
                .build()
        }

        val mediaItem =
            MediaItem.Builder()
                .setMediaId(itemId.toString())
                .setUri(streamUrl)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(name).build())
                .setSubtitleConfigurations(mediaSubtitles)
                .apply {
                    if (dev.jdtech.jellyfin.betterfin.playback.StreamStart.isHls(streamUrl)) {
                        setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8)
                    }
                }
                .build()

        return mediaItem
    }

    @OptIn(DelicateCoroutinesApi::class)
    private fun releasePlayer() {
        val mediaId = player.currentMediaItem?.mediaId
        val absoluteMs = absolutePositionMs()
        val position = reportablePositionMs(absoluteMs)
        val duration = absoluteDurationMs()
        val shuffleActive = ShowShuffleSession.isActive()
        val holdStop =
            position == null ||
                dev.jdtech.jellyfin.betterfin.playback.ResumeStart.shouldHoldProgressReport(
                    absoluteMs,
                    resumeTargetMs,
                    resumeSettled,
                )
        GlobalScope.launch {
            delay(200L)
            try {
                if (!holdStop && mediaId != null && duration > 0L) {
                    Timber.d("Sending playback stop")
                    repository.postPlaybackStop(
                        UUID.fromString(mediaId),
                        position.times(10000),
                        position.div(duration.toFloat()).times(100).toInt(),
                    )
                }
            } catch (e: Exception) {
                Timber.e(e)
            } finally {
                if (shuffleActive) {
                    ShowShuffleSession.end()
                }
            }
        }

        _uiState.update { it.copy(currentTrickplay = null) }
        playWhenReady = false
        playbackPosition = 0L
        currentMediaItemIndex = 0
        player.removeListener(this)
        player.release()
    }

    fun updatePlaybackProgress() {
        Timber.d("Updating playback progress")
        viewModelScope.launch(Dispatchers.Main) {
            val absoluteMs = absolutePositionMs()
            savedStateHandle["position"] = absoluteMs
            noteResumeProgress()
            if (player.currentMediaItem != null && player.currentMediaItem!!.mediaId.isNotEmpty()) {
                val itemId = UUID.fromString(player.currentMediaItem!!.mediaId)
                val reportPosition = reportablePositionMs(absoluteMs) ?: return@launch
                try {
                    repository.postPlaybackProgress(
                        itemId,
                        reportPosition.times(10000),
                        !player.isPlaying,
                    )
                } catch (e: Exception) {
                    Timber.e(e)
                }
            }
        }
    }

    private fun currentPlayerItem(): PlayerItem? {
        return items.firstOrNull { it.itemId.toString() == player.currentMediaItem?.mediaId }
    }

    private fun absolutePositionMs(): Long {
        val item = currentPlayerItem()
        return dev.jdtech.jellyfin.betterfin.playback.ResumeStart.absolutePositionMs(
            playerPositionMs = player.currentPosition,
            requestStartMs = item?.requestStartMs ?: 0L,
            relativeTimeline = relativeTimeline,
        )
    }

    private fun absoluteDurationMs(): Long {
        val item = currentPlayerItem()
        if (item != null && item.itemDurationMs > 0L) return item.itemDurationMs
        val duration = player.duration
        return if (duration == C.TIME_UNSET) 0L else duration
    }

    private fun noteResumeProgress() {
        playbackTarget.notePosition(absolutePositionMs())
        syncTargetState()
    }

    private fun reportablePositionMs(currentMs: Long): Long? {
        noteResumeProgress()
        if (currentMs <= 0L && playbackTarget.desiredMs > 1_000L && !playbackTarget.settled) {
            return null
        }
        return dev.jdtech.jellyfin.betterfin.playback.ResumeStart.reportedPositionMs(
            currentMs,
            playbackTarget.desiredMs,
            playbackTarget.settled,
        )
    }

    private fun syncTargetState() {
        resumeTargetMs = playbackTarget.desiredMs
        resumeSettled = playbackTarget.settled
        pendingSeekMs = if (playbackTarget.settled) null else playbackTarget.desiredMs
    }

    private fun updateRelativeTimeline(item: PlayerItem?) {
        if (item == null) {
            relativeTimeline = false
            return
        }
        relativeTimeline =
            dev.jdtech.jellyfin.betterfin.playback.ResumeStart.timelineRelativeToRequest(
                directPlay = !item.serverSideStart,
                playerDurationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L,
                itemDurationMs = item.itemDurationMs,
                requestStartMs = item.requestStartMs,
            )
    }

    private fun playerSeekTarget(item: PlayerItem?, absoluteMs: Long): Long {
        updateRelativeTimeline(item)
        return dev.jdtech.jellyfin.betterfin.playback.ResumeStart.playerSeekTargetMs(
            savedPositionMs = absoluteMs,
            requestStartMs = item?.requestStartMs ?: 0L,
            relativeTimeline = relativeTimeline,
        )
    }

    private fun applyResumeSeek() {
        val generation = playbackTarget.generation
        if (!playbackTarget.shouldCorrectResume(generation)) {
            noteResumeProgress()
            return
        }
        val currentItem = currentPlayerItem() ?: return
        val seekTarget = playerSeekTarget(currentItem, playbackTarget.desiredMs)
        val landedMs = absolutePositionMs()
        if (
            currentItem.serverSideStart &&
                !engine.isCurrentMediaItemSeekable &&
                playbackTarget.desiredMs > 0L
        ) {
            return
        }
        if (
            dev.jdtech.jellyfin.betterfin.playback.ResumeStart.shouldRemuxDirectPlay(
                directPlay = !currentItem.serverSideStart,
                container = currentItem.container,
                seekableKnown = true,
                seekable = engine.isCurrentMediaItemSeekable,
                positionMs = playbackTarget.desiredMs,
            )
        ) {
            playbackTarget.markResumeCorrectionApplied()
            restartStreamAt(
                playbackTarget.desiredMs,
                forceServerStream = true,
                playWhenReady = engine.playWhenReady,
            )
            return
        }
        playbackTarget.markResumeCorrectionApplied()
        if (
            engine.isCurrentMediaItemSeekable &&
                dev.jdtech.jellyfin.betterfin.playback.ResumeStart.shouldSeekToSaved(
                    landedMs,
                    playbackTarget.desiredMs,
                )
        ) {
            engine.seekTo(seekTarget)
        } else if (
            currentItem.serverSideStart &&
                dev.jdtech.jellyfin.betterfin.playback.ResumeStart.shouldCorrectEarlySeek(
                    landedMs,
                    playbackTarget.desiredMs,
                    earlySeekCorrected,
                )
        ) {
            earlySeekCorrected = true
            engine.seekTo(seekTarget)
        }
        noteResumeProgress()
        resumeCorrected = true
    }

    fun seekToPosition(positionMs: Long) {
        handleUserSeek(positionMs)
    }

    fun skipBy(deltaMs: Long) {
        val duration = absoluteDurationMs()
        val target = playbackTarget.skipTargetMs(absolutePositionMs(), deltaMs, duration)
        seekToPosition(target)
    }

    private fun handleUserSeek(positionMs: Long): Boolean {
        val item = currentPlayerItem()
        val absoluteMs =
            if (relativeTimeline) {
                dev.jdtech.jellyfin.betterfin.playback.ResumeStart.absolutePositionMs(
                    playerPositionMs = positionMs,
                    requestStartMs = item?.requestStartMs ?: 0L,
                    relativeTimeline = true,
                )
            } else {
                positionMs
            }
        val duration = absoluteDurationMs()
        val target =
            dev.jdtech.jellyfin.betterfin.playback.ResumeStart.dragSeekPositionMs(
                absoluteMs,
                duration,
            )
        val wasPlaying =
            dev.jdtech.jellyfin.betterfin.playback.ResumeStart.playWhenReadyAfterSeek(
                engine.playWhenReady,
            )
        seekWatchJob?.cancel()
        val generation = playbackTarget.userSeek(target)
        syncTargetState()
        updateItemDesiredPosition(target)
        if (!engine.isCurrentMediaItemSeekable) {
            restartStreamAt(
                target,
                forceServerStream = item?.serverSideStart == true,
                playWhenReady = wasPlaying,
            )
        } else {
            engine.seekTo(playerSeekTarget(item, target))
            engine.playWhenReady = wasPlaying
            scheduleSeekWatch(generation, target, wasPlaying)
        }
        return true
    }

    private fun updateItemDesiredPosition(positionMs: Long) {
        val item = currentPlayerItem() ?: return
        val index = items.indexOfFirst { it.itemId == item.itemId }
        if (index >= 0) items[index] = item.copy(playbackPosition = positionMs)
    }

    private fun scheduleSeekWatch(generation: Int, targetMs: Long, playWhenReady: Boolean) {
        seekWatchJob?.cancel()
        seekWatchJob = viewModelScope.launch {
            delay(8_000)
            if (generation != playbackTarget.generation) return@launch
            playbackTarget.notePosition(absolutePositionMs())
            syncTargetState()
            if (playbackTarget.settled) return@launch
            val item = currentPlayerItem() ?: return@launch
            if (
                dev.jdtech.jellyfin.betterfin.playback.ResumeStart.shouldFallbackToServerStream(
                    directPlay = !item.serverSideStart,
                    seekFailed = true,
                    alreadyFellBack = serverFallbackUsed,
                )
            ) {
                restartStreamAt(
                    playbackTarget.desiredMs,
                    forceServerStream = true,
                    playWhenReady = playWhenReady,
                )
            }
        }
    }

    private fun restartStreamAt(
        positionMs: Long,
        forceServerStream: Boolean = false,
        playWhenReady: Boolean = engine.playWhenReady,
    ) {
        val item = currentPlayerItem() ?: return
        if (streamRestarting) return
        streamRestarting = true
        if (forceServerStream) serverFallbackUsed = true
        viewModelScope.launch {
            try {
                val resolved =
                    repository.resolvePlaybackStream(
                        item.itemId,
                        item.mediaSourceId,
                        positionMs.coerceAtLeast(0L),
                        forceServerStream = forceServerStream,
                    )
                val index = items.indexOfFirst { it.itemId == item.itemId }
                if (index < 0) return@launch
                val updated =
                    item.copy(
                        mediaSourceUri = resolved.url,
                        playbackPosition = positionMs.coerceAtLeast(0L),
                        serverSideStart = !resolved.directPlay,
                        requestStartMs = resolved.requestStartMs,
                        itemDurationMs = resolved.durationMs,
                        playSessionId = resolved.playSessionId,
                        container = resolved.container,
                    )
                items[index] = updated
                val generation = playbackTarget.generation
                syncTargetState()
                val mediaItem = updated.toMediaItem()
                val startMs =
                    dev.jdtech.jellyfin.betterfin.playback.ResumeStart.mediaStartMs(
                        updated.playbackPosition,
                        directPlay = !updated.serverSideStart,
                    )
                engine.replaceMediaItem(engine.currentMediaItemIndex, mediaItem)
                engine.prepare()
                if (startMs > 0L) engine.seekTo(startMs)
                engine.playWhenReady = playWhenReady
                scheduleSeekWatch(generation, updated.playbackPosition, playWhenReady)
            } catch (e: Exception) {
                Timber.e(e)
            } finally {
                streamRestarting = false
            }
        }
    }

    fun updateCurrentSegment() {
        Timber.d("Updating current segment")
        viewModelScope.launch(Dispatchers.Main) {
            if (currentMediaItemSegments.isEmpty()) {
                return@launch
            }

            val milliSeconds = player.currentPosition

            // Get current segment, - 100 milliseconds to avoid showing button after segment ends
            val currentSegment = currentMediaItemSegments.find { segment ->
                milliSeconds in segment.startTicks..<(segment.endTicks - 100L)
            }

            if (currentSegment == null) {
                // Remove button if not pressed and there is no current segment
                if (_uiState.value.currentSegment != null) {
                    _uiState.update { it.copy(currentSegment = null) }
                }
                return@launch
            }

            Timber.tag("SegmentInfo").d("currentSegment: %s", currentSegment)

            if (
                segmentsAutoSkip &&
                    segmentsAutoSkipTypes.contains(currentSegment.type.toString()) &&
                    (segmentsAutoSkipMode == Constants.PlayerMediaSegmentsAutoSkip.ALWAYS ||
                        (segmentsAutoSkipMode == Constants.PlayerMediaSegmentsAutoSkip.PIP &&
                            isInPictureInPictureMode))
            ) {
                // Auto Skip segment
                skipSegment(currentSegment)
            } else if (segmentsSkipButtonTypes.contains(currentSegment.type.toString())) {
                // Skip Button segment
                _uiState.update {
                    it.copy(
                        currentSegment = currentSegment,
                        currentSkipButtonStringRes = getSkipButtonTextStringId(currentSegment),
                    )
                }
            } else {
                _uiState.update { it.copy(currentSegment = null) }
            }
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        Timber.d("Playing MediaItem: ${mediaItem?.mediaId}")
        savedStateHandle["mediaItemIndex"] = player.currentMediaItemIndex
        resumeCorrected = false
        serverFallbackUsed = false
        seekWatchJob?.cancel()
        val transitionItem = items.firstOrNull { it.itemId.toString() == mediaItem?.mediaId }
        val resumeMs = transitionItem?.playbackPosition ?: 0L
        val generation = playbackTarget.beginItem(resumeMs)
        syncTargetState()
        if (resumeMs > 0L && transitionItem?.serverSideStart != true) {
            engine.seekTo(resumeMs)
            scheduleSeekWatch(generation, resumeMs, engine.playWhenReady)
        } else if (resumeMs > 0L) {
            scheduleSeekWatch(generation, resumeMs, engine.playWhenReady)
        }
        viewModelScope.launch {
            try {
                items
                    .first { it.itemId.toString() == player.currentMediaItem?.mediaId }
                    .let { item ->
                        val itemTitle =
                            if (item.parentIndexNumber != null && item.indexNumber != null) {
                                if (item.indexNumberEnd == null) {
                                    "S${item.parentIndexNumber}:E${item.indexNumber} - ${item.name}"
                                } else {
                                    "S${item.parentIndexNumber}:E${item.indexNumber}-${item.indexNumberEnd} - ${item.name}"
                                }
                            } else {
                                item.name
                            }
                        _uiState.update {
                            it.copy(
                                currentItemTitle = itemTitle,
                                currentSegment = null,
                                currentChapters = item.chapters,
                                fileLoaded = false,
                            )
                        }

                        if (ShowShuffleSession.isActive()) {
                            betterfinLocalStore.markShuffled(item.itemId.toString())
                        }
                        repository.postPlaybackStart(item.itemId)

                        if (segmentsSkipButton || segmentsAutoSkip) {
                            getSegments(item.itemId)
                        }

                        if (
                            appPreferences.getValue(appPreferences.playerTrickplay) &&
                                !dev.jdtech.jellyfin.betterfin.bandwidth.LowBandwidthStore.active
                        ) {
                            getTrickplay(item)
                        }

                        playlistManager.setCurrentMediaItemIndex(item.itemId)

                        val previousItem = playlistManager.getPreviousPlayerItem()
                        if (previousItem != null) {
                            items.add(player.currentMediaItemIndex, previousItem)
                            player.addMediaItem(
                                player.currentMediaItemIndex,
                                previousItem.toMediaItem(),
                            )
                        }

                        val nextItem = playlistManager.getNextPlayerItem()
                        if (nextItem != null) {
                            items.add(player.currentMediaItemIndex + 1, nextItem)
                            player.addMediaItem(
                                player.currentMediaItemIndex + 1,
                                nextItem.toMediaItem(),
                            )
                        }

                        Timber.tag("PlayerItems").d(items.map { it.indexNumber }.toString())
                    }
            } catch (e: Exception) {
                Timber.e(e)
            }
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        // Report playback stopped for current item and transition to the next one
        if (
            !playWhenReady &&
                reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM &&
                player.playbackState == ExoPlayer.STATE_READY
        ) {
            viewModelScope.launch {
                val mediaId = player.currentMediaItem?.mediaId
                val position = absolutePositionMs()
                val duration = absoluteDurationMs()
                val reportPosition = reportablePositionMs(position)
                try {
                    if (reportPosition != null && mediaId != null) {
                        repository.postPlaybackStop(
                            UUID.fromString(mediaId),
                            reportPosition.times(10000),
                            reportPosition.div(duration.toFloat()).times(100).toInt(),
                        )
                    }
                } catch (e: Exception) {
                    Timber.e(e)
                }
                player.seekToNextMediaItem()
                player.play()
            }
        }
    }

    override fun onTracksChanged(tracks: Tracks) {
        updateAudioTrackBadge()
    }

    fun updateAudioTrackBadge() {
        val groups =
            player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
        val selectedIndex = groups.indexOfFirst { it.isSelected }.takeIf { it >= 0 } ?: 0
        val language = groups.getOrNull(selectedIndex)?.mediaTrackGroup?.getFormat(0)?.language
        _uiState.update {
            it.copy(audioTrackBadge = AudioTrackBadge.label(language, selectedIndex + 1))
        }
    }

    fun applyPlaybackQuality(bitrateBps: Int?) {
        SessionBitrateStore.setCap(bitrateBps)
        reloadCurrentStream()
    }

    fun setAutoQualityEnabled(enabled: Boolean) {
        appPreferences.setValue(appPreferences.autoQuality, enabled)
    }

    fun playbackStats(): String {
        val videoGroup =
            player.currentTracks.groups.firstOrNull {
                it.type == C.TRACK_TYPE_VIDEO && it.isSelected
            }
        val audioGroup =
            player.currentTracks.groups.firstOrNull {
                it.type == C.TRACK_TYPE_AUDIO && it.isSelected
            }
        val format = videoGroup?.mediaTrackGroup?.getFormat(0)
        val audio = audioGroup?.mediaTrackGroup?.getFormat(0)
        return buildString {
            appendLine("Title: ${_uiState.value.currentItemTitle}")
            appendLine("Resolution: ${format?.width ?: 0}x${format?.height ?: 0}")
            appendLine("Video codec: ${format?.codecs ?: format?.sampleMimeType ?: "unknown"}")
            appendLine("Video bitrate: ${format?.bitrate ?: 0}")
            appendLine("Audio codec: ${audio?.codecs ?: audio?.sampleMimeType ?: "unknown"}")
            appendLine("Audio language: ${audio?.language ?: "unknown"}")
            appendLine("Speed: ${playbackSpeed}x")
            appendLine("Session cap: ${SessionBitrateStore.sessionMaxBitrateBps ?: "none"}")
        }
    }

    private fun reloadCurrentStream() {
        if (!resumeSettled && resumeTargetMs > 0L) return
        val position = absolutePositionMs().coerceAtLeast(resumeTargetMs)
        restartStreamAt(position)
    }

    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
        val item = currentPlayerItem() ?: return
        val target = pendingSeekMs ?: resumeTargetMs
        if (
            dev.jdtech.jellyfin.betterfin.playback.ResumeStart.shouldFallbackToServerStream(
                directPlay = !item.serverSideStart,
                seekFailed = true,
                alreadyFellBack = serverFallbackUsed,
            )
        ) {
            restartStreamAt(
                target.coerceAtLeast(0L),
                forceServerStream = true,
                playWhenReady = engine.playWhenReady,
            )
        }
    }

    override fun onPlaybackStateChanged(state: Int) {
        var stateString = "UNKNOWN_STATE             -"
        when (state) {
            ExoPlayer.STATE_IDLE -> {
                stateString = "ExoPlayer.STATE_IDLE      -"
            }
            ExoPlayer.STATE_BUFFERING -> {
                stateString = "ExoPlayer.STATE_BUFFERING -"
                onAutoQualityBuffering()
            }
            ExoPlayer.STATE_READY -> {
                stateString = "ExoPlayer.STATE_READY     -"
                _uiState.update { it.copy(fileLoaded = true) }
                playbackStarted = true
                applyResumeSeek()
                autoQualityReloading = false
                bufferingStartedAt = 0L
            }
            ExoPlayer.STATE_ENDED -> {
                stateString = "ExoPlayer.STATE_ENDED     -"
                eventsChannel.trySend(PlayerEvents.NavigateBack)
            }
        }
        Timber.d("Changed player state to $stateString")
    }

    override fun onCleared() {
        super.onCleared()
        Timber.d("Clearing Player ViewModel")
        SessionBitrateStore.reset()
        releasePlayer()
    }

    private fun onAutoQualityBuffering() {
        if (!appPreferences.getValue(appPreferences.autoQuality)) return
        if (!resumeSettled && resumeTargetMs > 0L) return
        if (bufferingStartedAt == 0L) {
            bufferingStartedAt = System.currentTimeMillis()
            if (playbackStarted) stallTimes += System.currentTimeMillis() / 1000
        }
        viewModelScope.launch {
            delay(1_000)
            evaluateAutoQuality()
        }
    }

    private fun evaluateAutoQuality() {
        if (bufferingStartedAt == 0L || autoQualityReloading) return
        val bufferSeconds = ((System.currentTimeMillis() - bufferingStartedAt) / 1000L).toInt()
        val stalls =
            AutoQualityEngine.countRecentStalls(stallTimes, System.currentTimeMillis() / 1000)
        val playing =
            AutoQualityEngine.currentPlayingBitrateOrFallback(
                streamBitrate = 0,
                mediaBitrate = 0,
                sessionCap = SessionBitrateStore.sessionMaxBitrateBps ?: 20_000_000,
                allowFallback = true,
            )
        if (
            !AutoQualityEngine.shouldStepDownForBuffering(
                playbackStarted,
                bufferSeconds,
                stalls,
                playing,
                autoQualityReloading,
            )
        ) {
            return
        }
        val next = SessionBitrateStore.stepDown(playing)
        autoQualityReloading = true
        bufferingStartedAt = 0L
        Toast.makeText(
                application,
                application.getString(R.string.auto_quality_step_down),
                Toast.LENGTH_SHORT,
            )
            .show()
        Timber.i("Auto quality stepping down to $next bps")
        reloadCurrentStream()
    }

    fun switchToTrack(trackType: @C.TrackType Int, index: Int) {
        // Index -1 equals disable track
        if (index == -1) {
            player.trackSelectionParameters =
                player.trackSelectionParameters
                    .buildUpon()
                    .clearOverridesOfType(trackType)
                    .setTrackTypeDisabled(trackType, true)
                    .build()
        } else {
            player.trackSelectionParameters =
                player.trackSelectionParameters
                    .buildUpon()
                    .setOverrideForType(
                        TrackSelectionOverride(
                            player.currentTracks.groups
                                .filter { it.type == trackType && it.isSupported }[index]
                                .mediaTrackGroup,
                            0,
                        ),
                    )
                    .setTrackTypeDisabled(trackType, false)
                    .build()
        }
    }

    fun selectSpeed(speed: Float) {
        player.setPlaybackSpeed(speed)
        playbackSpeed = speed
    }

    private suspend fun getSegments(itemId: UUID) {
        try {
            currentMediaItemSegments = repository.getSegments(itemId)
        } catch (e: Exception) {
            currentMediaItemSegments = emptyList()
            Timber.e(e)
        }
    }

    private suspend fun getTrickplay(item: PlayerItem) {
        val trickplayInfo = item.trickplayInfo ?: return
        Timber.d("Trickplay Resolution: ${trickplayInfo.width}")

        withContext(Dispatchers.Default) {
            val maxIndex =
                ceil(
                        trickplayInfo.thumbnailCount
                            .toDouble()
                            .div(trickplayInfo.tileWidth * trickplayInfo.tileHeight),
                    )
                    .toInt()
            val bitmaps = mutableListOf<Bitmap>()

            for (i in 0..maxIndex) {
                repository.getTrickplayData(item.itemId, trickplayInfo.width, i)?.let { byteArray ->
                    val fullBitmap = BitmapFactory.decodeByteArray(byteArray, 0, byteArray.size)
                    for (offsetY in
                        0..<trickplayInfo.height * trickplayInfo.tileHeight step
                            trickplayInfo.height) {
                        for (offsetX in
                            0..<trickplayInfo.width * trickplayInfo.tileWidth step
                                trickplayInfo.width) {
                            val bitmap =
                                Bitmap.createBitmap(
                                    fullBitmap,
                                    offsetX,
                                    offsetY,
                                    trickplayInfo.width,
                                    trickplayInfo.height,
                                )
                            bitmaps.add(bitmap)
                        }
                    }
                }
            }
            _uiState.update {
                it.copy(currentTrickplay = Trickplay(trickplayInfo.interval, bitmaps))
            }
        }
    }

    fun skipSegment(segment: FindroidSegment) {
        if (shouldSkipToNextEpisode(segment)) {
            player.seekToNextMediaItem()
        } else {
            player.seekTo(
                dev.jdtech.jellyfin.betterfin.playback.ResumeStart.playerSeekTargetMs(
                    savedPositionMs = segment.endTicks,
                    requestStartMs = currentPlayerItem()?.requestStartMs ?: 0L,
                    relativeTimeline = relativeTimeline,
                ),
            )
        }
        _uiState.update { it.copy(currentSegment = null) }
    }

    // Check if the outro segment's end time is within n milliseconds of the player's total duration
    private fun shouldSkipToNextEpisode(segment: FindroidSegment): Boolean {
        return if (segment.type == FindroidSegmentType.OUTRO && player.hasNextMediaItem()) {
            val segmentEndTimeMillis = segment.endTicks
            val playerDurationMillis = player.duration
            val thresholdMillis =
                playerDurationMillis -
                    appPreferences.getValue(appPreferences.playerMediaSegmentsNextEpisodeThreshold)

            segmentEndTimeMillis > thresholdMillis
        } else {
            false
        }
    }

    private fun getSkipButtonTextStringId(segment: FindroidSegment): Int {
        return when (shouldSkipToNextEpisode(segment)) {
            true -> R.string.player_controls_next_episode
            false ->
                when (segment.type) {
                    FindroidSegmentType.INTRO -> R.string.player_controls_skip_intro
                    FindroidSegmentType.OUTRO -> R.string.player_controls_skip_outro
                    FindroidSegmentType.RECAP -> R.string.player_controls_skip_recap
                    FindroidSegmentType.COMMERCIAL -> R.string.player_controls_skip_commercial
                    FindroidSegmentType.PREVIEW -> R.string.player_controls_skip_preview
                    else -> R.string.player_controls_skip_unknown
                }
        }
    }

    /**
     * Get chapters of current item
     *
     * @return list of [PlayerChapter]
     */
    private fun getChapters(): List<PlayerChapter> {
        return uiState.value.currentChapters
    }

    /**
     * Get the index of the current chapter
     *
     * @return the index of the current chapter
     */
    private fun getCurrentChapterIndex(): Int? {
        val chapters = getChapters()

        for (i in chapters.indices.reversed()) {
            if (chapters[i].startPosition < player.currentPosition) {
                return i
            }
        }

        return null
    }

    /**
     * Get the index of the next chapter
     *
     * @return the index of the next chapter
     */
    private fun getNextChapterIndex(): Int? {
        val chapters = getChapters()
        val currentChapterIndex = getCurrentChapterIndex() ?: return null

        return minOf(chapters.size - 1, currentChapterIndex + 1)
    }

    /**
     * Get the index of the previous chapter. Only use this for seeking as it will return the
     * current chapter when player position is more than 5 seconds past the start of the chapter
     *
     * @return the index of the previous chapter
     */
    private fun getPreviousChapterIndex(): Int? {
        val chapters = getChapters()
        val currentChapterIndex = getCurrentChapterIndex() ?: return null

        // Return current chapter when more than 5 seconds past chapter start
        if (player.currentPosition > chapters[currentChapterIndex].startPosition + 5000L) {
            return currentChapterIndex
        }

        return maxOf(0, currentChapterIndex - 1)
    }

    fun isLastChapter(): Boolean =
        getChapters().let { chapters -> getCurrentChapterIndex() == chapters.size - 1 }

    /**
     * Seek to chapter
     *
     * @param [chapterIndex] the index of the chapter to seek to
     * @return the [PlayerChapter] which has been sought to
     */
    private fun seekToChapter(chapterIndex: Int): PlayerChapter? {
        return getChapters().getOrNull(chapterIndex)?.also { chapter ->
            player.seekTo(
                dev.jdtech.jellyfin.betterfin.playback.ResumeStart.playerSeekTargetMs(
                    savedPositionMs = chapter.startPosition,
                    requestStartMs = currentPlayerItem()?.requestStartMs ?: 0L,
                    relativeTimeline = relativeTimeline,
                ),
            )
        }
    }

    /**
     * Seek to the next chapter
     *
     * @return the [PlayerChapter] which has been sought to
     */
    fun seekToNextChapter(): PlayerChapter? {
        return getNextChapterIndex()?.let { seekToChapter(it) }
    }

    /**
     * Seek to the previous chapter Will seek to start of current chapter if player position is more
     * than 5 seconds past start of chapter
     *
     * @return the [PlayerChapter] which has been sought to
     */
    fun seekToPreviousChapter(): PlayerChapter? {
        return getPreviousChapterIndex()?.let { seekToChapter(it) }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        super.onIsPlayingChanged(isPlaying)
        eventsChannel.trySend(PlayerEvents.IsPlayingChanged(isPlaying))
    }
}

sealed interface PlayerEvents {
    data object NavigateBack : PlayerEvents

    data class IsPlayingChanged(val isPlaying: Boolean) : PlayerEvents
}
