package app.garage_manager.core.settings

/**
 * The app's language choice. [SYSTEM] follows the device (falling back to English when the device language is not
 * shipped). The other entries are the shipped languages: keep them in sync with res/xml/locales_config.xml and the
 * values-xx/ folders.
 */
enum class AppLanguage(val tag: String?) {
    SYSTEM(null),
    ENGLISH("en"),
    SPANISH("es"),
    ;

    companion object {
        /**
         * Maps the per-app locale list (comma-separated BCP 47 tags, empty = follow the system) to a choice.
         * Only the first locale's language counts, so "es-ES" is [SPANISH]; an unshipped one is [SYSTEM].
         */
        fun fromTags(tags: String?): AppLanguage {
            val first = tags?.split(',')?.firstOrNull()?.trim().orEmpty()
            if (first.isEmpty()) return SYSTEM
            val language = first.substringBefore('-').substringBefore('_').lowercase()
            return entries.firstOrNull { it.tag == language } ?: SYSTEM
        }
    }
}
