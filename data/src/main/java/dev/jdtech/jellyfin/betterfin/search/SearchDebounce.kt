package dev.jdtech.jellyfin.betterfin.search

object SearchDebounce {
    const val MIN_QUERY_LENGTH = 2
    const val PAUSE_MS = 300L

    fun shouldSearch(query: String): Boolean = query.trim().length >= MIN_QUERY_LENGTH
}
