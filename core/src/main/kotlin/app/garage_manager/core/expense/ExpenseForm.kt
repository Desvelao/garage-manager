package app.garage_manager.core.expense

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.Numbers
import app.garage_manager.core.model.Expense
import app.garage_manager.core.model.ExpenseCategory
import app.garage_manager.core.model.Money
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate

enum class ExpenseField { CATEGORY, DATE, AMOUNT }

/** A manual expense as typed. Category, date and a positive amount are required. */
data class ExpenseForm(
    val category: ExpenseCategory? = null,
    val date: LocalDate,
    val amount: String = "",
    val currency: String = Money.DEFAULT_CURRENCY,
    val description: String = "",
    val notes: String = "",
) : Serializable {
    fun validate(today: LocalDate): Map<ExpenseField, FieldError> = buildMap {
        if (category == null) put(ExpenseField.CATEGORY, FieldError.REQUIRED)
        if (date.isAfter(today)) put(ExpenseField.DATE, FieldError.DATE_IN_FUTURE)
        val money = amountValue()
        when {
            amount.isBlank() -> put(ExpenseField.AMOUNT, FieldError.REQUIRED)
            money == null -> put(ExpenseField.AMOUNT, FieldError.INVALID_AMOUNT)
            money.minorUnits == 0L -> put(ExpenseField.AMOUNT, FieldError.MUST_BE_POSITIVE)
        }
    }

    /** Parsed with the currency's own decimals (two for EUR, none for JPY...). */
    fun amountValue(): Money? = Numbers.parseMoney(amount, currency)

    /** Call only after [validate] returned no errors. */
    fun applyTo(base: Expense, updatedAt: Instant) = base.copy(
        category = checkNotNull(category),
        date = date,
        amount = checkNotNull(amountValue()),
        description = description.trim().ifEmpty { null },
        notes = notes.trim().ifEmpty { null },
        updatedAt = updatedAt,
    )

    companion object {
        /** Currencies offered in the form; EUR first (the default). */
        val CURRENCIES = listOf("EUR", "USD", "GBP", "CHF")

        fun from(expense: Expense) = ExpenseForm(
            category = expense.category,
            date = expense.date,
            amount = expense.amount.toDecimal().toPlainString(),
            currency = expense.amount.currency,
            description = expense.description.orEmpty(),
            notes = expense.notes.orEmpty(),
        )
    }
}
