package app.garage_manager.core.deadline

import app.garage_manager.core.maintenance.DueItem
import app.garage_manager.core.maintenance.DueStatus
import app.garage_manager.core.maintenance.DueThresholds
import app.garage_manager.core.maintenance.MaintenanceSchedule
import app.garage_manager.core.model.Document
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.model.DocumentOwnerType
import app.garage_manager.core.model.Inspection
import app.garage_manager.core.model.InsurancePolicy
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.MaintenanceRule
import app.garage_manager.core.model.Reminder
import app.garage_manager.core.papers.Papers
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class DeadlineKind { MAINTENANCE, INSURANCE, ITV, DOCUMENT, REMINDER }

/**
 * Something with a limit: a service due, an insurance or ITV expiry, a document expiry, or a reminder.
 * [sourceId] is the id of the record to open: the schedule's category name for MAINTENANCE (several records feed one
 * item), otherwise the policy, inspection, document or reminder id. [key] identifies the deadline across days, for
 * notifications. [daysLeft] / [metresLeft] are negative when overdue.
 */
data class Deadline(
    val kind: DeadlineKind,
    val vehicleId: String,
    val sourceId: String,
    val dueDate: LocalDate?,
    val dueM: Long?,
    val daysLeft: Long?,
    val metresLeft: Long?,
    val status: DueStatus,
    /** The service item, for MAINTENANCE. */
    val maintenance: DueItem? = null,
    val policy: InsurancePolicy? = null,
    val inspection: Inspection? = null,
    val document: Document? = null,
    val reminder: Reminder? = null,
) {
    val key: String get() = "${kind.name}:$vehicleId:$sourceId"

    val isPressing: Boolean get() = status == DueStatus.OVERDUE || status == DueStatus.DUE_SOON
}

/** Everything with a limit for a vehicle, from all its records. Pure: "today" and the thresholds are passed in. */
object Deadlines {

    /** Categories where a newer document replaces the previous one. */
    private val SINGLE_INSTANCE = setOf(DocumentCategory.REGISTRATION, DocumentCategory.ITV, DocumentCategory.INSURANCE)

    /** Most urgent first, like [MaintenanceSchedule.urgency]. */
    val urgency: Comparator<Deadline> = compareBy<Deadline> { it.status.ordinal }
        .thenBy { d -> listOfNotNull(d.daysLeft, d.metresLeft?.let { it / MaintenanceSchedule.METRES_PER_DAY }).minOrNull() ?: Long.MAX_VALUE }

    fun forVehicle(
        vehicleId: String,
        currentM: Long?,
        today: LocalDate,
        thresholds: DueThresholds = DueThresholds(),
        rules: List<MaintenanceRule> = emptyList(),
        records: List<MaintenanceRecord> = emptyList(),
        policies: List<InsurancePolicy> = emptyList(),
        inspections: List<Inspection> = emptyList(),
        documents: List<Document> = emptyList(),
        reminders: List<Reminder> = emptyList(),
    ): List<Deadline> {
        val result = mutableListOf<Deadline>()

        MaintenanceSchedule.dueItems(vehicleId, rules, records, today, currentM, thresholds).forEach { item ->
            result += Deadline(
                DeadlineKind.MAINTENANCE, vehicleId, item.category.name, item.dueDate, item.dueM, item.daysLeft, item.metresLeft,
                item.status, maintenance = item,
            )
        }

        // Insurance: the policy that runs the longest. An older one that expired is covered by a renewal.
        Papers.currentPolicy(policies.filter { it.vehicleId == vehicleId })?.let { policy ->
            result += dated(DeadlineKind.INSURANCE, vehicleId, policy.id, policy.expiryDate, today, thresholds).copy(policy = policy)
        }

        // ITV: the next due date of the latest inspection that has one, as the user typed it from the report. A later
        // inspection without a date (a failed one, typically) does not hide the deadline still in force.
        inspections.filter { it.vehicleId == vehicleId && it.expiryDate != null }
            .maxWithOrNull(compareBy({ it.date }, { it.createdAt }))
            ?.let { inspection ->
                val due = checkNotNull(inspection.expiryDate)
                result += dated(DeadlineKind.ITV, vehicleId, inspection.id, due, today, thresholds).copy(inspection = inspection)
            }

        // Documents with an expiry date. Those attached to a policy or an inspection are covered above. Only the one
        // that expires last counts among renewals of the same paper, so a renewed document replaces the old one. A
        // vehicle has one registration, ITV and insurance paper at a time, so those renew per category; other
        // documents (warranties, manuals...) only replace one with the same name, and unrelated ones keep their own
        // deadline.
        documents.filter {
            it.vehicleId == vehicleId && it.expiryDate != null &&
                it.ownerType != DocumentOwnerType.INSURANCE && it.ownerType != DocumentOwnerType.INSPECTION
        }
            .groupBy { if (it.category in SINGLE_INSTANCE) it.category.name else "${it.category.name}:${it.name.trim().lowercase()}" }
            .values
            .map { list -> list.maxBy { checkNotNull(it.expiryDate) } }
            .forEach { document ->
                result += dated(DeadlineKind.DOCUMENT, vehicleId, document.id, checkNotNull(document.expiryDate), today, thresholds)
                    .copy(document = document)
            }

        reminders.filter { it.vehicleId == vehicleId && !it.isCompleted }.forEach { reminder ->
            val daysLeft = reminder.dueDate?.let { ChronoUnit.DAYS.between(today, it) }
            val metresLeft = if (reminder.dueM != null && currentM != null) reminder.dueM - currentM else null
            val soonDays = reminder.leadDays?.toLong() ?: thresholds.soonDays
            val status = MaintenanceSchedule.status(reminder.dueDate, daysLeft, metresLeft, soonDays, thresholds.soonM)
            result += Deadline(
                DeadlineKind.REMINDER, vehicleId, reminder.id, reminder.dueDate, reminder.dueM, daysLeft, metresLeft,
                // A mileage-only reminder with no odometer reading yet is still a reminder, not "no history".
                if (status == DueStatus.NO_HISTORY) DueStatus.OK else status,
                reminder = reminder,
            )
        }

        return result.sortedWith(urgency)
    }

    private fun dated(
        kind: DeadlineKind,
        vehicleId: String,
        sourceId: String,
        due: LocalDate,
        today: LocalDate,
        thresholds: DueThresholds,
    ): Deadline {
        val daysLeft = ChronoUnit.DAYS.between(today, due)
        val status = MaintenanceSchedule.status(due, daysLeft, null, thresholds.soonDays, thresholds.soonM)
        return Deadline(kind, vehicleId, sourceId, due, null, daysLeft, null, status)
    }
}
