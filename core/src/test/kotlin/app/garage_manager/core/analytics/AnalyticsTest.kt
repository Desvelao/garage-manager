package app.garage_manager.core.analytics

import app.garage_manager.core.dashboard.GarageData
import app.garage_manager.core.model.Expense
import app.garage_manager.core.model.ExpenseCategory
import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.model.Vehicle
import app.garage_manager.core.model.VehicleSummary
import app.garage_manager.core.model.VehicleType
import app.garage_manager.core.fuel.Consumption
import app.garage_manager.core.fuel.EnergyUnit
import app.garage_manager.core.fuel.FuelStats
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AnalyticsTest {
    private val t0 = Instant.EPOCH
    private fun d(s: String) = LocalDate.parse(s)
    private fun summary(id: String) = VehicleSummary(Vehicle(id, id, VehicleType.CAR, createdAt = t0, updatedAt = t0), null)
    private fun reading(v: String, date: String, km: Long) = OdometerReading("$v$date", v, d(date), km * 1000, OdometerSource.MANUAL, createdAt = t0, updatedAt = t0)
    private fun fill(id: String, date: String, km: Long, litres: Long, full: Boolean = true, missed: Boolean = false) = FuelRecord(
        id, "a", d(date), km * 1000, litres * 1000, 1_500_000, Money(litres * 150), fullTank = full, missedPrevious = missed, createdAt = t0, updatedAt = t0,
    )
    private fun expense(v: String, date: String, cents: Long, currency: String = "EUR") =
        Expense("$v$date$currency", v, ExpenseCategory.TOLLS, d(date), Money(cents, currency), createdAt = t0, updatedAt = t0)

    @Test
    fun odometerIsInterpolatedBetweenReadings() {
        val readings = listOf(reading("a", "2026-01-01", 10_000), reading("a", "2026-01-11", 11_000))
        assertEquals(10_500_000, Analytics.odometerAt(readings, d("2026-01-06")))
        assertEquals(10_000_000, Analytics.odometerAt(readings, d("2025-12-01")))
        assertEquals(11_000_000, Analytics.odometerAt(readings, d("2026-02-01")))
        assertEquals(1_000_000, Analytics.distance(readings, d("2026-01-01"), d("2026-01-31")))
        assertNull(Analytics.distance(readings, d("2027-01-01"), d("2027-12-31")))
    }

    @Test
    fun readingsOnTheSameDayStillCountTheirDistance() {
        // A vehicle added today and refuelled today: both readings share one date.
        val readings = listOf(
            OdometerReading("a", "a", d("2026-12-04"), 87_412_000, OdometerSource.INITIAL, createdAt = t0, updatedAt = t0),
            OdometerReading("b", "a", d("2026-12-04"), 88_800_000, OdometerSource.FUEL, createdAt = t0, updatedAt = t0),
        )
        assertEquals(1_388_000L, Analytics.distance(readings, d("2026-01-01"), d("2026-12-31")))
        assertEquals(1_388_000L, Analytics.distance(readings, d("2026-12-01"), d("2026-12-31")))
        assertEquals(87_412_000L, Analytics.odometerAt(readings, d("2026-12-03")))
        assertEquals(88_800_000L, Analytics.odometerAt(readings, d("2026-12-04")))
    }

    @Test
    fun periodCostPerKmUsesOnlyThatPeriod() {
        val data = GarageData(
            vehicles = listOf(summary("a")),
            expenses = listOf(expense("a", "2025-06-01", 100_000), expense("a", "2026-03-01", 10_000), expense("a", "2026-03-02", 5_000, "CHF")),
            readings = listOf(reading("a", "2025-12-31", 20_000), reading("a", "2026-12-31", 30_000)),
        )
        val report = Analytics.report(data, Period.year(2026))
        assertEquals("EUR", report.currency)
        assertEquals(listOf(Money(10_000), Money(5_000, "CHF")), report.totals)
        assertEquals(10_000_000L, report.distanceM)
        assertEquals(BigDecimal("0.010000"), report.costPerKm)
        assertEquals(12, report.byMonth.size)
        assertEquals(Money(10_000), report.byMonth.first { it.first == YearMonth.of(2026, 3) }.second)
    }

    @Test
    fun costPerKmLeavesOutVehiclesWithoutADistance() {
        val data = GarageData(
            vehicles = listOf(summary("a"), summary("b")),
            expenses = listOf(expense("a", "2026-03-01", 10_000), expense("b", "2026-03-01", 90_000)),
            readings = listOf(reading("a", "2025-12-31", 20_000), reading("a", "2026-12-31", 30_000)),
        )
        val report = Analytics.report(data, Period.year(2026))
        assertEquals(10_000_000L, report.distanceM)
        assertEquals(listOf(Money(100_000)), report.totals)
        assertEquals(BigDecimal("0.010000"), report.costPerKm) // only a's €100 over its 10,000 km, not b's €900 too
    }

    @Test
    fun trackedDistanceIsLatestMinusFirstReading() {
        val readings = listOf(reading("a", "2026-06-01", 12_000), reading("a", "2026-01-01", 10_000), reading("a", "2026-03-01", 11_000))
        assertEquals(2_000_000L, Analytics.trackedDistance(readings))
        assertEquals(0L, Analytics.trackedDistance(readings.take(1)))
    }

    @Test
    fun maintenanceSharesAreComputedPerCurrency() {
        val t = t0
        fun service(id: String, cents: Long, category: app.garage_manager.core.model.MaintenanceCategory, currency: String = "EUR") =
            app.garage_manager.core.model.MaintenanceRecord(id, "a", category, date = d("2026-03-01"), cost = Money(cents, currency), createdAt = t, updatedAt = t)
        val data = GarageData(
            vehicles = listOf(summary("a")),
            maintenance = listOf(
                service("s1", 3_000, app.garage_manager.core.model.MaintenanceCategory.ENGINE_OIL),
                service("s2", 1_000, app.garage_manager.core.model.MaintenanceCategory.TIRES),
                service("s3", 500, app.garage_manager.core.model.MaintenanceCategory.TIRES, "USD"), // another currency: not mixed in
            ),
        )
        val shares = Analytics.report(data, Period.year(2026)).maintenance
        assertEquals(listOf(BigDecimal("75.0"), BigDecimal("25.0")), shares.map { it.percent })
    }

    @Test
    fun missedFillUpBreaksTheChain() {
        val records = listOf(
            fill("f1", "2026-01-01", 1_000, 40),
            fill("f2", "2026-01-10", 1_500, 30, full = false),
            fill("f3", "2026-01-20", 2_000, 35, missed = true),
            fill("f4", "2026-02-01", 2_500, 30),
        )
        val summary = FuelStats.summarize(records)
        assertEquals(Consumption.MissedFillUp, summary.consumption["f2"])
        assertEquals(Consumption.MissedFillUp, summary.consumption["f3"])
        assertEquals(BigDecimal("6.0"), (summary.consumption["f4"] as Consumption.Measured).value())
        assertEquals(500_000L, summary.byUnit.getValue(EnergyUnit.LIQUID).measuredDistanceM)
    }

    @Test
    fun severalVehiclesAreComparedNotAveraged() {
        val data = GarageData(
            vehicles = listOf(summary("a"), summary("b")),
            fuel = listOf(fill("f1", "2026-01-01", 1_000, 40), fill("f2", "2026-02-01", 1_500, 30)),
            expenses = listOf(expense("b", "2026-03-01", 2_000)),
        )
        val report = Analytics.report(data, Period.year(2026))
        assertEquals(emptyMap(), report.consumption)
        assertEquals(emptyMap(), report.averageConsumption)
        assertEquals(listOf("a", "b"), report.vehicles.map { it.summary.vehicle.id })
        assertEquals(BigDecimal("6.0"), report.vehicles.first().averageConsumption.getValue(EnergyUnit.LIQUID).value())
        assertEquals(Money(2_000), report.vehicles[1].spent)
    }
}
