package app.garage_manager.core.fuel

import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.Money
import app.garage_manager.core.settings.UnitSystem
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/**
 * What can honestly be said about one fill-up's consumption (full-to-full method).
 *
 * Consumption is only measured between two full tanks (or full charges) of the same [EnergyUnit]: the quantity of every
 * fill after the first full one, up to and including the next full one, over the distance between the two. A plug-in
 * hybrid's charges and fills form two separate chains. Anything else is reported as not (yet) measurable, never as a
 * number.
 */
sealed interface Consumption {
    /**
     * A full tank closing a stretch that began with a full tank: [quantityMilli] (mL, Wh or g) used over [distanceM].
     * Raw totals, so the UI can show L/100 km, mpg or kWh/100 mi (see [EnergyUnit.consumption]).
     */
    data class Measured(val quantityMilli: Long, val distanceM: Long, val unit: EnergyUnit) : Consumption {
        /** In the display form of [units]: L/100 km, mpg, kWh/100 km... */
        fun value(units: UnitSystem = UnitSystem.METRIC): BigDecimal = checkNotNull(unit.consumption(quantityMilli, distanceM, units))
    }

    /** A partial fill inside a stretch that a later full tank has closed: counted in that measurement. */
    data object CountedInNextFullTank : Consumption

    /** A partial fill with no full tank after it yet. */
    data object WaitingForFullTank : Consumption

    /** Before the first full tank: there is no starting point to measure from. */
    data object NoStartingPoint : Consumption

    /** The stretch has no positive distance (odometer values out of order): not measurable. */
    data object InvalidDistance : Consumption

    /** A fill-up was not logged before this one (or before the full tank closing this stretch): not measurable. */
    data object MissedFillUp : Consumption
}

/** The figures of one energy unit's fill-ups. */
data class UnitFigures(
    /** Quantity (thousandths: mL, Wh, g) over the measured stretches. */
    val measuredQuantityMilli: Long,
    val measuredDistanceM: Long,
    /**
     * This energy's cost per km over its measured stretches paid entirely in the summary's currency, in currency units
     * with six decimals, rounded only for display (e.g. 0.087123). Stretches with a fill-up in another currency are left out, so amounts are never mixed.
     */
    val costPerKm: BigDecimal?,
    /** Per litre, kWh or kg with six decimals (so a per-gallon price converts back exactly), quantity-weighted over the fill-ups paid in the summary's currency. */
    val averagePricePerUnit: BigDecimal?,
) {
    /** True when at least one stretch was measured. */
    val measured: Boolean get() = measuredDistanceM > 0

    /** The average consumption over the measured stretches in [units]' display form, or null when none is complete. */
    fun average(unit: EnergyUnit, units: UnitSystem = UnitSystem.METRIC): BigDecimal? =
        unit.consumption(measuredQuantityMilli, measuredDistanceM, units)
}

data class FuelSummary(
    val consumption: Map<String, Consumption>,
    /** One entry per unit that has fill-ups, in [EnergyUnit] order. */
    val byUnit: Map<EnergyUnit, UnitFigures>,
    /** The unit to headline: the preferred one when it has been measured, else the first measured, else the first. */
    val primary: EnergyUnit?,
) {
    /** [unit]'s measured stretches added up into one, or null when none is complete. */
    fun measured(unit: EnergyUnit): Consumption.Measured? =
        byUnit[unit]?.takeIf { it.measured }?.let { Consumption.Measured(it.measuredQuantityMilli, it.measuredDistanceM, unit) }

    /** The headline unit's average, or null when it has no complete stretch. */
    val primaryAverage: Consumption.Measured? get() = primary?.let(::measured)

    /** Fuel cost per km over all energies: each pays for the same kilometres, so their costs per km add up. */
    val costPerKm: BigDecimal?
        get() = byUnit.values.mapNotNull { it.costPerKm }.takeIf { it.isNotEmpty() }?.reduce(BigDecimal::add)
}

object FuelStats {

    private val ORDER = compareBy<FuelRecord>({ it.odometerM }, { it.date }, { it.createdAt })

