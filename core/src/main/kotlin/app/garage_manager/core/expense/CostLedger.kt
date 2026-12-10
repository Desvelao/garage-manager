package app.garage_manager.core.expense

import app.garage_manager.core.model.Expense
import app.garage_manager.core.model.ExpenseCategory
import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.Inspection
import app.garage_manager.core.model.InsurancePolicy
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.Money
import java.time.LocalDate

enum class CostSource { MANUAL, FUEL, MAINTENANCE, INSURANCE, INSPECTION }

/** One cost of a vehicle, whatever recorded it. [sourceId] is the id of the expense, fill-up or service. */
data class CostEntry(
    val source: CostSource,
    val sourceId: String,
    val vehicleId: String,
    val category: ExpenseCategory,
    val date: LocalDate,
    val amount: Money,
    val title: String? = null,
)

/**
 * Every cost of a vehicle in one list, so nothing is entered twice: manual expenses, fill-ups (FUEL), services with a
 * cost (MAINTENANCE, or REPAIRS for repair work), insurance premiums (INSURANCE, dated on the policy's start) and ITV
 * fees (ITV). Newest first.
 */
object CostLedger {
    fun entries(
        expenses: List<Expense>,
        fuel: List<FuelRecord>,
        maintenance: List<MaintenanceRecord>,
        policies: List<InsurancePolicy> = emptyList(),
        inspections: List<Inspection> = emptyList(),
    ): List<CostEntry> {
        val manual = expenses.map {
            CostEntry(CostSource.MANUAL, it.id, it.vehicleId, it.category, it.date, it.amount, it.description)
        }
        val fills = fuel.map {
            CostEntry(CostSource.FUEL, it.id, it.vehicleId, ExpenseCategory.FUEL, it.date, it.total, it.station)
        }
        val services = maintenance.mapNotNull { record ->
            val cost = record.cost ?: return@mapNotNull null
            val category = if (record.category == MaintenanceCategory.REPAIR) ExpenseCategory.REPAIRS else ExpenseCategory.MAINTENANCE
            CostEntry(CostSource.MAINTENANCE, record.id, record.vehicleId, category, record.date, cost, record.description)
        }
        val premiums = policies.mapNotNull { policy ->
            val premium = policy.premium ?: return@mapNotNull null
            CostEntry(CostSource.INSURANCE, policy.id, policy.vehicleId, ExpenseCategory.INSURANCE, policy.startDate, premium, policy.provider)
        }
        val fees = inspections.mapNotNull { inspection ->
            val cost = inspection.cost ?: return@mapNotNull null
            CostEntry(CostSource.INSPECTION, inspection.id, inspection.vehicleId, ExpenseCategory.ITV, inspection.date, cost, inspection.station)
        }
        return (manual + fills + services + premiums + fees).sortedWith(compareByDescending<CostEntry> { it.date }.thenBy { it.source.ordinal })
    }
}
