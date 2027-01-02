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
}