    /**
     * Costs are only taken from fill-ups paid in [currency]; consumption uses every fill-up. [preferred] is the unit to
     * headline (the vehicle's usual energy).
     */
    fun summarize(
        records: List<FuelRecord>,
        currency: String = Money.DEFAULT_CURRENCY,
        preferred: EnergyUnit? = null,
    ): FuelSummary {
        val result = HashMap<String, Consumption>()
        val byUnit = sortedMapOf<EnergyUnit, UnitFigures>()
        records.groupBy { it.unit }.forEach { (unit, list) -> byUnit[unit] = chain(unit, list, currency, result) }
        val primary = preferred?.takeIf { byUnit[it]?.measured == true }
            ?: byUnit.entries.firstOrNull { it.value.measured }?.key
            ?: preferred?.takeIf { it in byUnit }
            ?: byUnit.keys.firstOrNull()
        return FuelSummary(result, LinkedHashMap(byUnit), primary)
    }

    /** One unit's full-to-full chain: fills [result] and returns its figures. */
    private fun chain(unit: EnergyUnit, records: List<FuelRecord>, currency: String, result: MutableMap<String, Consumption>): UnitFigures {
        var lastFull: FuelRecord? = null
        val open = mutableListOf<FuelRecord>()
        var measuredMilli = 0L
        var measuredCost = 0L
        var measuredM = 0L
        var costedM = 0L

        for (record in records.sortedWith(ORDER)) {
            if (record.missedPrevious) {
                // The chain is broken: nothing since the last full tank can be measured. A full tank here starts a
                // new stretch; a partial fill leaves the next full tank as the new starting point.
                open.forEach { result[it.id] = Consumption.MissedFillUp }
                open.clear()
                result[record.id] = Consumption.MissedFillUp
                lastFull = if (record.fullTank) record else null
                continue
            }
            val start = lastFull
            if (start == null) {
                result[record.id] = Consumption.NoStartingPoint
                if (record.fullTank) lastFull = record
                continue
            }
            open += record
            if (!record.fullTank) {
                result[record.id] = Consumption.WaitingForFullTank
                continue
            }
            val distance = record.odometerM - start.odometerM
            if (distance > 0) {
                val milli = open.sumOf { it.volumeMl }
                result[record.id] = Consumption.Measured(milli, distance, unit)
                open.dropLast(1).forEach { result[it.id] = Consumption.CountedInNextFullTank }
                measuredMilli += milli
                measuredM += distance
                if (open.all { it.total.currency == currency }) {
                    measuredCost += open.sumOf { it.total.minorUnits }
                    costedM += distance
                }
            } else {
                open.forEach { result[it.id] = Consumption.InvalidDistance }
            }
            open.clear()
            lastFull = record
        }

        val priced = records.filter { it.total.currency == currency }
        val totalMilli = priced.sumOf { it.volumeMl }
        val totalCost = priced.sumOf { it.total.minorUnits }
        return UnitFigures(
            measuredQuantityMilli = measuredMilli,
            measuredDistanceM = measuredM,
            costPerKm = if (costedM > 0) {
                Money(measuredCost, currency).toDecimal().movePointRight(3).divide(BigDecimal.valueOf(costedM), 6, RoundingMode.HALF_UP)
            } else {
                null
            },
            averagePricePerUnit = if (totalMilli > 0) {
                Money(totalCost, currency).toDecimal().divide(BigDecimal.valueOf(totalMilli, 3), 6, RoundingMode.HALF_UP)
            } else {
                null
            },
        )
    }

    /**
     * One point per measured stretch, by unit and in odometer order: the date of the full tank that closed it and the
     * stretch.
     */
    fun consumptionPoints(records: List<FuelRecord>): Map<EnergyUnit, List<Pair<LocalDate, Consumption.Measured>>> {
        val summary = summarize(records)
        return records.sortedWith(ORDER)
            .mapNotNull { r -> (summary.consumption[r.id] as? Consumption.Measured)?.let { r.date to it } }
            .groupBy { it.second.unit }
            .toSortedMap()
    }

    /** Total spent on fill-ups dated from [from] to [to], both included. */
    fun spent(records: List<FuelRecord>, from: LocalDate, to: LocalDate, currency: String = Money.DEFAULT_CURRENCY): Money =
        Money(
            records.filter { !it.date.isBefore(from) && !it.date.isAfter(to) && it.total.currency == currency }
                .sumOf { it.total.minorUnits },
            currency,
        )
}
