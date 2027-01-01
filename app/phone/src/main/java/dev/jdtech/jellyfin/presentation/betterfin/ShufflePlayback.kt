package dev.jdtech.jellyfin.presentation.betterfin

import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dev.jdtech.jellyfin.PlayerActivity
import dev.jdtech.jellyfin.betterfin.shuffle.ShowShuffleResume
import dev.jdtech.jellyfin.betterfin.shuffle.ShowShuffleWatchStore
import dev.jdtech.jellyfin.core.R as CoreR
import java.util.UUID
import org.jellyfin.sdk.model.api.BaseItemKind

fun startShufflePlayback(context: Context, ids: List<UUID>, shuffleKey: String) {
    if (ids.isEmpty() || shuffleKey.isBlank()) return
    val store = ShowShuffleWatchStore(context.applicationContext)
    val resume = store.resumePoint(shuffleKey)
    if (!ShowShuffleResume.shouldPrompt(resume)) {
        launchShuffle(context, ids, shuffleKey, resumeEpisodeId = null, resumeStartMs = 0L)
        return
    }
    val resumeEpisodeId = runCatching { UUID.fromString(resume!!.episodeId) }.getOrNull()
    if (resumeEpisodeId == null) {
        launchShuffle(context, ids, shuffleKey, resumeEpisodeId = null, resumeStartMs = 0L)
        return
    }
    val resumeStartMs = resume!!.positionTicks / 10_000L
    val dialog =
        MaterialAlertDialogBuilder(context)
            .setTitle(CoreR.string.shuffle_resume_title)
            .setMessage(CoreR.string.shuffle_resume_message)
            .setPositiveButton(CoreR.string.shuffle_resume_episode) { _, _ ->
                launchShuffle(
                    context,
                    ShowShuffleResume.queueForResume(resumeEpisodeId, ids),
                    shuffleKey,
                    resumeEpisodeId,
                    resumeStartMs,
                )
            }
            .setNegativeButton(CoreR.string.shuffle_start_new_episode) { _, _ ->
                store.clearResumePoint(shuffleKey)
                launchShuffle(
                    context,
                    ShowShuffleResume.queueForNewEpisode(resumeEpisodeId, ids),
                    shuffleKey,
                    resumeEpisodeId = null,
                    resumeStartMs = 0L,
                )
            }
            .create()
    dialog.setOnShowListener {
        dialog.getButton(DialogInterface.BUTTON_POSITIVE)?.requestFocus()
    }
    dialog.show()
}

private fun launchShuffle(
    context: Context,
    ids: List<UUID>,
    shuffleKey: String,
    resumeEpisodeId: UUID?,
    resumeStartMs: Long,
) {
    if (ids.isEmpty()) return
    val intent = Intent(context, PlayerActivity::class.java)
    intent.putExtra("itemId", ids.first().toString())
    intent.putExtra("itemKind", BaseItemKind.EPISODE.serialName)
    intent.putExtra("startFromBeginning", resumeStartMs <= 0L)
    intent.putExtra("showShuffle", true)
    intent.putExtra("shuffleKey", shuffleKey)
    intent.putExtra("shuffleResumeMs", resumeStartMs)
    if (resumeEpisodeId != null) {
        intent.putExtra("shuffleResumeEpisodeId", resumeEpisodeId.toString())
    }
    intent.putStringArrayListExtra("shuffleIds", ArrayList(ids.map { it.toString() }))
    context.startActivity(intent)
}
