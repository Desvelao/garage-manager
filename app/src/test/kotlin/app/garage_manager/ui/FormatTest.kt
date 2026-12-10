package app.garage_manager.ui

import app.garage_manager.ui.format.formatDecimal
import app.garage_manager.ui.format.formatPercent
import app.garage_manager.ui.format.formatPricePerUnit
import app.garage_manager.ui.format.shortMonthYear
import java.math.BigDecimal
import java.time.YearMonth
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FormatTest {
    private val en = Locale.forLanguageTag("en")
    private val es = Locale.forLanguageTag("es")

    /** Locales use non-breaking spaces; compare with plain ones. */
    private fun String.plain() = replace(' ', ' ').replace(' ', ' ')

    @Test
    fun percentsHaveOneDecimalInTheLocaleStyle() {
        assertEquals("75.0%", formatPercent(BigDecimal("75.0"), en).plain())
        assertEquals("75,0 %", formatPercent(BigDecimal("75.0"), es).plain())
    }

    @Test
    fun pricesPerLitreAlwaysHaveThreeDecimals() {
        assertEquals("€1.559", formatPricePerUnit(BigDecimal("1.559"), en).plain())
        assertEquals("1,559 €", formatPricePerUnit(BigDecimal("1.559"), es).plain())
        assertEquals("1,500 CHF", formatPricePerUnit(BigDecimal("1.5"), es, "CHF").plain())
    }

    @Test
    fun decimalsUseTheLocaleSeparator() {
        assertEquals("24.50", formatDecimal(BigDecimal("24.5"), en, 2))
        assertEquals("24,50", formatDecimal(BigDecimal("24.5"), es, 2))
    }

    @Test
    fun chartMonthsKeepTheYearsLeadingZero() {
        assertEquals("Jan 05", shortMonthYear(YearMonth.of(2005, 1), en).plain())
        assertEquals("ene 05", shortMonthYear(YearMonth.of(2005, 1), es).plain().replace(".", ""))
    }
}
