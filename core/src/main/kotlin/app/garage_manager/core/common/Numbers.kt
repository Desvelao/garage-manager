package app.garage_manager.core.common

import app.garage_manager.core.model.Money
import app.garage_manager.core.settings.UnitSystem
import java.math.BigDecimal

/**
 * Parsing of typed numbers that accepts both Spanish ("12.500,50") and English ("12,500.50") styles.
 *
 * With both '.' and ',' present, the last one is the decimal separator. With only one kind present, it is a decimal
 * separator when it appears once and is followed by 1..[maxFractionDigits] digits; otherwise it groups thousands
 * (so for euros "12.500" is twelve thousand five hundred, while a price per litre "1.559" is a decimal).
 * Grouped thousands must come in threes. Negative numbers are rejected.
 */
object Numbers {

    fun parseDecimal(text: String, maxFractionDigits: Int): BigDecimal? {
        val s = text.filterNot { it.isWhitespace() || it == '€' }
        if (s.isEmpty() || s.any { it !in '0'..'9' && it != '.' && it != ',' }) return null

        val lastDot = s.lastIndexOf('.')
        val lastComma = s.lastIndexOf(',')
        val decimalIndex = when {
            lastDot >= 0 && lastComma >= 0 -> maxOf(lastDot, lastComma)
            lastDot < 0 && lastComma < 0 -> -1
            else -> {
                val index = maxOf(lastDot, lastComma)
                val separator = s[index]
                val digitsAfter = s.length - index - 1
                if (s.count { it == separator } == 1 && digitsAfter in 1..maxFractionDigits) index else -1
            }
        }

        val integerPart = if (decimalIndex >= 0) s.substring(0, decimalIndex) else s
        val fractionPart = if (decimalIndex >= 0) s.substring(decimalIndex + 1) else ""
        if (decimalIndex >= 0 && (fractionPart.isEmpty() || fractionPart.length > maxFractionDigits)) return null
        if (fractionPart.any { it !in '0'..'9' }) return null

        val groups = integerPart.split('.', ',')
        if (groups.size > 1 && (groups[0].isEmpty() || groups[0].length > 3 || groups.drop(1).any { it.length != 3 })) {
            return null
        }
        val digits = groups.joinToString("")
        if (digits.isEmpty()) return null
        return BigDecimal(if (fractionPart.isEmpty()) digits else "$digits.$fractionPart")
    }

    /** A non-negative whole number, with optional thousands grouping ("87.412" or "87,412"). */
    fun parseWholeNumber(text: String): Long? = try {
        parseDecimal(text, maxFractionDigits = 0)?.longValueExact()
    } catch (_: ArithmeticException) {
        null
    }

    /** The most an odometer can show (seven digits, in km). Larger values are typing mistakes. */
    const val MAX_KM = 9_999_999L

    /** [MAX_KM] in metres, the unit every distance is stored in. */
    const val MAX_METRES = MAX_KM * 1_000L

    /** A mileage typed in [units] (km or miles), as metres: up to [MAX_METRES], or null. */
    fun parseDistance(text: String, units: UnitSystem = UnitSystem.METRIC): Long? =
        parseWholeNumber(text)?.takeIf { it <= MAX_KM }?.let(units::metresFromInput)?.takeIf { it <= MAX_METRES }

    /** Why a typed mileage is not accepted, or null when it is (blank counts as valid: callers check required). */
    fun distanceError(text: String, units: UnitSystem = UnitSystem.METRIC): FieldError? {
        if (text.isBlank()) return null
        val value = parseWholeNumber(text) ?: return FieldError.INVALID_NUMBER
        return if (value > MAX_KM || units.metresFromInput(value) > MAX_METRES) FieldError.KM_TOO_LARGE else null
    }

    /** A stored distance in metres as the whole km or miles to show in [units], for filling a form. */
    fun distanceInputText(metres: Long?, units: UnitSystem): String = metres?.let { units.metresToDisplay(it).toString() }.orEmpty()

    fun parseMoney(text: String, currency: String = Money.DEFAULT_CURRENCY): Money? {
        val digits = Money.fractionDigits(currency)
        val amount = parseDecimal(text, digits) ?: return null
        return try {
            Money(amount.movePointRight(digits).longValueExact(), currency)
        } catch (_: ArithmeticException) {
            null
        }
    }
}
