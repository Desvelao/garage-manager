package app.garage_manager.core.dashboard

import app.garage_manager.core.fuel.EnergyUnit
import app.garage_manager.core.deadline.Deadline
import app.garage_manager.core.deadline.DeadlineKind
import app.garage_manager.core.maintenance.DueStatus
import app.garage_manager.core.model.Expense
import app.garage_manager.core.model.ExpenseCategory
import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.MaintenanceRule
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.Vehicle
import app.garage_manager.core.model.VehicleStatus
import app.garage_manager.core.model.VehicleSummary
import app.garage_manager.core.model.VehicleType
import app.garage_manager.core.timeline.TimelineKind
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals

class DashboardBuilderTest {
    private val today = LocalDate.parse("2026-12-03")
    private val t0 = Instant.EPOCH

    private fun vehicle(id: String, km: Long?, status: VehicleStatus = VehicleStatus.ACTIVE) =
        VehicleSummary(Vehicle(id = id, nickname = id, type = VehicleType.CAR, status = status, createdAt = t0, updatedAt = t0), km?.times(1000))

    private fun fill(id: String, vehicle: String, date: String, km: Long, litres: Long, cents: Long) = FuelRecord(
        id = id, vehicleId = vehicle, date = LocalDate.parse(date), odometerM = km * 1000, volumeMl = litres * 1000,
        pricePerUnitMicro = 1_500_000, total = Money(cents), fullTank = true, createdAt = t0, updatedAt = t0,
    )

    private fun expense(id: String, vehicle: String, date: String, cents: Long, currency: String = "EUR") = Expense(
        id, vehicle, ExpenseCategory.INSURANCE, LocalDate.parse(date), Money(cents, currency), createdAt = t0, updatedAt = t0,
    )

    private val vehicles = listOf(vehicle("ibiza", 87_412), vehicle("cb500x", 23_105), vehicle("old", 200_000, VehicleStatus.SOLD))
    private val fuel = listOf(
        fill("f1", "ibiza", "2026-11-01", 86_812, 40, 6_000),
        fill("f2", "ibiza", "2026-12-01", 87_412, 36, 5_400),
        fill("f3", "cb500x", "2026-12-02", 23_105, 12, 1_800),
        fill("f4", "old", "2026-12-02", 200_000, 50, 7_500),
    )
    private val expenses = listOf(
        expense("e1", "ibiza", "2026-03-01", 41_000),
        expense("e2", "cb500x", "2026-07-10", 1_500, "CHF"),
    )
    private val oilRule = MaintenanceRule("r1", "ibiza", MaintenanceCategory.ENGINE_OIL, intervalM = 15_000_000, createdAt = t0, updatedAt = t0)
    private val oilChange = MaintenanceRecord(
        id = "s1", vehicleId = "ibiza", category = MaintenanceCategory.ENGINE_OIL, date = LocalDate.parse("2026-02-12"),
        odometerM = 73_000_000, cost = Money(13_400), createdAt = t0, updatedAt = t0,
    )

    private fun build() = DashboardBuilder.build(
        GarageData(vehicles, fuel, listOf(oilChange), listOf(oilRule), expenses),
        today,
        zone = ZoneOffset.UTC,
    )

    @Test
    fun onlyActiveVehiclesInTheirOrder() = assertEquals(listOf("ibiza", "cb500x"), build().vehicles.map { it.summary.vehicle.id })

    @Test
    fun perVehicleFigures() {
        val ibiza = build().vehicles.first()
        assertEquals(listOf(Money(5_400)), ibiza.thisMonth)
        assertEquals(listOf(Money(6_000 + 5_400 + 41_000 + 13_400)), ibiza.thisYear)
        assertEquals(BigDecimal("6.0"), ibiza.fuel.byUnit.getValue(EnergyUnit.LIQUID).average(EnergyUnit.LIQUID)) // 36 L over 600 km
        assertEquals(listOf(MaintenanceCategory.ENGINE_OIL), ibiza.upcoming.map { it.maintenance?.category })
        assertEquals(DueStatus.DUE_SOON, ibiza.upcoming.single().status) // 588 km left
        assertEquals(listOf("f2", "f1", "e1", "s1"), ibiza.recent.map { it.sourceId })
    }

    @Test
    fun combinedFiguresKeepCurrenciesApartAndSkipSoldVehicles() {
        val dashboard = build()
        assertEquals(listOf(Money(5_400 + 1_800)), dashboard.thisMonth)
        assertEquals(listOf(Money(6_000 + 5_400 + 1_800 + 41_000 + 13_400), Money(1_500, "CHF")), dashboard.thisYear)
        assertEquals(listOf("f3", "f2", "f1", "e2", "e1"), dashboard.recent.map { it.sourceId })
        assertEquals(TimelineKind.FUEL, dashboard.recent.first().kind)
    }

    private fun item(status: DueStatus, daysLeft: Long) = Deadline(
        DeadlineKind.REMINDER, "v", "r$daysLeft", today.plusDays(daysLeft), null, daysLeft, null, status,
    )

    @Test
    fun upcomingShowsPressingItemsFirst() {
        val overdue = item(DueStatus.OVERDUE, -3)
        val soon = item(DueStatus.DUE_SOON, 10)
        val ok = item(DueStatus.OK, 200)
        assertEquals(listOf(overdue, soon), DashboardBuilder.upcoming(listOf(ok, soon, overdue)))
    }

    @Test
    fun withNothingPressingOnlyTheNextOneIsShown() {
        val later = item(DueStatus.OK, 300)
        val next = item(DueStatus.OK, 100)
        val unknown = item(DueStatus.NO_HISTORY, 0).copy(dueDate = null, daysLeft = null)
        assertEquals(listOf(next), DashboardBuilder.upcoming(listOf(later, unknown, next)))
        assertEquals(emptyList(), DashboardBuilder.upcoming(listOf(unknown)))
    }
}
