package app.garage_manager.core.model

import java.math.BigDecimal
import java.util.Currency

/** An exact amount in the currency's minor units (cents for EUR). Never a floating-point value. */
data class Money(val minorUnits: Long, val currency: String = DEFAULT_CURRENCY) {

    /** The amount as a decimal, e.g. 12500.50. */
    fun toDecimal(): BigDecimal = BigDecimal.valueOf(minorUnits, fractionDigits(currency))

    companion object {
        const val DEFAULT_CURRENCY = "EUR"

        fun fractionDigits(currency: String): Int = Currency.getInstance(currency).defaultFractionDigits.coerceAtLeast(0)
    }
}
