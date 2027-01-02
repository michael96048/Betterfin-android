package dev.jdtech.jellyfin.betterfin.playback

import java.net.URI

data class ResolvedPlaybackStream(
    val url: String,
    val directPlay: Boolean,
    val requestStartMs: Long,
    val playSessionId: String,
    val durationMs: Long,
    val container: String,
    val mediaSourceId: String,
)

object StreamStart {
    fun withStartTimeTicks(url: String, startTimeTicks: Long, playSessionId: String?): String {
        if (url.isBlank()) return url
        val uri = runCatching { URI(url) }.getOrNull() ?: return url
        val params = linkedMapOf<String, String>()
        uri.rawQuery
            ?.split("&")
            ?.filter { it.isNotBlank() }
            ?.forEach { part ->
                val key = part.substringBefore("=")
                val value = part.substringAfter("=", "")
                if (
                    !key.equals("StartTimeTicks", ignoreCase = true) &&
                        !key.equals("PlaySessionId", ignoreCase = true)
                ) {
                    params[key] = value
                }
            }
        params["StartTimeTicks"] = startTimeTicks.coerceAtLeast(0L).toString()
        if (!playSessionId.isNullOrBlank()) {
            params["PlaySessionId"] = playSessionId
        }
        val query = params.entries.joinToString("&") { "${it.key}=${it.value}" }
        val base = url.substringBefore("?")
        return "$base?$query"
    }

    fun isHls(url: String): Boolean {
        val value = url.lowercase()
        return value.contains(".m3u8") || value.contains("/hls")
    }
}
