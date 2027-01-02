package dev.jdtech.jellyfin.betterfin.prefs

import android.content.Context
import android.content.SharedPreferences
import dev.jdtech.jellyfin.betterfin.home.HomeRowCatalog
import dev.jdtech.jellyfin.betterfin.home.HomeRowPreference
import dev.jdtech.jellyfin.betterfin.profile.ProfilePinHasher
import dev.jdtech.jellyfin.betterfin.trial.DeviceHash
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class BetterfinLocalStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val appContext = context.applicationContext

    fun lastShuffledEpochSeconds(episodeId: String): Long = prefs.getLong(shuffleKey(episodeId), 0L)

    fun markShuffled(episodeId: String, epochSeconds: Long = System.currentTimeMillis() / 1000L) {
        if (episodeId.isBlank()) return
        prefs.edit().putLong(shuffleKey(episodeId), epochSeconds).apply()
    }

    fun isWatchingUpgrade(itemId: String): Boolean = upgradeWatchIds().contains(itemId.lowercase())

    fun watchUpgrade(itemId: String) {
        val next = upgradeWatchIds().toMutableSet()
        next += itemId.lowercase()
        prefs.edit().putStringSet(KEY_UPGRADE_WATCH, next).apply()
    }

    fun removeUpgradeWatch(itemId: String) {
        val next = upgradeWatchIds().toMutableSet()
        next -= itemId.lowercase()
        prefs.edit().putStringSet(KEY_UPGRADE_WATCH, next).apply()
    }

    fun upgradeWatchIds(): Set<String> = prefs.getStringSet(KEY_UPGRADE_WATCH, emptySet()).orEmpty()

    fun signedOut(): Boolean = prefs.getBoolean(KEY_SIGNED_OUT, false)

    fun setSignedOut(signedOut: Boolean) {
        prefs.edit().putBoolean(KEY_SIGNED_OUT, signedOut).apply()
    }

    fun observeSignedOut(): Flow<Boolean> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_SIGNED_OUT) trySend(signedOut())
        }
        trySend(signedOut())
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun whoWatchingEnabled(): Boolean = prefs.getBoolean(KEY_WHO_WATCHING, true)

    fun setWhoWatchingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WHO_WATCHING, enabled).apply()
    }

    fun pinHash(userId: String): String? = prefs.getString(pinKey(userId), null)

    fun setPin(userId: String, pin: String?) {
        prefs
            .edit()
            .apply {
                if (pin.isNullOrBlank()) remove(pinKey(userId))
                else putString(pinKey(userId), ProfilePinHasher.hash(userId, pin))
            }
            .apply()
    }

    fun hasPin(userId: String): Boolean = !pinHash(userId).isNullOrBlank()

    fun pinMatches(userId: String, pin: String): Boolean =
        ProfilePinHasher.matches(userId, pin, pinHash(userId))

    fun homeRows(): List<HomeRowPreference> =
        HomeRowCatalog.decode(prefs.getString(KEY_HOME_ROWS, null))

    fun setHomeRows(rows: List<HomeRowPreference>) {
        prefs.edit().putString(KEY_HOME_ROWS, HomeRowCatalog.encode(rows)).apply()
    }

    fun isLocallyUnlocked(): Boolean = prefs.getBoolean(KEY_UNLOCKED, false)

    fun markUnlocked() {
        prefs.edit().putBoolean(KEY_UNLOCKED, true).apply()
    }

    fun firstLaunchEpochMs(): Long {
        val existing = prefs.getLong(KEY_FIRST_LAUNCH, 0L)
        if (existing > 0L) return existing
        val now = System.currentTimeMillis()
        prefs.edit().putLong(KEY_FIRST_LAUNCH, now).apply()
        return now
    }

    fun localDaysRemaining(nowMs: Long = System.currentTimeMillis()): Int {
        val elapsedDays = ((nowMs - firstLaunchEpochMs()) / 86_400_000L).toInt()
        return (dev.jdtech.jellyfin.betterfin.BetterfinConstants.TRIAL_DAYS - elapsedDays)
            .coerceAtLeast(0)
    }

    fun localTrialActive(nowMs: Long = System.currentTimeMillis()): Boolean =
        localDaysRemaining(nowMs) > 0

    @android.annotation.SuppressLint("HardwareIds")
    fun deviceHash(): String {
        val androidId =
            android.provider.Settings.Secure.getString(
                    appContext.contentResolver,
                    android.provider.Settings.Secure.ANDROID_ID,
                )
                .orEmpty()
        return DeviceHash.sha256(androidId)
    }

    fun lastCrashSummary(): String? = prefs.getString(KEY_LAST_CRASH, null)

    fun setLastCrashSummary(summary: String?) {
        prefs
            .edit()
            .apply {
                if (summary.isNullOrBlank()) remove(KEY_LAST_CRASH)
                else putString(KEY_LAST_CRASH, summary)
            }
            .apply()
    }

    fun localShowPlaylistIds(playlistId: String): List<String> =
        prefs
            .getString(showPlaylistKey(playlistId), null)
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()

    fun setLocalShowPlaylistIds(playlistId: String, ids: List<String>) {
        prefs.edit().putString(showPlaylistKey(playlistId), ids.joinToString(",")).apply()
    }

    fun localPinnedPlaylistIds(): List<String> =
        prefs
            .getString(KEY_PINNED_PLAYLISTS, null)
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()

    fun setLocalPinnedPlaylistIds(ids: List<String>) {
        prefs.edit().putString(KEY_PINNED_PLAYLISTS, ids.joinToString(",")).apply()
    }

    fun continueWatchingSnapshot(serverId: String, userId: String): String? =
        prefs.getString(continueWatchingKey(serverId, userId), null)

    fun setContinueWatchingSnapshot(serverId: String, userId: String, json: String) {
        prefs.edit().putString(continueWatchingKey(serverId, userId), json).apply()
    }

    fun recommendedSnapshot(serverId: String, userId: String): String? =
        prefs.getString(recommendedSnapshotKey(serverId, userId), null)

    fun setRecommendedSnapshot(serverId: String, userId: String, json: String) {
        prefs
            .edit()
            .putString(recommendedSnapshotKey(serverId, userId), json)
            .putLong(recommendedAtKey(serverId, userId), System.currentTimeMillis())
            .apply()
    }

    fun cachedRecommendedIds(serverId: String, userId: String): List<String> =
        prefs
            .getString(recommendedIdsKey(serverId, userId), null)
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()

    fun cachedRecommendedAt(serverId: String, userId: String): Long =
        prefs.getLong(recommendedAtKey(serverId, userId), 0L)

    fun recommendedCacheFresh(
        serverId: String,
        userId: String,
        nowMs: Long = System.currentTimeMillis(),
        ttlMs: Long = 30 * 60 * 1000L,
    ): Boolean {
        val cachedAt = cachedRecommendedAt(serverId, userId)
        val hasSnapshot = !recommendedSnapshot(serverId, userId).isNullOrBlank()
        return cachedAt > 0L &&
            nowMs - cachedAt < ttlMs &&
            (hasSnapshot || cachedRecommendedIds(serverId, userId).isNotEmpty())
    }

    fun setCachedRecommended(serverId: String, userId: String, ids: List<String>) {
        prefs
            .edit()
            .putString(recommendedIdsKey(serverId, userId), ids.joinToString(","))
            .putLong(recommendedAtKey(serverId, userId), System.currentTimeMillis())
            .apply()
    }

    fun removeCachedRecommendedId(serverId: String, userId: String, itemId: String) {
        val next = cachedRecommendedIds(serverId, userId).filterNot { it.equals(itemId, true) }
        prefs.edit().putString(recommendedIdsKey(serverId, userId), next.joinToString(",")).apply()
    }

    fun pendingWatchedIds(): Set<String> =
        prefs.getStringSet(KEY_PENDING_WATCHED, emptySet()).orEmpty()

    fun addPendingWatched(itemId: String) {
        val next = pendingWatchedIds().toMutableSet()
        next += itemId.lowercase()
        prefs.edit().putStringSet(KEY_PENDING_WATCHED, next).apply()
    }

    fun removePendingWatched(itemId: String) {
        val next = pendingWatchedIds().toMutableSet()
        next -= itemId.lowercase()
        prefs.edit().putStringSet(KEY_PENDING_WATCHED, next).apply()
    }

    companion object {
        const val PREFS_NAME = "betterfin_local"
        private const val KEY_UPGRADE_WATCH = "upgrade_watch"
        private const val KEY_WHO_WATCHING = "who_watching"
        private const val KEY_HOME_ROWS = "home_rows"
        private const val KEY_UNLOCKED = "unlocked"
        private const val KEY_FIRST_LAUNCH = "first_launch_ms"
        private const val KEY_LAST_CRASH = "last_crash"
        private const val KEY_PINNED_PLAYLISTS = "pinned_playlists"
        private const val KEY_PENDING_WATCHED = "pending_watched"
        private const val KEY_SIGNED_OUT = "signed_out"

        private fun shuffleKey(episodeId: String) = "shuffle_${episodeId.lowercase()}"

        private fun pinKey(userId: String) = "pin_$userId"

        private fun showPlaylistKey(playlistId: String) = "show_playlist_$playlistId"

        private fun recommendedIdsKey(serverId: String, userId: String) =
            "recommended_ids_${serverId}_$userId"

        private fun recommendedAtKey(serverId: String, userId: String) =
            "recommended_at_${serverId}_$userId"

        private fun continueWatchingKey(serverId: String, userId: String) =
            "continue_watching_${serverId}_$userId"

        private fun recommendedSnapshotKey(serverId: String, userId: String) =
            "recommended_snapshot_${serverId}_$userId"
    }
}
