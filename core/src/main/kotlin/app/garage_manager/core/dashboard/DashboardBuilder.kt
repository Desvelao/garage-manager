package app.garage_manager.core.dashboard

import app.garage_manager.core.deadline.Deadline
import app.garage_manager.core.deadline.Deadlines
import app.garage_manager.core.expense.CostLedger
import app.garage_manager.core.expense.ExpenseStats
import app.garage_manager.core.fuel.FuelStats
import app.garage_manager.core.fuel.defaultFillUpType
import app.garage_manager.core.fuel.unit
import app.garage_manager.core.fuel.FuelSummary
import app.garage_manager.core.maintenance.DueStatus
import app.garage_manager.core.maintenance.DueThresholds
import app.garage_manager.core.model.Document
import app.garage_manager.core.model.Expense
import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.Inspection
import app.garage_manager.core.model.InsurancePolicy
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.MaintenanceRule
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.Reminder
import app.garage_manager.core.model.VehicleStatus
import app.garage_manager.core.model.VehicleSummary
import app.garage_manager.core.timeline.TimelineBuilder
import app.garage_manager.core.timeline.TimelineEvent
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class VehicleDashboard(
    val summary: VehicleSummary,
    /** Per currency, largest first. */
    val thisMonth: List<Money>,
    val thisYear: List<Money>,
    val fuel: FuelSummary,
    /** What to show as "coming up" (see [DashboardBuilder.upcoming]). */
    val upcoming: List<Deadline>,
    val recent: List<TimelineEvent>,
)

data class Dashboard(
    val vehicles: List<VehicleDashboard>,
    val thisMonth: List<Money>,
    val thisYear: List<Money>,
    val upcoming: List<Deadline>,
    val recent: List<TimelineEvent>,
)

/** Everything the dashboard is built from, for all vehicles. */
data class GarageData(
    val vehicles: List<VehicleSummary>,
    val fuel: List<FuelRecord> = emptyList(),
    val maintenance: List<MaintenanceRecord> = emptyList(),
    val rules: List<MaintenanceRule> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val policies: List<InsurancePolicy> = emptyList(),
    val inspections: List<Inspection> = emptyList(),
    val documents: List<Document> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
    val readings: List<OdometerReading> = emptyList(),
) {
    /** The records of one vehicle only. */
    fun forVehicle(id: String) = GarageData(
        vehicles = vehicles.filter { it.vehicle.id == id },
        fuel = fuel.filter { it.vehicleId == id },
        maintenance = maintenance.filter { it.vehicleId == id },
        rules = rules.filter { it.vehicleId == id },
        expenses = expenses.filter { it.vehicleId == id },
        policies = policies.filter { it.vehicleId == id },
        inspections = inspections.filter { it.vehicleId == id },
        documents = documents.filter { it.vehicleId == id },
        reminders = reminders.filter { it.vehicleId == id },
        readings = readings.filter { it.vehicleId == id },
    )

    /** The records of the given vehicles only. */
    fun forVehicles(ids: Set<String>) = GarageData(
        vehicles = vehicles.filter { it.vehicle.id in ids },
        fuel = fuel.filter { it.vehicleId in ids },
        maintenance = maintenance.filter { it.vehicleId in ids },
        rules = rules.filter { it.vehicleId in ids },
        expenses = expenses.filter { it.vehicleId in ids },
        policies = policies.filter { it.vehicleId in ids },
        inspections = inspections.filter { it.vehicleId in ids },
        documents = documents.filter { it.vehicleId in ids },
        reminders = reminders.filter { it.vehicleId in ids },
        readings = readings.filter { it.vehicleId in ids },
    )

    fun costs() = CostLedger.entries(expenses, fuel, maintenance, policies, inspections)

    fun timeline(zone: ZoneId) = TimelineBuilder.build(
        vehicles.map { it.vehicle }, fuel, maintenance, expenses, policies, inspections, documents, readings, zone,
    )

    /** Every deadline of every vehicle, most urgent first. */
    fun deadlines(today: LocalDate, thresholds: DueThresholds): List<Deadline> =
        vehicles.flatMap { s ->
            val id = s.vehicle.id
            Deadlines.forVehicle(
                id, s.currentOdometerM, today, thresholds, rules, maintenance, policies, inspections, documents, reminders,
            )
        }.sortedWith(Deadlines.urgency)
}

/** The Home screen's figures for one day, per active vehicle and across them. Sold and archived vehicles are left out. */
object DashboardBuilder {
    const val RECENT_LIMIT = 5
    const val UPCOMING_LIMIT = 5

    fun build(
        data: GarageData,
        today: LocalDate,
        thresholds: DueThresholds = DueThresholds(),
        zone: ZoneId,
    ): Dashboard {
        val (monthStart, monthEnd) = ExpenseStats.monthBounds(YearMonth.from(today))
        val (yearStart, yearEnd) = ExpenseStats.yearBounds(today.year)
        val active = data.vehicles.filter { it.vehicle.status == VehicleStatus.ACTIVE }
        val activeData = data.forVehicles(active.map { it.vehicle.id }.toSet())

        val perVehicle = active.map { summary ->
            val own = activeData.forVehicle(summary.vehicle.id)
            val entries = own.costs()
            VehicleDashboard(
                summary = summary,
                thisMonth = ExpenseStats.totals(entries, monthStart, monthEnd),
                thisYear = ExpenseStats.totals(entries, yearStart, yearEnd),
                fuel = FuelStats.summarize(own.fuel, preferred = summary.vehicle.fuelType.defaultFillUpType()?.unit()),
                upcoming = upcoming(own.deadlines(today, thresholds)),
                recent = own.timeline(zone).take(RECENT_LIMIT),
            )
        }

        val allEntries = activeData.costs()
        return Dashboard(
            vehicles = perVehicle,
            thisMonth = ExpenseStats.totals(allEntries, monthStart, monthEnd),
            thisYear = ExpenseStats.totals(allEntries, yearStart, yearEnd),
            upcoming = upcoming(activeData.deadlines(today, thresholds)),
            recent = activeData.timeline(zone).take(RECENT_LIMIT),
        )
    }

    /**
     * Overdue and due-soon items, most urgent first. When nothing is pressing, only the next item that is up to date,
     * so the dashboard still says what comes next without listing every schedule.
     */
    fun upcoming(items: List<Deadline>): List<Deadline> {
        val sorted = items.sortedWith(Deadlines.urgency)
        val pressing = sorted.filter { it.isPressing }
        return if (pressing.isNotEmpty()) pressing.take(UPCOMING_LIMIT) else sorted.filter { it.status == DueStatus.OK }.take(1)
    }
}
