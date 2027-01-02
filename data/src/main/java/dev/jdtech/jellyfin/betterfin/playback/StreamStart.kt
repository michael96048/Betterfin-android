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
    fun isHls(url: String): Boolean {
        val value = url.lowercase()
        return value.contains(".m3u8") || value.contains("/hls") || value.contains("/hls1/")
    }

    fun allowsStartTimeTicks(url: String): Boolean {
        if (url.isBlank() || isHls(url)) return false
        val value = url.lowercase()
        return value.contains("static=false")
    }

    fun stripStartTimeTicks(url: String): String {
        if (url.isBlank() || !url.contains("StartTimeTicks", ignoreCase = true)) return url
        return rewriteQuery(url) { key, _ -> !key.equals("StartTimeTicks", ignoreCase = true) }
    }

    fun withPlaySessionId(url: String, playSessionId: String?): String {
        if (url.isBlank() || playSessionId.isNullOrBlank()) return url
        val stripped =
            rewriteQuery(url) { key, _ -> !key.equals("PlaySessionId", ignoreCase = true) }
        val separator = if (stripped.contains("?")) "&" else "?"
        return "$stripped${separator}PlaySessionId=$playSessionId"
    }

    fun playerUrl(url: String, playSessionId: String?): String {
        val withoutStart = stripStartTimeTicks(url)
        return withPlaySessionId(withoutStart, playSessionId)
    }

    private fun rewriteQuery(url: String, keep: (String, String) -> Boolean): String {
        val uri = runCatching { URI(url) }.getOrNull() ?: return url.substringBefore("?")
        val kept =
            uri.rawQuery
                ?.split("&")
                ?.filter { it.isNotBlank() }
                ?.mapNotNull { part ->
                    val key = part.substringBefore("=")
                    val value = part.substringAfter("=", "")
                    if (keep(key, value)) part else null
                }
                .orEmpty()
        val base = url.substringBefore("?")
        return if (kept.isEmpty()) base else "$base?${kept.joinToString("&")}"
    }
}
