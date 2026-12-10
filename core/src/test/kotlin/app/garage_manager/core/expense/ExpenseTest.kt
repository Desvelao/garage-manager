package app.garage_manager.core.expense

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.IdGenerator
import app.garage_manager.core.model.Expense
import app.garage_manager.core.model.ExpenseCategory
import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.Money
import app.garage_manager.core.repository.ExpenseRepository
import app.garage_manager.core.usecase.SaveExpense
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

private val T0 = Instant.EPOCH

private fun expense(id: String, category: ExpenseCategory, date: String, cents: Long, currency: String = "EUR") =
    Expense(id, "v", category, LocalDate.parse(date), Money(cents, currency), createdAt = T0, updatedAt = T0)

private fun entry(category: ExpenseCategory, date: String, cents: Long, currency: String = "EUR") =
    CostEntry(CostSource.MANUAL, "$category-$date", "v", category, LocalDate.parse(date), Money(cents, currency))

class CostLedgerTest {
    @Test
    fun allSourcesAreMergedNewestFirst() {
        val fuel = FuelRecord(
            id = "f1", vehicleId = "v", date = LocalDate.parse("2026-11-28"), odometerM = 87_412_000, volumeMl = 38_200,
            pricePerUnitMicro = 1_565_000, total = Money(5_978), fullTank = true, station = "Km 12", createdAt = T0, updatedAt = T0,
        )
        val service = MaintenanceRecord(
            id = "s1", vehicleId = "v", category = MaintenanceCategory.BRAKE_PADS, date = LocalDate.parse("2026-10-02"),
            cost = Money(13_400), createdAt = T0, updatedAt = T0,
        )
        val repair = service.copy(id = "s2", category = MaintenanceCategory.REPAIR, date = LocalDate.parse("2026-09-01"), cost = Money(25_000))
        val noCost = service.copy(id = "s3", cost = null)

        val entries = CostLedger.entries(
            listOf(expense("e1", ExpenseCategory.INSURANCE, "2026-12-01", 41_000)),
            listOf(fuel),
            listOf(service, repair, noCost),
        )

        assertEquals(listOf("e1", "f1", "s1", "s2"), entries.map { it.sourceId })
        assertEquals(
            listOf(ExpenseCategory.INSURANCE, ExpenseCategory.FUEL, ExpenseCategory.MAINTENANCE, ExpenseCategory.REPAIRS),
            entries.map { it.category },
        )
        assertEquals(listOf(CostSource.MANUAL, CostSource.FUEL, CostSource.MAINTENANCE, CostSource.MAINTENANCE), entries.map { it.source })
        assertEquals("Km 12", entries[1].title)
    }
}

class ExpenseStatsTest {
    private val entries = listOf(
        entry(ExpenseCategory.FUEL, "2026-12-01", 6_000),
        entry(ExpenseCategory.FUEL, "2026-11-15", 4_000),
        entry(ExpenseCategory.INSURANCE, "2026-03-01", 30_000),
        entry(ExpenseCategory.TOLLS, "2026-07-10", 1_500, "CHF"),
        entry(ExpenseCategory.PARKING, "2025-12-31", 200),
    )

