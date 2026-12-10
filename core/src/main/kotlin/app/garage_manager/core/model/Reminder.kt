package app.garage_manager.core.model

import java.time.Instant
import java.time.LocalDate

enum class ReminderCategory { MAINTENANCE, ITV, INSURANCE, VEHICLE_TAX, WARRANTY, CUSTOM }

/**
 * Something the user wants to be reminded of, by date, by mileage or both (whichever comes first). A recurring
 * reminder ([repeatMonths] / [repeatM]) creates its next occurrence when it is completed. [leadDays] overrides the
 * notification setting for this reminder.
 */
data class Reminder(
    val id: String,
    val vehicleId: String,
    val category: ReminderCategory,
    val title: String,
    val dueDate: LocalDate? = null,
    val dueM: Long? = null,
    val repeatMonths: Int? = null,
    val repeatM: Long? = null,
    val leadDays: Int? = null,
    val completedAt: Instant? = null,
    val notes: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    val isRecurring: Boolean get() = repeatMonths != null || repeatM != null
    val isCompleted: Boolean get() = completedAt != null
}
