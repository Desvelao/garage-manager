package app.garage_manager.notify

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.garage_manager.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class NotificationsLocaleTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    @Config(sdk = [32], qualifiers = "en")
    fun theStoredLanguageIsUsedOnAndroid12() {
        val localized = Notifications.localized(context, "es")
        assertEquals("Seguro", localized.getString(R.string.deadline_insurance))
        assertEquals("es", localized.resources.configuration.locales[0].language)
    }

    @Test
    @Config(sdk = [32])
    fun withoutAChoiceTheSystemLanguageIsKept() {
        assertSame(context, Notifications.localized(context, null))
    }
}
