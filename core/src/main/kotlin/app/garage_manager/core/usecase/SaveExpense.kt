package app.garage_manager.core.usecase

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.IdGenerator
import app.garage_manager.core.expense.ExpenseField
import app.garage_manager.core.expense.ExpenseForm
import app.garage_manager.core.model.Expense
import app.garage_manager.core.repository.ExpenseRepository
import java.time.Clock
import java.time.LocalDate

/** Adds or edits a manual expense. */
class SaveExpense(
    private val expenses: ExpenseRepository,
    private val ids: IdGenerator,
    private val clock: Clock,
) {
    sealed interface Result {
        data class Saved(val id: String) : Result
        data class Invalid(val errors: Map<ExpenseField, FieldError>) : Result
        data object NotFound : Result
    }

    suspend operator fun invoke(vehicleId: String, form: ExpenseForm, existingId: String? = null): Result {
        val errors = form.validate(LocalDate.now(clock))
        if (errors.isNotEmpty()) return Result.Invalid(errors)

        val now = clock.instant()
        val base = if (existingId != null) {
            expenses.get(existingId) ?: return Result.NotFound
        } else {
            Expense(
                id = ids.newId(),
                vehicleId = vehicleId,
                category = checkNotNull(form.category),
                date = form.date,
                amount = checkNotNull(form.amountValue()),
                createdAt = now,
                updatedAt = now,
            )
        }
        val expense = form.applyTo(base, updatedAt = now)
        expenses.save(expense)
        return Result.Saved(expense.id)
    }
}
