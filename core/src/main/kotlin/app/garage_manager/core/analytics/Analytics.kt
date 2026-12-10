package app.garage_manager.core.analytics

import app.garage_manager.core.dashboard.GarageData
import app.garage_manager.core.expense.CategoryTotal
import app.garage_manager.core.expense.CostEntry
import app.garage_manager.core.expense.ExpenseStats
import app.garage_manager.core.fuel.Consumption
import app.garage_manager.core.fuel.EnergyUnit
import app.garage_manager.core.fuel.FuelStats
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.VehicleSummary
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

/** A date range, both ends included. */
data class Period(val from: LocalDate, val to: LocalDate) {
    init {
        require(!to.isBefore(from)) { "Period ends before it starts" }
    }

    fun contains(date: LocalDate) = !date.isBefore(from) && !date.isAfter(to)

    val months: List<YearMonth>
        get() = generateSequence(YearMonth.from(from)) { it.plusMonths(1) }.takeWhile { !it.isAfter(YearMonth.from(to)) }.toList()

    companion object {
        fun year(year: Int) = Period(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))

        /** The current month and the eleven before it. */
        fun last12Months(today: LocalDate): Period {
            val end = YearMonth.from(today)
            return Period(end.minusMonths(11).atDay(1), end.atEndOfMonth())
        }
    }
}

data class MaintenanceCost(
    val category: MaintenanceCategory,
    val amount: Money,
    /** Share of the period's maintenance total, 0–100 with one decimal. */
    val percent: BigDecimal = BigDecimal.ZERO,
)

/** One vehicle's figures for the period, for the comparison table. Amounts in the report's currency. */
data class VehicleComparison(
    val summary: VehicleSummary,
    val spent: Money,
    val distanceM: Long?,
    val costPerKm: BigDecimal?,
    /** Per energy unit, the stretches closed in the period added up (see [AnalyticsReport.averageConsumption]). */
    val averageConsumption: Map<EnergyUnit, Consumption.Measured>,
)

/**
 * The Statistics screen's figures for one period, for one vehicle or several. Amounts in different currencies are never
 * added together: [currency] is the currency with the largest total, and every money figure but [totals] is in it.
 * Distances come from the odometer history, interpolated between readings (see [Analytics.odometerAt]).
 */
data class AnalyticsReport(
    val period: Period,
    val currency: String,
    /** Per currency, largest first. */
    val totals: List<Money>,
    /** Every month of the period, in calendar order. */
    val byMonth: List<Pair<YearMonth, Money>>,
    val byCategory: List<CategoryTotal>,
    val maintenance: List<MaintenanceCost>,
    /** Null without at least two readings around the period. */
    val distanceM: Long?,
    val costPerKm: BigDecimal?,
    /** Per energy unit, the measured full-to-full stretches closed in the period (one vehicle only; empty for several). */
    val consumption: Map<EnergyUnit, List<Pair<LocalDate, Consumption.Measured>>>,
    /** Per energy unit, those stretches added up into one (quantity and distance); empty for several vehicles or none. */
    val averageConsumption: Map<EnergyUnit, Consumption.Measured>,
    /** Kilometres driven per month of the period. */
    val mileageByMonth: List<Pair<YearMonth, Long>>,
    /** One row per vehicle when the report covers several. */
    val vehicles: List<VehicleComparison>,
    val entryCount: Int,
)

object Analytics {

    fun report(data: GarageData, period: Period): AnalyticsReport {
        val entries = data.costs().filter { period.contains(it.date) }
        val totals = ExpenseStats.totals(entries, period.from, period.to)
        val currency = totals.firstOrNull()?.currency ?: Money.DEFAULT_CURRENCY
        val inCurrency = entries.filter { it.amount.currency == currency }
        val single = data.vehicles.size == 1

        val readingsByVehicle = data.readings.groupBy { it.vehicleId }
        val distances = data.vehicles.associate { it.vehicle.id to distance(readingsByVehicle[it.vehicle.id].orEmpty(), period.from, period.to) }
        val distance = sumOrNull(distances.values.toList())
        // Only vehicles whose distance is known: the costs of a vehicle without one would inflate the cost per metres.
        val measuredCosts = inCurrency.filter { distances[it.vehicleId] != null }

        val months = period.months
        val byMonth = months.map { month ->
            month to Money(inCurrency.filter { YearMonth.from(it.date) == month }.sumOf { it.amount.minorUnits }, currency)
        }
        val mileage = months.map { month ->
            month to data.vehicles.sumOf {
                distance(readingsByVehicle[it.vehicle.id].orEmpty(), month.atDay(1), month.atEndOfMonth()) ?: 0L
            }
        }

        val points = if (single) consumption(data, period) else emptyMap()

        return AnalyticsReport(
            period = period,
            currency = currency,
            totals = totals,
            byMonth = byMonth,
            byCategory = ExpenseStats.byCategory(entries, period.from, period.to, currency),
            maintenance = maintenanceCosts(data, period, currency),
            distanceM = distance,
            costPerKm = distance?.let { costPerKm(measuredCosts, it, currency) },
            consumption = points,
            averageConsumption = total(points),
            mileageByMonth = mileage,
            vehicles = if (single) emptyList() else data.vehicles.map { comparison(data.forVehicle(it.vehicle.id), it, period, currency) },
            entryCount = entries.size,
        )
    }

