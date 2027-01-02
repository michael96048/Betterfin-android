package dev.jdtech.jellyfin.betterfin.session

object LaunchSession {
    fun savedSessionValid(userId: String?, accessToken: String?): Boolean {
        return !userId.isNullOrBlank() && !accessToken.isNullOrBlank()
    }

    fun shouldShowUserPicker(userId: String?, accessToken: String?): Boolean {
        return !savedSessionValid(userId, accessToken)
    }

    fun shouldRestoreLastUser(signedOut: Boolean, savedUserCount: Int): Boolean {
        return !signedOut && savedUserCount == 1
    }

    fun requiresPassword(accessToken: String?): Boolean {
        return accessToken.isNullOrBlank()
    }

    fun isUnauthorized(error: Throwable?): Boolean {
        var current = error
        while (current != null) {
            if (
                current is org.jellyfin.sdk.api.client.exception.InvalidStatusException &&
                    current.status == 401
            ) {
                return true
            }
            if (current.message?.contains("401") == true) return true
            current = current.cause
        }
        return false
    }
}
