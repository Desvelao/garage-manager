package app.garage_manager.core.settings

/** The user's theme choice. Default is [SYSTEM]: follow the device's dark/light setting. */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    ;

    /** Whether the dark theme applies, given whether the system is currently dark. */
    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        val DEFAULT = SYSTEM

        /** Reads a stored value; anything missing or unknown falls back to [DEFAULT]. */
        fun fromStorage(value: String?): ThemeMode = entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}
