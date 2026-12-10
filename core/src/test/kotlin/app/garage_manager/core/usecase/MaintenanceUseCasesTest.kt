package app.garage_manager.core.usecase

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.IdGenerator
import app.garage_manager.core.maintenance.MaintenanceField
import app.garage_manager.core.maintenance.MaintenanceForm
import app.garage_manager.core.maintenance.RuleField
import app.garage_manager.core.maintenance.RuleForm
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.MaintenanceRule
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.odometer.MileageCheck
import app.garage_manager.core.repository.MaintenanceRepository
import app.garage_manager.core.repository.OdometerRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

/** Mirrors the Room implementation's reading handling (create, move, delete with the record). */
private class FakeMaintenanceStore(private val now: Instant) : MaintenanceRepository, OdometerRepository {
    val records = linkedMapOf<String, MaintenanceRecord>()
    val rules = linkedMapOf<String, MaintenanceRule>()
    val readings = linkedMapOf<String, OdometerReading>()

    override fun observeRecords(vehicleId: String): Flow<List<MaintenanceRecord>> = flowOf(records.values.toList())
    override fun observeAllRecords(): Flow<List<MaintenanceRecord>> = flowOf(records.values.toList())
    override suspend fun getRecord(id: String) = records[id]
    override suspend fun saveRecord(record: MaintenanceRecord) {
        records[record.id]?.odometerReadingId?.takeIf { it != record.odometerReadingId }?.let(readings::remove)
        val readingId = record.odometerReadingId
        val km = record.odometerM
        if (readingId != null && km != null) {
            readings[readingId] = OdometerReading(readingId, record.vehicleId, record.date, km, OdometerSource.MAINTENANCE, null, now, now)
        }
        records[record.id] = record
    }
    override suspend fun deleteRecord(id: String, at: Instant) {
        records.remove(id)?.odometerReadingId?.let(readings::remove)
    }
    override fun observeRules(vehicleId: String): Flow<List<MaintenanceRule>> = flowOf(rules.values.toList())
    override fun observeAllRules(): Flow<List<MaintenanceRule>> = flowOf(rules.values.toList())
    override suspend fun getRule(id: String) = rules[id]
    override suspend fun getRules(vehicleId: String) = rules.values.filter { it.vehicleId == vehicleId }
    override suspend fun saveRule(rule: MaintenanceRule) { rules[rule.id] = rule }
    override suspend fun deleteRule(id: String, at: Instant) { rules.remove(id) }

    override fun observeReadings(vehicleId: String): Flow<List<OdometerReading>> = flowOf(readings.values.toList())
    override fun observeAllReadings(): Flow<List<OdometerReading>> = flowOf(readings.values.toList())
    override suspend fun getReadings(vehicleId: String) = readings.values.filter { it.vehicleId == vehicleId }
    override suspend fun add(reading: OdometerReading) { readings[reading.id] = reading }
    override suspend fun updateReading(reading: OdometerReading) { readings[reading.id] = reading }
    override suspend fun deleteReading(id: String, at: Instant) { readings.remove(id) }
}

class MaintenanceUseCasesTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-03T10:00:00Z"), ZoneOffset.UTC)
    private val today = LocalDate.parse("2026-12-03")
    private var counter = 0
    private val ids = IdGenerator { "id-${++counter}" }
    private val store = FakeMaintenanceStore(clock.instant())
    private val save = SaveMaintenance(store, store, ids, clock)
    private val saveRule = SaveMaintenanceRule(store, ids, clock)

    private fun oilChange(km: String = "87.412", cost: String = "134,00") = MaintenanceForm(
        category = MaintenanceCategory.ENGINE_OIL, date = today, odometer = km, workshop = " Talleres ", cost = cost,
    )

    @Test
    fun aRecordWithAnOdometerValueCreatesAReading() = runTest {
        assertEquals(SaveMaintenance.Result.Saved("id-1"), save("v1", oilChange()))

        val record = store.records.getValue("id-1")
        assertEquals("Talleres", record.workshop)
        assertEquals(Money(13_400), record.cost)
        assertEquals("id-2", record.odometerReadingId)
        assertEquals(OdometerSource.MAINTENANCE, store.readings.getValue("id-2").source)
    }

    @Test
    fun aRecordWithoutAnOdometerValueHasNoReading() = runTest {
        save("v1", oilChange(km = "", cost = ""))
        assertNull(store.records.getValue("id-1").odometerReadingId)
        assertEquals(0, store.readings.size)
    }

    @Test
    fun removingTheOdometerValueRemovesTheReading() = runTest {
        save("v1", oilChange())
        save("v1", oilChange(km = ""), existingId = "id-1")
        assertNull(store.records.getValue("id-1").odometerReadingId)
        assertEquals(0, store.readings.size)
    }

    @Test
    fun editingKeepsTheSameReadingAndSkipsItsOwnValueInTheCheck() = runTest {
        save("v1", oilChange(km = "87412"))
        assertIs<SaveMaintenance.Result.Saved>(save("v1", oilChange(km = "87000"), existingId = "id-1"))
        assertEquals(87_000_000L, store.readings.getValue("id-2").odometerM)
        assertEquals(1, store.readings.size)
    }

    @Test
    fun aLowerOdometerNeedsConfirmation() = runTest {
        save("v1", oilChange(km = "87412"))
        val result = save("v1", oilChange(km = "80000").copy(category = MaintenanceCategory.TIRES))
        assertIs<SaveMaintenance.Result.NeedsConfirmation>(result)
        assertIs<MileageCheck.LowerThanEarlier>(result.check)
        assertEquals(1, store.records.size)
    }

    @Test
    fun theCategoryIsRequired() = runTest {
        assertEquals(
            SaveMaintenance.Result.Invalid(mapOf(MaintenanceField.CATEGORY to FieldError.REQUIRED)),
            save("v1", oilChange().copy(category = null)),
        )
    }

    @Test
    fun aScheduleNeedsAnInterval() = runTest {
        assertEquals(
            SaveMaintenanceRule.Result.Invalid(mapOf(RuleField.INTERVAL_MONTHS to FieldError.INTERVAL_REQUIRED)),
            saveRule("v1", RuleForm(category = MaintenanceCategory.ENGINE_OIL)),
        )
    }

    @Test
    fun oneSchedulePerCategory() = runTest {
        val form = RuleForm(category = MaintenanceCategory.ENGINE_OIL, intervalMonths = "12", interval = "15.000")
        assertEquals(SaveMaintenanceRule.Result.Saved("id-1"), saveRule("v1", form))
        assertEquals(15_000_000L, store.rules.getValue("id-1").intervalM)

        assertEquals(
            SaveMaintenanceRule.Result.Invalid(mapOf(RuleField.CATEGORY to FieldError.ALREADY_SCHEDULED)),
            saveRule("v1", form),
        )
        // Editing the same schedule is not a clash; another vehicle may have its own.
        assertIs<SaveMaintenanceRule.Result.Saved>(saveRule("v1", form.copy(intervalMonths = "24"), existingId = "id-1"))
        assertIs<SaveMaintenanceRule.Result.Saved>(saveRule("v2", form))
    }

    @Test
    fun badIntervalsAreRejected() = runTest {
        val result = saveRule("v1", RuleForm(category = MaintenanceCategory.TIRES, intervalMonths = "0", interval = "lots"))
        assertEquals(
            SaveMaintenanceRule.Result.Invalid(
                mapOf(RuleField.INTERVAL_MONTHS to FieldError.MUST_BE_POSITIVE, RuleField.INTERVAL_KM to FieldError.INVALID_NUMBER),
            ),
            result,
        )
    }
}
