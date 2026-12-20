package com.thelukez.unsalted.domain.model

/** A language the user can pick for the app. [tag] is a BCP 47 tag; null means follow the system. */
enum class AppLanguage(val tag: String?) {
    System(null),
    EnglishUs("en-US"),
    EnglishUk("en-GB"),
    German("de"),
    French("fr"),
    Spanish("es");

    companion object {
        /**
         * Matches on the language part, so "de-AT" is German. English with region GB is [EnglishUk]; any other
         * English is [EnglishUs]. Unknown or blank is [System].
         */
        fun fromTag(tag: String?): AppLanguage {
            val parts = tag.orEmpty().split('-', '_')
            val language = parts[0].lowercase()
            val region = parts.getOrNull(1)?.uppercase()
            return when (language) {
                "en" -> if (region == "GB") EnglishUk else EnglishUs
                "de" -> German
                "fr" -> French
                "es" -> Spanish
                else -> System
            }
        }
    }
}
