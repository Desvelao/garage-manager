package app.garage_manager.core.usecase

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.IdGenerator
import app.garage_manager.core.model.Reminder
import app.garage_manager.core.reminder.ReminderField
import app.garage_manager.core.reminder.ReminderForm
import app.garage_manager.core.repository.ReminderRepository
import java.time.Clock
import java.time.LocalDate

class SaveReminder(
    private val reminders: ReminderRepository,
    private val ids: IdGenerator,
    private val clock: Clock,
) {
    sealed interface Result {
        data class Saved(val id: String) : Result
        data class Invalid(val errors: Map<ReminderField, FieldError>) : Result
        data object NotFound : Result
    }

    suspend operator fun invoke(vehicleId: String, form: ReminderForm, existingId: String? = null): Result {
        val errors = form.validate()
        if (errors.isNotEmpty()) return Result.Invalid(errors)
        val existing = existingId?.let { reminders.get(it) ?: return Result.NotFound }
        val now = clock.instant()
        val base = existing ?: Reminder(
            id = ids.newId(),
            vehicleId = vehicleId,
            category = checkNotNull(form.category),
            title = form.title.trim(),
            createdAt = now,
            updatedAt = now,
        )
        val reminder = form.applyTo(base, updatedAt = now)
        reminders.save(reminder)
        return Result.Saved(reminder.id)
    }
}

/**
 * Marks a reminder done. A recurring one gets its next occurrence: the due date moves on by [Reminder.repeatMonths]
 * from the later of the old due date and today (a late completion does not leave the next one already overdue;
 * a due date on the last day of its month stays on the last day of the month), and
 * the mileage moves on by [Reminder.repeatM] from the later of the old due mileage and [currentM]. A limit with no
 * repeat interval is dropped from the next occurrence.
 */
class CompleteReminder(
    private val reminders: ReminderRepository,
    private val ids: IdGenerator,
    private val clock: Clock,
) {
    /** The next occurrence's id, or null when there is none (one-off, already completed or not found). */
    suspend operator fun invoke(id: String, currentM: Long?): String? {
        val reminder = reminders.get(id)?.takeIf { !it.isCompleted } ?: return null
        val now = clock.instant()
        val next = next(reminder, LocalDate.now(clock), currentM)?.copy(id = ids.newId(), createdAt = now, updatedAt = now)
        reminders.complete(reminder.copy(completedAt = now, updatedAt = now), next)
        return next?.id
    }

    companion object {
        /** The next occurrence's due values (id and times still to be set), or null for a one-off reminder. */
        fun next(reminder: Reminder, today: LocalDate, currentM: Long?): Reminder? {
            if (!reminder.isRecurring) return null
            // A limit without a repeat interval does not carry over: it would be in the past at once.
            val nextDate = reminder.repeatMonths?.let { months ->
                val from = listOfNotNull(reminder.dueDate, today).max()
                val moved = from.plusMonths(months.toLong())
                // A reminder due at the end of a month stays at the end of the month: otherwise one due on the 31st
                // would be clamped to the 28th in February and never come back.
                if (from == reminder.dueDate && from.dayOfMonth == from.lengthOfMonth()) moved.withDayOfMonth(moved.lengthOfMonth()) else moved
            }
            val nextM = reminder.repeatM?.let { metres ->
                listOfNotNull(reminder.dueM, currentM).maxOrNull()?.plus(metres)
            }
            if (nextDate == null && nextM == null) return null
            return reminder.copy(dueDate = nextDate, dueM = nextM, completedAt = null)
        }
    }
}
