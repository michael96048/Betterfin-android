package dev.jdtech.jellyfin.betterfin.player

object AudioTrackBadge {
    fun label(language: String?, trackNumber: Int): String {
        val normalized =
            language?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_').orEmpty()
        if (normalized.isBlank() || normalized == "und" || normalized == "unknown") {
            return trackNumber.coerceAtLeast(1).toString()
        }
        return when (normalized) {
            "eng",
            "en" -> "EN"
            "jpn",
            "ja" -> "JP"
            "spa",
            "es" -> "SP"
            "fre",
            "fra",
            "fr" -> "FR"
            "ger",
            "deu",
            "de" -> "DE"
            "ita",
            "it" -> "IT"
            "por",
            "pt" -> "PT"
            "chi",
            "zho",
            "zh" -> "ZH"
            "kor",
            "ko" -> "KO"
            "rus",
            "ru" -> "RU"
            "dut",
            "nld",
            "nl" -> "NL"
            "swe",
            "sv" -> "SV"
            "nor",
            "nob",
            "no" -> "NO"
            "dan",
            "da" -> "DA"
            "fin",
            "fi" -> "FI"
            "pol",
            "pl" -> "PL"
            "tur",
            "tr" -> "TR"
            "ara",
            "ar" -> "AR"
            "hin",
            "hi" -> "HI"
            else ->
                if (normalized.length >= 2) {
                    normalized.take(2).uppercase()
                } else {
                    trackNumber.coerceAtLeast(1).toString()
                }
        }
    }
}
