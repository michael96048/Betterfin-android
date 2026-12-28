package dev.jdtech.jellyfin.betterfin.trial

/**
 * Placeholder for Google Play Billing in v1.0.0. The beta unlocks through the 7-day trial and
 * Friends & Family codes only.
 */
object PlayBillingHook {
    const val PRODUCT_ID = "betterfin_unlock"

    fun isPlayBillingAvailable(): Boolean = false

    fun isPurchased(): Boolean = false
}
