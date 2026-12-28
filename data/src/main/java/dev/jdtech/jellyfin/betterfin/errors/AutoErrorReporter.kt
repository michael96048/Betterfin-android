package dev.jdtech.jellyfin.betterfin.errors

import dev.jdtech.jellyfin.betterfin.BetterfinConstants
import dev.jdtech.jellyfin.betterfin.api.BetterfinApiClient
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

class AutoErrorReporter(
    private val api: BetterfinApiClient,
    private val appPreferences: AppPreferences,
) {
    private val recent = LinkedHashMap<String, Long>()
    private val scope = CoroutineScope(Dispatchers.IO)

    fun report(throwable: Throwable) {
        if (!appPreferences.getValue(appPreferences.autoSendErrorReports)) return
        val summary = ErrorReportSanitizer.summary(throwable)
        val key = summary.take(120)
        val now = System.currentTimeMillis()
        synchronized(recent) {
            recent.entries.removeIf { now - it.value > WINDOW_MS }
            if (recent.containsKey(key)) return
            if (recent.size >= MAX_PER_WINDOW) return
            recent[key] = now
        }
        scope.launch {
            val payload =
                JSONObject()
                    .put("type", "bug")
                    .put("platform", BetterfinConstants.PLATFORM)
                    .put("app_version", "v${BetterfinConstants.VERSION_NAME}")
                    .put("appVersion", "v${BetterfinConstants.VERSION_NAME}")
                    .put("message", summary)
                    .put("version", BetterfinConstants.VERSION_NAME)
            api.submitErrorReport(payload)
        }
    }

    companion object {
        private const val WINDOW_MS = 15 * 60 * 1000L
        private const val MAX_PER_WINDOW = 5
    }
}
