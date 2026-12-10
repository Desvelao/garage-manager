package app.garage_manager.ui.detail

import app.garage_manager.core.repository.ExpenseRepository
import app.garage_manager.core.repository.FuelRepository
import app.garage_manager.core.repository.InsuranceRepository
import app.garage_manager.core.repository.MaintenanceRepository
import app.garage_manager.core.repository.ReminderRepository
import java.time.Clock
import javax.inject.Inject

/** The kinds of record that have a read-only detail screen. */
enum class RecordKind { FUEL, EXPENSE, SERVICE, POLICY, INSPECTION, REMINDER }

/** Deletes a record by kind and id: the one place the row menus and the detail screen share. */
class RecordDeleter @Inject constructor(
    private val fuel: FuelRepository,
    private val maintenance: MaintenanceRepository,
    private val expenses: ExpenseRepository,
    private val insurance: InsuranceRepository,
    private val reminders: ReminderRepository,
    private val clock: Clock,
) {
    suspend fun delete(kind: RecordKind, id: String) {
        val now = clock.instant()
        when (kind) {
            RecordKind.FUEL -> fuel.delete(id, now)
            RecordKind.EXPENSE -> expenses.delete(id, now)
            RecordKind.SERVICE -> maintenance.deleteRecord(id, now)
            RecordKind.POLICY -> insurance.deletePolicy(id, now)
            RecordKind.INSPECTION -> insurance.deleteInspection(id, now)
            RecordKind.REMINDER -> reminders.delete(id, now)
        }
    }
}
