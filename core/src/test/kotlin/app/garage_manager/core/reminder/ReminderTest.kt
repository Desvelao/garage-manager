package app.garage_manager.core.reminder

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.model.Reminder
import app.garage_manager.core.model.ReminderCategory
import app.garage_manager.core.usecase.CompleteReminder
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReminderTest {
    private val today = LocalDate.parse("2026-12-04")
    private val base = Reminder("r", "v", ReminderCategory.VEHICLE_TAX, "Tax", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)

    @Test
    fun needsATitleAndADateOrMileage() {
        val errors = ReminderForm(title = " ").validate()
        assertEquals(FieldError.REQUIRED, errors[ReminderField.TITLE])
        assertEquals(FieldError.DUE_REQUIRED, errors[ReminderField.DUE])
        assertEquals(emptyMap(), ReminderForm(title = "Tax", dueDistance = "120.000").validate())
        assertEquals(FieldError.MUST_BE_POSITIVE, ReminderForm(title = "Tax", dueDate = today, repeatMonths = "0").validate()[ReminderField.REPEAT_MONTHS])
    }

    @Test
    fun oneOffHasNoNextOccurrence() = assertNull(CompleteReminder.next(base.copy(dueDate = today), today, null))

    @Test
    fun recurringMovesOnFromTheDueDateWhenOnTime() {
        val next = CompleteReminder.next(base.copy(dueDate = today.plusDays(5), repeatMonths = 12), today, null)
        assertEquals(today.plusDays(5).plusYears(1), next?.dueDate)
    }

    @Test
    fun monthEndReminderDoesNotDriftAfterAShortMonth() {
        var due = LocalDate.parse("2027-01-31")
        val dates = (1..3).map {
            due = checkNotNull(CompleteReminder.next(base.copy(dueDate = due, repeatMonths = 1), LocalDate.parse("2027-01-01"), null)?.dueDate)
            due
        }
        assertEquals(listOf("2027-02-28", "2027-03-31", "2027-04-30").map(LocalDate::parse), dates)
        val mid = CompleteReminder.next(base.copy(dueDate = LocalDate.parse("2027-01-15"), repeatMonths = 1), LocalDate.parse("2027-01-01"), null)
        assertEquals(LocalDate.parse("2027-02-15"), mid?.dueDate)
    }

    @Test
    fun lateCompletionMovesOnFromToday() {
        val next = CompleteReminder.next(base.copy(dueDate = today.minusMonths(2), repeatMonths = 12), today, null)
        assertEquals(today.plusYears(1), next?.dueDate)
    }

    @Test
    fun mileageMovesOnFromTheLaterOfDueAndCurrent() {
        val next = CompleteReminder.next(base.copy(dueM = 100_000_000, repeatM = 10_000_000), today, currentM = 101_200_000)
        assertEquals(111_200_000L, next?.dueM)
        assertNull(next?.dueDate)
    }

    @Test
    fun aLimitWithoutRepeatIsDropped() {
        val next = CompleteReminder.next(base.copy(dueDate = today, dueM = 50_000_000, repeatMonths = 6), today, 49_000_000)
        assertEquals(today.plusMonths(6), next?.dueDate)
        assertNull(next?.dueM)
    }
}
