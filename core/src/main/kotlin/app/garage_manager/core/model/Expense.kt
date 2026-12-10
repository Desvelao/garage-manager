package app.garage_manager.core.model

import java.time.Instant
import java.time.LocalDate

enum class ExpenseCategory {
    FUEL,
    MAINTENANCE,
    REPAIRS,
    INSURANCE,
    VEHICLE_TAX,
    ITV,
    PARKING,
    TOLLS,
    CLEANING,
    ACCESSORIES,
    OTHER,
    ;

    companion object {
        /** Categories a manual expense can have. Fuel and maintenance costs come from fill-ups and services. */
        val manual: List<ExpenseCategory> = entries - setOf(FUEL, MAINTENANCE)
    }
}

/** A cost entered by hand (insurance, tax, parking...). Fill-ups and services are not stored here. */
data class Expense(
    val id: String,
    val vehicleId: String,
    val category: ExpenseCategory,
    val date: LocalDate,
    val amount: Money,
    val description: String? = null,
    val notes: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
)
