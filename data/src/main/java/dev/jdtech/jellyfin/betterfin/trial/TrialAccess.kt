package dev.jdtech.jellyfin.betterfin.trial

sealed class TrialAccess {
    data object Unlocked : TrialAccess()

    data class Active(val daysRemaining: Int) : TrialAccess()

    data object Expired : TrialAccess()
}
