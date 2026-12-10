package app.garage_manager.core.maintenance

import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.MaintenanceRule
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class DueStatus { OVERDUE, DUE_SOON, OK, NO_HISTORY }

/**
 * One thing that is due. [dueDate] / [dueM] are null when unknown (no service logged yet, or the last one has no
 * odometer value for a distance schedule). [daysLeft] / [metresLeft] are negative when overdue.
 */
data class DueItem(
    val vehicleId: String,
    val category: MaintenanceCategory,
    val rule: MaintenanceRule?,
    val lastDone: MaintenanceRecord?,
    val dueDate: LocalDate?,
    val dueM: Long?,
    val daysLeft: Long?,
    val metresLeft: Long?,
    val status: DueStatus,
)

/** How close a limit must be to count as "due soon". Set by the user in Settings. */
data class DueThresholds(val soonDays: Long = DEFAULT_SOON_DAYS, val soonM: Long = DEFAULT_SOON_M) {
    companion object {
        const val DEFAULT_SOON_DAYS = 30L
        const val DEFAULT_SOON_M = 1_000_000L
    }
}

object MaintenanceSchedule {

    /**
     * What is due for one vehicle: one item per schedule, plus one per category whose latest record has its own
     * "next service" values but no schedule. Sorted most urgent first.
     */
    fun dueItems(
        vehicleId: String,
        rules: List<MaintenanceRule>,
        records: List<MaintenanceRecord>,
        today: LocalDate,
        currentM: Long?,
        thresholds: DueThresholds = DueThresholds(),
    ): List<DueItem> {
        val latest = records.filter { it.vehicleId == vehicleId }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.maxWith(compareBy({ it.date }, { it.odometerM ?: -1 }, { it.createdAt })) }
        val vehicleRules = rules.filter { it.vehicleId == vehicleId }

        val items = vehicleRules.map { rule ->
            val last = latest[rule.category]
            val dueDate = last?.let { it.nextDueDate ?: rule.intervalMonths?.let { m -> it.date.plusMonths(m.toLong()) } }
            val dueM = last?.let { it.nextDueM ?: rule.intervalM?.let { metres -> it.odometerM?.plus(metres) } }
            item(vehicleId, rule.category, rule, last, dueDate, dueM, today, currentM, thresholds)
        }
        val scheduled = vehicleRules.map { it.category }.toSet()
        val explicit = latest.values
            .filter { it.category !in scheduled && (it.nextDueDate != null || it.nextDueM != null) }
            .map { item(vehicleId, it.category, null, it, it.nextDueDate, it.nextDueM, today, currentM, thresholds) }

        return (items + explicit).sortedWith(urgency)
    }

    /** Most urgent first: by status, then by the nearest of days or distance left. */
    val urgency: Comparator<DueItem> = compareBy<DueItem> { it.status.ordinal }
        .thenBy { item ->
            // Compare days and distance on one rough scale (METRES_PER_DAY) so either can make an item more urgent.
            listOfNotNull(item.daysLeft, item.metresLeft?.let { it / METRES_PER_DAY }).minOrNull() ?: Long.MAX_VALUE
        }

    /** The rough driving rate that puts days and distance left on one scale (50 km a day), for sorting and wording. */
    const val METRES_PER_DAY = 50_000L

    /** Whether the distance left is the nearer limit (on the [METRES_PER_DAY] scale), so it is the one to show. */
    fun distanceIsNearer(metresLeft: Long?, daysLeft: Long?): Boolean = metresLeft != null && (daysLeft == null || metresLeft / METRES_PER_DAY <= daysLeft)

    private fun item(
        vehicleId: String,
        category: MaintenanceCategory,
        rule: MaintenanceRule?,
        last: MaintenanceRecord?,
        dueDate: LocalDate?,
        dueM: Long?,
        today: LocalDate,
        currentM: Long?,
        thresholds: DueThresholds,
    ): DueItem {
        val daysLeft = dueDate?.let { ChronoUnit.DAYS.between(today, it) }
        val metresLeft = if (dueM != null && currentM != null) dueM - currentM else null
        val status = status(dueDate, daysLeft, metresLeft, thresholds.soonDays, thresholds.soonM)
        return DueItem(vehicleId, category, rule, last, dueDate, dueM, daysLeft, metresLeft, status)
    }

    /** NO_HISTORY when neither limit is known; overdue past either limit; due soon within either threshold. */
    fun status(dueDate: LocalDate?, daysLeft: Long?, metresLeft: Long?, soonDays: Long, soonM: Long): DueStatus = when {
        dueDate == null && metresLeft == null -> DueStatus.NO_HISTORY
        (daysLeft != null && daysLeft < 0) || (metresLeft != null && metresLeft <= 0) -> DueStatus.OVERDUE
        (daysLeft != null && daysLeft <= soonDays) || (metresLeft != null && metresLeft <= soonM) -> DueStatus.DUE_SOON
        else -> DueStatus.OK
    }
}