    /**
     * The odometer value at the end of [date], from a vehicle's readings: interpolated between the readings either
     * side of it, the first reading before the history starts and the last one after it ends. Null without readings.
     */
    fun odometerAt(readings: List<OdometerReading>, date: LocalDate): Long? {
        // Per day, the lowest reading (the start of the day's driving) and the highest (its end), so readings taken on
        // the same day (a first reading and a fill-up) still count the distance between them.
        val days = readings.groupBy { it.date }
            .map { (d, list) -> Triple(d, list.minOf { it.odometerM }, list.maxOf { it.odometerM }) }
            .sortedBy { it.first }
        if (days.isEmpty()) return null
        val before = days.lastOrNull { !it.first.isAfter(date) } ?: return days.first().second
        val after = days.firstOrNull { it.first.isAfter(date) } ?: return before.third
        // Between two days with readings: from the end of the earlier day towards the start of the later one.
        val span = after.first.toEpochDay() - before.first.toEpochDay()
        val elapsed = date.toEpochDay() - before.first.toEpochDay()
        val metres = before.third + (after.second - before.third) * elapsed / span
        return metres.coerceAtLeast(before.third)
    }

    /** Kilometres tracked by a vehicle's readings: the latest value minus the first one, 0 with fewer than two. */
    fun trackedDistance(readings: List<OdometerReading>): Long {
        if (readings.size < 2) return 0
        val sorted = readings.sortedWith(compareBy({ it.date }, { it.odometerM }))
        return (sorted.last().odometerM - sorted.first().odometerM).coerceAtLeast(0)
    }

    /**
     * Metres driven from the start of [from] to the end of [to]. Null when it cannot be known: fewer than two
     * readings, or the period lies wholly outside the history.
     */
    fun distance(readings: List<OdometerReading>, from: LocalDate, to: LocalDate): Long? {
        if (readings.size < 2) return null
        val first = readings.minOf { it.date }
        val last = readings.maxOf { it.date }
        if (to.isBefore(first) || from.isAfter(last)) return null
        val start = odometerAt(readings, from.minusDays(1)) ?: return null
        val end = odometerAt(readings, to) ?: return null
        return (end - start).coerceAtLeast(0)
    }

    private fun costPerKm(entries: List<CostEntry>, distanceM: Long, currency: String): BigDecimal? =
        ExpenseStats.costPerKm(entries, distanceM, currency)

    private fun maintenanceCosts(data: GarageData, period: Period, currency: String): List<MaintenanceCost> {
        val records = data.maintenance.filter { period.contains(it.date) && it.cost?.currency == currency }
        val total = records.sumOf { checkNotNull(it.cost).minorUnits }
        if (total == 0L) return emptyList()
        return records.groupBy { it.category }
            .map { (category, list) ->
                val sum = list.sumOf { checkNotNull(it.cost).minorUnits }
                MaintenanceCost(
                    category,
                    Money(sum, currency),
                    BigDecimal.valueOf(sum).multiply(BigDecimal(100)).divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP),
                )
            }
            .sortedByDescending { it.amount.minorUnits }
    }

    /** Per energy unit, the stretches closed by a full tank dated in the period, in odometer order. */
    private fun consumption(data: GarageData, period: Period): Map<EnergyUnit, List<Pair<LocalDate, Consumption.Measured>>> =
        FuelStats.consumptionPoints(data.fuel).mapValues { (_, list) -> list.filter { period.contains(it.first) } }
            .filterValues { it.isNotEmpty() }

    /** Each unit's stretches added up: the quantity over the distance is the distance-weighted average. */
    private fun total(points: Map<EnergyUnit, List<Pair<LocalDate, Consumption.Measured>>>): Map<EnergyUnit, Consumption.Measured> =
        points.mapValues { (unit, list) -> Consumption.Measured(list.sumOf { it.second.quantityMilli }, list.sumOf { it.second.distanceM }, unit) }

    private fun comparison(own: GarageData, summary: VehicleSummary, period: Period, currency: String): VehicleComparison {
        val entries = own.costs().filter { period.contains(it.date) && it.amount.currency == currency }
        val distance = distance(own.readings, period.from, period.to)
        return VehicleComparison(
            summary = summary,
            spent = Money(entries.sumOf { it.amount.minorUnits }, currency),
            distanceM = distance,
            costPerKm = distance?.let { costPerKm(entries, it, currency) },
            averageConsumption = total(consumption(own, period)),
        )
    }

    private fun sumOrNull(values: List<Long?>): Long? = values.filterNotNull().takeIf { it.isNotEmpty() }?.sum()
}
