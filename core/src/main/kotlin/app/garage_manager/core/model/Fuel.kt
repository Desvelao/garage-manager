package app.garage_manager.core.model

import app.garage_manager.core.fuel.EnergyUnit
import app.garage_manager.core.fuel.unit
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/**
 * One fill-up or charge. Amounts are exact metric integers whatever the user's unit system: [volumeMl] is thousandths
 * of the [unit] (mL, Wh or g), [pricePerUnitMicro] is millionths of the currency per litre, kWh or kg (fine enough
 * for a price typed per US gallon to come back unchanged), and the total is in minor units. [odometerReadingId] is the
 * odometer reading this fill-up created, kept in step with [date] and [odometerM].
 */
data class FuelRecord(
    val id: String,
    val vehicleId: String,
    val date: LocalDate,
    val odometerM: Long,
    val volumeMl: Long,
    val pricePerUnitMicro: Long,
    val total: Money,
    val fuelType: FuelType? = null,
    val fullTank: Boolean,
    /** The user forgot to log the fill-up before this one: no consumption is measured across the gap. */
    val missedPrevious: Boolean = false,
    val station: String? = null,
    val notes: String? = null,
    val odometerReadingId: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    /** What [volumeMl] and [pricePerUnitMicro] count: follows [fuelType]; no type means a liquid. */
    val unit: EnergyUnit get() = fuelType.unit()

    /** Litres, kWh or kg. */
    val quantity: BigDecimal get() = BigDecimal.valueOf(volumeMl, 3)

    /** Price per litre, kWh or kg in currency units, e.g. 1.559. */
    val pricePerUnit: BigDecimal get() = BigDecimal.valueOf(pricePerUnitMicro, 6)
}
