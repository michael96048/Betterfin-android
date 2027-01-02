package dev.jdtech.jellyfin.betterfin.server

object ServerDisplayName {
    fun choose(publicName: String?, savedName: String?): String {
        val reported = publicName?.trim().orEmpty()
        val saved = savedName?.trim().orEmpty()
        val chosen = reported.ifBlank { saved }
        if (chosen.isBlank() || looksLikeAddress(chosen)) {
            return if (saved.isNotBlank() && !looksLikeAddress(saved)) saved else ""
        }
        return chosen
    }

    fun looksLikeAddress(value: String): Boolean {
        val text = value.trim().lowercase()
        if (text.isEmpty()) return false
        if (text.contains("://") || text.contains("/") || text.contains(" ")) {
            return text.contains("://") || text.contains("/")
        }
        if (IPV4.matches(text)) return true
        return text.contains('.')
    }

    private val IPV4 = Regex("""^\d{1,3}(\.\d{1,3}){3}(:\d+)?$""")
}