    @Test
    fun totalsKeepCurrenciesApart() = assertEquals(
        listOf(Money(40_000), Money(1_500, "CHF")),
        ExpenseStats.totals(entries, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31")),
    )

    @Test
    fun periodIncludesBothEnds() = assertEquals(
        listOf(Money(10_000)),
        ExpenseStats.totals(entries, LocalDate.parse("2026-11-15"), LocalDate.parse("2026-12-01")),
    )

    @Test
    fun categoriesWithShares() {
        val byCategory = ExpenseStats.byCategory(entries, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"))
        assertEquals(
            listOf(
                CategoryTotal(ExpenseCategory.INSURANCE, Money(30_000), BigDecimal("75.0")),
                CategoryTotal(ExpenseCategory.FUEL, Money(10_000), BigDecimal("25.0")),
            ),
            byCategory,
        )
    }

    @Test
    fun noCostsMeansNoCategories() =
        assertEquals(emptyList(), ExpenseStats.byCategory(emptyList(), LocalDate.MIN, LocalDate.MAX))

    @Test
    fun monthsOfTheYear() {
        val months = ExpenseStats.byMonth(entries, 2026)
        assertEquals(12, months.size)
        assertEquals(Money(6_000), months[Month.DECEMBER])
        assertEquals(Money(0), months[Month.JULY]) // the CHF toll is not mixed in
    }

    @Test
    fun costPerKm() {
        assertEquals(BigDecimal("0.402000"), ExpenseStats.costPerKm(entries, distanceM = 1_000_000)) // €402.00 / 1000 km
        assertNull(ExpenseStats.costPerKm(entries, distanceM = 0))
    }
}

class ExpenseFormTest {
    private val today = LocalDate.parse("2026-12-03")

    @Test
    fun requiredFields() = assertEquals(
        mapOf(ExpenseField.CATEGORY to FieldError.REQUIRED, ExpenseField.AMOUNT to FieldError.REQUIRED),
        ExpenseForm(date = today).validate(today),
    )

    @Test
    fun badValues() = assertEquals(
        mapOf(ExpenseField.DATE to FieldError.DATE_IN_FUTURE, ExpenseField.AMOUNT to FieldError.MUST_BE_POSITIVE),
        ExpenseForm(category = ExpenseCategory.PARKING, date = today.plusDays(1), amount = "0").validate(today),
    )

    @Test
    fun theCurrencyDecidesTheDecimals() {
        assertEquals(Money(1_250, "EUR"), ExpenseForm(date = today, amount = "12,50").amountValue())
        // Yen has no minor units: "1.500" is one thousand five hundred.
        assertEquals(Money(1_500, "JPY"), ExpenseForm(date = today, amount = "1.500", currency = "JPY").amountValue())
    }

    @Test
    fun editingRoundTrips() {
        val original = expense("e1", ExpenseCategory.ITV, "2026-03-14", 4_150).copy(description = "Annual ITV")
        assertEquals(original, ExpenseForm.from(original).applyTo(original, T0))
    }
}

class SaveExpenseTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-03T10:00:00Z"), ZoneOffset.UTC)
    private val saved = linkedMapOf<String, Expense>()
    private val repo = object : ExpenseRepository {
        override fun observeForVehicle(vehicleId: String): Flow<List<Expense>> = flowOf(saved.values.toList())
        override fun observeAll(): Flow<List<Expense>> = flowOf(saved.values.toList())
        override suspend fun get(id: String) = saved[id]
        override suspend fun save(expense: Expense) { saved[expense.id] = expense }
        override suspend fun delete(id: String, at: Instant) { saved.remove(id) }
    }
    private val save = SaveExpense(repo, IdGenerator { "e1" }, clock)
    private val form = ExpenseForm(category = ExpenseCategory.INSURANCE, date = LocalDate.parse("2026-12-01"), amount = "410", description = " Policy ")

    @Test
    fun addThenEdit() = runTest {
        assertEquals(SaveExpense.Result.Saved("e1"), save("v1", form))
        assertEquals("Policy", saved.getValue("e1").description)
        assertEquals(Money(41_000), saved.getValue("e1").amount)

        assertEquals(SaveExpense.Result.Saved("e1"), save("v1", form.copy(amount = "420"), existingId = "e1"))
        assertEquals(Money(42_000), saved.getValue("e1").amount)
        assertEquals(clock.instant(), saved.getValue("e1").createdAt)
    }

    @Test
    fun invalidAndMissing() = runTest {
        assertEquals(SaveExpense.Result.Invalid(mapOf(ExpenseField.AMOUNT to FieldError.REQUIRED)), save("v1", form.copy(amount = "")))
        assertEquals(SaveExpense.Result.NotFound, save("v1", form, existingId = "gone"))
        assertEquals(0, saved.size)
    }
}
