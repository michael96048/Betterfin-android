package dev.jdtech.jellyfin.betterfin.trial

import dev.jdtech.jellyfin.betterfin.BetterfinConstants
import java.security.MessageDigest

object DeviceHash {
    fun sha256(androidId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes =
            digest.digest(
                "${androidId}:${BetterfinConstants.DEVICE_HASH_SALT}".toByteArray(Charsets.UTF_8),
            )
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
