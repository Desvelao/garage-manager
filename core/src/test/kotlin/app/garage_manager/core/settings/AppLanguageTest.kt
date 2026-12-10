package app.garage_manager.core.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class AppLanguageTest {
    @Test
    fun emptyListFollowsTheSystem() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTags(""))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTags(null))
    }

    @Test
    fun shippedLanguagesAreRecognised() {
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTags("en"))
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromTags("es"))
    }

    @Test
    fun regionAndCaseAreIgnored() {
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromTags("es-ES"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTags("EN_gb"))
    }

    @Test
    fun onlyTheFirstLocaleCounts() = assertEquals(AppLanguage.SPANISH, AppLanguage.fromTags("es-MX,en-US"))

    @Test
    fun unshippedLanguageFallsBackToSystem() = assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTags("fr-FR"))

    @Test
    fun everyShippedLanguageRoundTrips() {
        AppLanguage.entries.filter { it.tag != null }.forEach { assertEquals(it, AppLanguage.fromTags(it.tag)) }
    }
}
