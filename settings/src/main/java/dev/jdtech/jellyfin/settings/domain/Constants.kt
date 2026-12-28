package dev.jdtech.jellyfin.settings.domain

object Constants {
    // Player - Media Segments
    object PlayerMediaSegmentsAutoSkip {
        const val ALWAYS = "always"
        const val PIP = "pip"
    }

    // Network
    const val NETWORK_DEFAULT_REQUEST_TIMEOUT = 60_000L
    const val NETWORK_DEFAULT_CONNECT_TIMEOUT = 30_000L
    const val NETWORK_DEFAULT_SOCKET_TIMEOUT = 45_000L
}
