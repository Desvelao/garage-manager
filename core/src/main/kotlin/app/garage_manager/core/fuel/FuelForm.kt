package app.garage_manager.core.fuel

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.Numbers
import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.FuelType
import app.garage_manager.core.model.Money
import app.garage_manager.core.settings.UnitSystem
import java.io.Serializable
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

enum class FuelField { DATE, ODOMETER, QUANTITY, PRICE_PER_UNIT, TOTAL }

/** The exact figures of a fill-up, after the missing one of price and total has been calculated. */
data class FuelFigures(val odometerM: Long, val volumeMl: Long, val pricePerUnitMicro: Long, val total: Money)

/**
 * The fill-up form as typed, in the user's [units] and the [unit] of its fuel type: the odometer in km or miles (stored in metres), the
 * quantity in litres or US gallons (kWh, kg), the price per that unit. The quantity plus either the price or the total
 * are needed; the missing one is calculated (total rounded to the cent). When both are typed, both are kept as given:
 * pumps round differently.
 */
data class FuelForm(
    val date: LocalDate,
    val odometer: String = "",
    val quantity: String = "",
    val pricePerUnit: String = "",
    val total: String = "",
    val fullTank: Boolean = true,
    /** The fill-up before this one was not logged (see FuelRecord.missedPrevious). */
    val missedPrevious: Boolean = false,
    val fuelType: FuelType? = null,
    val station: String = "",
    val notes: String = "",
    val currency: String = Money.DEFAULT_CURRENCY,
    val units: UnitSystem = UnitSystem.METRIC,
) : Serializable {
    val unit: EnergyUnit get() = fuelType.unit()

    fun validate(today: LocalDate): Map<FuelField, FieldError> = buildMap {
        if (date.isAfter(today)) put(FuelField.DATE, FieldError.DATE_IN_FUTURE)

        when {
            odometer.isBlank() -> put(FuelField.ODOMETER, FieldError.REQUIRED)
            Numbers.distanceError(odometer, units) != null -> put(FuelField.ODOMETER, checkNotNull(Numbers.distanceError(odometer, units)))
        }

        val volume = quantityValue()
        when {
            quantity.isBlank() -> put(FuelField.QUANTITY, FieldError.REQUIRED)
            volume == null -> put(FuelField.QUANTITY, FieldError.INVALID_DECIMAL)
            volume.signum() == 0 -> put(FuelField.QUANTITY, FieldError.MUST_BE_POSITIVE)
        }

        if (pricePerUnit.isNotBlank()) {
            val price = priceValue()
            when {
                price == null -> put(FuelField.PRICE_PER_UNIT, FieldError.INVALID_DECIMAL)
                price.signum() == 0 -> put(FuelField.PRICE_PER_UNIT, FieldError.MUST_BE_POSITIVE)
            }
        }
        if (total.isNotBlank()) {
            val amount = totalValue()
            when {
                amount == null -> put(FuelField.TOTAL, FieldError.INVALID_AMOUNT)
                amount.minorUnits == 0L -> put(FuelField.TOTAL, FieldError.MUST_BE_POSITIVE)
            }
        }
        if (pricePerUnit.isBlank() && total.isBlank()) put(FuelField.PRICE_PER_UNIT, FieldError.PRICE_OR_TOTAL_REQUIRED)
    }

    /** The figures, stored metric, or null while the form is incomplete or invalid. */
    fun figures(): FuelFigures? {
        val metres = Numbers.parseDistance(odometer, units) ?: return null
        val volume = quantityValue()?.takeIf { it.signum() > 0 } ?: return null
        val volumeMl = unit.milliFromInput(volume, units)
        if (volumeMl <= 0) return null
        val price = pricePerUnit.takeIf { it.isNotBlank() }?.let { priceValue() ?: return null }
        val amount = total.takeIf { it.isNotBlank() }?.let { totalValue() ?: return null }
        val digits = Money.fractionDigits(currency)

        val priceMicro: Long
        val totalMoney: Money
        when {
            price != null && amount != null -> {
                priceMicro = unit.priceMicroFromInput(price, units)
                totalMoney = amount
            }
            price != null -> {
                priceMicro = unit.priceMicroFromInput(price, units)
                val cost = volume.multiply(price).setScale(digits, RoundingMode.HALF_UP)
                totalMoney = Money(cost.movePointRight(digits).longValueExact(), currency)
            }
            amount != null -> {
                totalMoney = amount
                // Per canonical unit (litre, kWh, kg), to the millionth.
                priceMicro = amount.toDecimal().movePointRight(9).divide(BigDecimal.valueOf(volumeMl), 0, RoundingMode.HALF_UP)
                    .longValueExact()
            }
            else -> return null
        }
        if (priceMicro <= 0 || totalMoney.minorUnits <= 0) return null
        return FuelFigures(metres, volumeMl, priceMicro, totalMoney)
    }

    /** The total to show while typing: the typed one, or the one calculated from quantity and price. */
    fun previewTotal(): Money? = if (total.isNotBlank()) totalValue() else figures()?.total

    /** The price per display unit to show while typing: the typed one, or the one calculated from quantity and total. */
    fun previewPricePerUnit(): BigDecimal? =
        if (pricePerUnit.isNotBlank()) priceValue() else figures()?.let { unit.priceMicroToDisplay(it.pricePerUnitMicro, units) }

    private fun quantityValue() = Numbers.parseDecimal(quantity, maxFractionDigits = 3)
    private fun priceValue() = Numbers.parseDecimal(pricePerUnit, maxFractionDigits = 3)
    private fun totalValue() = Numbers.parseMoney(total, currency)

    companion object {
        /** The form for editing a saved fill-up, in the user's [units]. */
        fun from(record: FuelRecord, units: UnitSystem = UnitSystem.METRIC) = FuelForm(
            date = record.date,
            odometer = units.metresToDisplay(record.odometerM).toString(),
            quantity = record.unit.milliToDisplay(record.volumeMl, units).stripTrailingZeros().toPlainString(),
            pricePerUnit = record.unit.priceMicroToDisplay(record.pricePerUnitMicro, units).stripTrailingZeros().toPlainString(),
            total = record.total.toDecimal().toPlainString(),
            fullTank = record.fullTank,
            missedPrevious = record.missedPrevious,
            fuelType = record.fuelType,
            station = record.station.orEmpty(),
            notes = record.notes.orEmpty(),
            currency = record.total.currency,
            units = units,
        )
    }
}
