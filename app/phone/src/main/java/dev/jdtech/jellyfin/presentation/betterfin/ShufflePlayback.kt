package dev.jdtech.jellyfin.presentation.betterfin

import android.content.Context
import android.content.Intent
import dev.jdtech.jellyfin.PlayerActivity
import java.util.UUID
import org.jellyfin.sdk.model.api.BaseItemKind

fun startShufflePlayback(context: Context, ids: List<UUID>) {
    if (ids.isEmpty()) return
    val intent = Intent(context, PlayerActivity::class.java)
    intent.putExtra("itemId", ids.first().toString())
    intent.putExtra("itemKind", BaseItemKind.EPISODE.serialName)
    intent.putExtra("startFromBeginning", true)
    intent.putExtra("showShuffle", true)
    intent.putStringArrayListExtra("shuffleIds", ArrayList(ids.map { it.toString() }))
    context.startActivity(intent)
}
