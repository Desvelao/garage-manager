package app.garage_manager.core.timeline

import app.garage_manager.core.fuel.EnergyUnit
import app.garage_manager.core.model.Document
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.model.Expense
import app.garage_manager.core.model.ExpenseCategory
import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.Inspection
import app.garage_manager.core.model.InspectionResult
import app.garage_manager.core.model.InsurancePolicy
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.model.Vehicle
import java.time.LocalDate
import java.time.ZoneId

enum class TimelineKind { PURCHASE, FUEL, MAINTENANCE, REPAIR, EXPENSE, INSURANCE, ITV, DOCUMENT, MILEAGE }

/**
 * One thing that happened to a vehicle. [sourceId] is the id of the record to open (the vehicle's id for PURCHASE).
 * Exactly one of the category fields is set when the kind has one.
 */
data class TimelineEvent(
    val kind: TimelineKind,
    val vehicleId: String,
    val sourceId: String,
    val date: LocalDate,
    val title: String? = null,
    val amount: Money? = null,
    val odometerM: Long? = null,
    val maintenanceCategory: MaintenanceCategory? = null,
    val expenseCategory: ExpenseCategory? = null,
    val documentCategory: DocumentCategory? = null,
    val inspectionResult: InspectionResult? = null,
    /** Fuel: the quantity in thousandths of [unit] (mL, Wh, g). */
    val volumeMl: Long? = null,
    val unit: EnergyUnit? = null,
)

/** The events to show, by kind and date range (both ends included, either open). */
data class TimelineFilter(
    val kinds: Set<TimelineKind> = TimelineKind.entries.toSet(),
    val from: LocalDate? = null,
    val to: LocalDate? = null,
) {
    fun matches(event: TimelineEvent): Boolean =
        event.kind in kinds && (from == null || !event.date.isBefore(from)) && (to == null || !event.date.isAfter(to))
}

/**
 * Builds the timeline from the records themselves: it is never stored, so it cannot disagree with them. Odometer
 * readings owned by a fill-up, service or inspection are not listed twice: only initial and manual readings appear
 * as MILEAGE events. A document without an issue date is dated on the day it was added ([zone] turns that instant
 * into a date).
 */
object TimelineBuilder {
    fun build(
        vehicles: List<Vehicle>,
        fuel: List<FuelRecord> = emptyList(),
        maintenance: List<MaintenanceRecord> = emptyList(),
        expenses: List<Expense> = emptyList(),
        policies: List<InsurancePolicy> = emptyList(),
        inspections: List<Inspection> = emptyList(),
        documents: List<Document> = emptyList(),
        readings: List<OdometerReading> = emptyList(),
        zone: ZoneId,
    ): List<TimelineEvent> {
        val events = mutableListOf<TimelineEvent>()
        vehicles.forEach { v ->
            v.purchaseDate?.let { events += TimelineEvent(TimelineKind.PURCHASE, v.id, v.id, it, v.nickname, v.purchasePrice) }
        }
        fuel.forEach {
            events += TimelineEvent(
                TimelineKind.FUEL, it.vehicleId, it.id, it.date, it.station, it.total, it.odometerM, volumeMl = it.volumeMl, unit = it.unit,
            )
        }
        maintenance.forEach {
            val kind = if (it.category == MaintenanceCategory.REPAIR) TimelineKind.REPAIR else TimelineKind.MAINTENANCE
            events += TimelineEvent(kind, it.vehicleId, it.id, it.date, it.description, it.cost, it.odometerM, maintenanceCategory = it.category)
        }
        expenses.forEach {
            events += TimelineEvent(TimelineKind.EXPENSE, it.vehicleId, it.id, it.date, it.description, it.amount, expenseCategory = it.category)
        }
        policies.forEach {
            events += TimelineEvent(TimelineKind.INSURANCE, it.vehicleId, it.id, it.startDate, it.provider, it.premium)
        }
        inspections.forEach {
            events += TimelineEvent(
                TimelineKind.ITV, it.vehicleId, it.id, it.date, it.station, it.cost, it.odometerM, inspectionResult = it.result,
            )
        }
        documents.forEach {
            val date = it.issueDate ?: it.createdAt.atZone(zone).toLocalDate()
            events += TimelineEvent(TimelineKind.DOCUMENT, it.vehicleId, it.id, date, it.name, documentCategory = it.category)
        }
        readings.filter { it.source == OdometerSource.INITIAL || it.source == OdometerSource.MANUAL }.forEach {
            events += TimelineEvent(TimelineKind.MILEAGE, it.vehicleId, it.id, it.date, it.notes, odometerM = it.odometerM)
        }
        // Newest first; on one day, the higher mileage (later) first, then a fixed order by kind.
        return events.sortedWith(
            compareByDescending<TimelineEvent> { it.date }.thenByDescending { it.odometerM ?: -1L }.thenBy { it.kind.ordinal },
        )
    }
}
