package app.garage_manager.core.expense

import app.garage_manager.core.model.ExpenseCategory
import app.garage_manager.core.model.Money
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth

data class CategoryTotal(
    val category: ExpenseCategory,
    val amount: Money,
    /** Share of the period's total in this currency, 0–100 with one decimal. */
    val percent: BigDecimal,
)

/** Sums over cost entries. Amounts in different currencies are never added together. */
object ExpenseStats {

    /** Totals per currency for entries dated from [from] to [to], both included; largest first. */
    fun totals(entries: List<CostEntry>, from: LocalDate, to: LocalDate): List<Money> =
        entries.inPeriod(from, to)
            .groupBy { it.amount.currency }
            .map { (currency, list) -> Money(list.sumOf { it.amount.minorUnits }, currency) }
            .sortedByDescending { it.minorUnits }

    /** Per-category totals in one currency for the period, largest first. */
    fun byCategory(entries: List<CostEntry>, from: LocalDate, to: LocalDate, currency: String = Money.DEFAULT_CURRENCY): List<CategoryTotal> {
        val inCurrency = entries.inPeriod(from, to).filter { it.amount.currency == currency }
        val total = inCurrency.sumOf { it.amount.minorUnits }
        if (total == 0L) return emptyList()
        return inCurrency.groupBy { it.category }
            .map { (category, list) ->
                val sum = list.sumOf { it.amount.minorUnits }
                CategoryTotal(
                    category,
                    Money(sum, currency),
                    BigDecimal.valueOf(sum).multiply(BigDecimal(100)).divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP),
                )
            }
            .sortedByDescending { it.amount.minorUnits }
    }

    /** The twelve month totals of [year] in one currency (months without costs are zero). */
    fun byMonth(entries: List<CostEntry>, year: Int, currency: String = Money.DEFAULT_CURRENCY): Map<Month, Money> {
        val sums = entries.filter { it.date.year == year && it.amount.currency == currency }
            .groupBy { it.date.month }
            .mapValues { (_, list) -> list.sumOf { it.amount.minorUnits } }
        return Month.entries.associateWith { Money(sums[it] ?: 0L, currency) }
    }

    /** All costs in [currency] per km driven ([distanceM] is in metres), in currency units with six decimals (shown with three, after any conversion to miles); null without distance. */
    fun costPerKm(entries: List<CostEntry>, distanceM: Long, currency: String = Money.DEFAULT_CURRENCY): BigDecimal? {
        if (distanceM <= 0) return null
        val total = Money(entries.filter { it.amount.currency == currency }.sumOf { it.amount.minorUnits }, currency)
        return total.toDecimal().movePointRight(3).divide(BigDecimal.valueOf(distanceM), 6, RoundingMode.HALF_UP)
    }

    fun monthBounds(month: YearMonth): Pair<LocalDate, LocalDate> = month.atDay(1) to month.atEndOfMonth()

    fun yearBounds(year: Int): Pair<LocalDate, LocalDate> = LocalDate.of(year, 1, 1) to LocalDate.of(year, 12, 31)

    private fun List<CostEntry>.inPeriod(from: LocalDate, to: LocalDate) = filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
}
