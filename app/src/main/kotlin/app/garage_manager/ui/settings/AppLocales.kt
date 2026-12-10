package app.garage_manager.ui.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import app.garage_manager.core.settings.AppLanguage

/** Reads and applies the per-app language. The platform (or AppCompat on Android 12-) persists it, not the app. */
object AppLocales {
    fun current(): AppLanguage = AppLanguage.fromTags(AppCompatDelegate.getApplicationLocales().toLanguageTags())

    /** Applies [language]; the activity is recreated in the new language. */
    fun apply(language: AppLanguage) {
        val locales = language.tag?.let { LocaleListCompat.forLanguageTags(it) } ?: LocaleListCompat.getEmptyLocaleList()
        AppCompatDelegate.setApplicationLocales(locales)
    }
}
