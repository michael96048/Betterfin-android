package dev.jdtech.jellyfin.betterfin.status

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class LoadStatusState(
    val indexRunning: Boolean = false,
    val indexDone: Int = 0,
    val indexTotal: Int = 0,
    val indexStartedAtMs: Long = 0L,
    val indexError: Boolean = false,
    val homeTasks: List<String> = emptyList(),
    val waitingSinceMs: Long = 0L,
    val serverSlow: Boolean = false,
    val libraryBannerGeneration: Int = 0,
) {
    val busy: Boolean
        get() = indexRunning || homeTasks.isNotEmpty()

    fun spinnerVisible(nowMs: Long, capMs: Long = SPINNER_CAP_MS): Boolean {
        if (!busy) return false
        if (waitingSinceMs <= 0L) return true
        return nowMs - waitingSinceMs < capMs
    }

    companion object {
        const val SPINNER_CAP_MS = 15_000L
    }
}

object LoadStatus {
    private val _state = MutableStateFlow(LoadStatusState())
    val state = _state.asStateFlow()
    var shownLibraryBannerGeneration: Int = 0
        private set

    fun markLibraryBannerShown(generation: Int) {
        if (generation > shownLibraryBannerGeneration) shownLibraryBannerGeneration = generation
    }

    fun indexStarted(
        nowMs: Long = System.currentTimeMillis(),
        announceLibrarySetup: Boolean = true,
    ) {
        _state.update {
            it.copy(
                indexRunning = true,
                indexDone = 0,
                indexTotal = 0,
                indexStartedAtMs = nowMs,
                indexError = false,
                waitingSinceMs = nowMs,
                serverSlow = false,
                libraryBannerGeneration =
                    if (announceLibrarySetup) it.libraryBannerGeneration + 1
                    else it.libraryBannerGeneration,
            )
        }
    }

    fun announceLibrarySetup() {
        _state.update { it.copy(libraryBannerGeneration = it.libraryBannerGeneration + 1) }
    }

    fun indexProgress(done: Int, total: Int, nowMs: Long = System.currentTimeMillis()) {
        _state.update {
            it.copy(
                indexRunning = true,
                indexDone = done.coerceAtLeast(0),
                indexTotal = total.coerceAtLeast(0),
                waitingSinceMs = nowMs,
                serverSlow = false,
            )
        }
    }

    fun indexFinished(failed: Boolean = false) {
        _state.update {
            it.copy(
                indexRunning = false,
                indexError = failed,
                waitingSinceMs = if (it.homeTasks.isEmpty()) 0L else it.waitingSinceMs,
                serverSlow = failed,
            )
        }
    }

    fun homeStarted(task: String, nowMs: Long = System.currentTimeMillis()) {
        _state.update {
            val tasks = if (task in it.homeTasks) it.homeTasks else it.homeTasks + task
            it.copy(homeTasks = tasks, waitingSinceMs = nowMs, serverSlow = false)
        }
    }

    fun homeFinished(task: String, failed: Boolean = false) {
        _state.update {
            val tasks = it.homeTasks - task
            it.copy(
                homeTasks = tasks,
                waitingSinceMs = if (tasks.isEmpty() && !it.indexRunning) 0L else it.waitingSinceMs,
                serverSlow = it.serverSlow || failed,
            )
        }
    }

    fun noteWaiting(nowMs: Long = System.currentTimeMillis()) {
        _state.update { if (it.waitingSinceMs == 0L) it.copy(waitingSinceMs = nowMs) else it }
    }

    fun clearHomeTasks() {
        _state.update {
            it.copy(
                homeTasks = emptyList(),
                waitingSinceMs = if (it.indexRunning) it.waitingSinceMs else 0L,
            )
        }
    }
}

object LoadStatusText {
    fun lines(state: LoadStatusState, nowMs: Long): List<String> {
        val lines = mutableListOf<String>()
        if (state.indexRunning) {
            lines += indexLine(state, nowMs)
        } else if (state.indexError) {
            lines += "The title list could not be updated. The server may be slow or unreachable."
        }
        state.homeTasks.forEach { lines += it }
        val waitedMs = if (state.waitingSinceMs > 0L) nowMs - state.waitingSinceMs else 0L
        if (state.busy && waitedMs >= 8_000L) {
            lines += "Waiting for server response (${waitedMs / 1000} s)"
        }
        if (state.serverSlow && !state.indexError) {
            lines += "The server is slow or unreachable."
        }
        if (lines.isEmpty()) lines += "Nothing is loading right now."
        return lines
    }

    private fun indexLine(state: LoadStatusState, nowMs: Long): String {
        val done = formatCount(state.indexDone)
        val progress =
            if (state.indexTotal > 0) {
                "$done of ${formatCount(state.indexTotal)} titles"
            } else if (state.indexDone > 0) {
                "$done titles"
            } else {
                "starting"
            }
        val eta = etaSeconds(state, nowMs)
        val etaText = if (eta != null) " (about ${eta} s left)" else ""
        return "Building your title list for fast search: $progress$etaText"
    }

    fun etaSeconds(state: LoadStatusState, nowMs: Long): Int? {
        if (!state.indexRunning || state.indexDone <= 0 || state.indexTotal <= state.indexDone) {
            return null
        }
        val elapsed = (nowMs - state.indexStartedAtMs).coerceAtLeast(1L)
        val remaining = state.indexTotal - state.indexDone
        return ((remaining * elapsed) / state.indexDone / 1000L).toInt().coerceAtLeast(1)
    }

    private fun formatCount(value: Int): String = "%,d".format(value)
}
