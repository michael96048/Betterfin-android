package dev.jdtech.jellyfin.setup.presentation.users

sealed interface UsersEvent {
    data object NavigateToHome : UsersEvent

    data class NavigateToLogin(val username: String) : UsersEvent
}
