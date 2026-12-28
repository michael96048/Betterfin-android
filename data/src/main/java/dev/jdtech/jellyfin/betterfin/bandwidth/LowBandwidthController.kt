package dev.jdtech.jellyfin.betterfin.bandwidth

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dev.jdtech.jellyfin.settings.domain.AppPreferences

object LowBandwidthController {
    fun refresh(context: Context, appPreferences: AppPreferences) {
        val manual = appPreferences.getValue(appPreferences.lowBandwidthMode)
        val cellularPref = appPreferences.getValue(appPreferences.lowBandwidthCellular)
        val cellular = cellularPref && isCellularOrMetered(context)
        LowBandwidthStore.active = manual || cellular
        LowBandwidthStore.maxBitrateBps =
            appPreferences.getValue(appPreferences.lowBandwidthBitrate)?.toIntOrNull() ?: 1_500_000
    }

    fun isCellularOrMetered(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        val cellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        return cellular || metered
    }
}
