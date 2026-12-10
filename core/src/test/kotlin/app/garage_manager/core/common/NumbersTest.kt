package app.garage_manager.core.common

import app.garage_manager.core.model.Money
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NumbersTest {
    private fun euros(text: String) = Numbers.parseMoney(text)?.minorUnits

    @Test
    fun plainAndDecimalAmounts() {
        assertEquals(1_250_000, euros("12500"))
        assertEquals(1_250_050, euros("12500.5"))
        assertEquals(1_250_050, euros("12500,50"))
    }

    @Test
    fun spanishAndEnglishGrouping() {
        assertEquals(1_250_050, euros("12.500,50"))
        assertEquals(1_250_050, euros("12,500.50"))
        assertEquals(1_250_000, euros("12.500"))
        assertEquals(1_234_567_800, euros("12.345.678"))
    }

    @Test
    fun currencySymbolAndSpacesAreIgnored() = assertEquals(123_456, euros("€ 1 234,56"))

    @Test
    fun badAmountsAreRejected() {
        listOf("", "abc", "-5", "12,345,6", "1.2.3", "12.50.0", "12,", "12.345,678", "1e5").forEach {
            assertNull(euros(it), "expected '$it' to be rejected")
        }
    }

    @Test
    fun moreDecimalsAreAllowedWhenTheCallerAsks() {
        assertEquals(BigDecimal("1.559"), Numbers.parseDecimal("1.559", maxFractionDigits = 3))
        assertEquals(BigDecimal("1.559"), Numbers.parseDecimal("1,559", maxFractionDigits = 3))
    }

    @Test
    fun wholeNumbersAcceptGrouping() {
        assertEquals(87_412, Numbers.parseWholeNumber("87.412"))
        assertEquals(87_412, Numbers.parseWholeNumber("87,412"))
        assertEquals(0, Numbers.parseWholeNumber("0"))
        assertNull(Numbers.parseWholeNumber("87,5"))
        assertNull(Numbers.parseWholeNumber("99999999999999999999"))
    }

    @Test
    fun moneyKeepsItsCurrency() = assertEquals(Money(500, "EUR"), Numbers.parseMoney("5"))

    @Test
    fun mileageIsCappedAtSevenDigits() {
        assertEquals(9_999_999_000L, Numbers.parseDistance("9.999.999"))
        assertEquals(null, Numbers.parseDistance("10000000"))
        assertEquals(FieldError.KM_TOO_LARGE, Numbers.distanceError("8880234000"))
        assertEquals(FieldError.INVALID_NUMBER, Numbers.distanceError("12a"))
        assertEquals(null, Numbers.distanceError(""))
        assertEquals(null, Numbers.distanceError("88.800"))
    }
}
