package app.garage_manager.core.usecase

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.IdGenerator
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.model.Vehicle
import app.garage_manager.core.model.VehicleSummary
import app.garage_manager.core.odometer.MileageCheck
import app.garage_manager.core.repository.OdometerRepository
import app.garage_manager.core.repository.VehicleRepository
import app.garage_manager.core.vehicle.VehicleField
import app.garage_manager.core.vehicle.VehicleForm
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest

private class FakeStore : VehicleRepository, OdometerRepository {
    val vehicles = MutableStateFlow<Map<String, Vehicle>>(emptyMap())
    val readings = mutableListOf<OdometerReading>()

    override fun observeVehicles(): Flow<List<VehicleSummary>> = vehicles.map { m -> m.values.map { summary(it) } }
    override fun observeVehicle(id: String): Flow<VehicleSummary?> = vehicles.map { m -> m[id]?.let { summary(it) } }
    override suspend fun getVehicle(id: String) = vehicles.value[id]
    override suspend fun create(vehicle: Vehicle, initialReading: OdometerReading?) {
        vehicles.value += vehicle.id to vehicle
        initialReading?.let(readings::add)
    }
    override suspend fun update(vehicle: Vehicle) { vehicles.value += vehicle.id to vehicle }
    override suspend fun delete(id: String, at: Instant) { vehicles.value -= id }
    override fun observeReadings(vehicleId: String): Flow<List<OdometerReading>> = MutableStateFlow(readings.toList())
    override fun observeAllReadings(): Flow<List<OdometerReading>> = MutableStateFlow(readings.toList())
    override suspend fun getReadings(vehicleId: String) = readings.filter { it.vehicleId == vehicleId }
    override suspend fun add(reading: OdometerReading) { readings += reading }
    override suspend fun updateReading(reading: OdometerReading) { readings.replaceAll { if (it.id == reading.id) reading else it } }
    override suspend fun deleteReading(id: String, at: Instant) { readings.removeAll { it.id == id } }

    private fun summary(v: Vehicle) = VehicleSummary(v, readings.filter { it.vehicleId == v.id }.maxOfOrNull { it.odometerM })
}

class VehicleUseCasesTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-03T10:00:00Z"), ZoneOffset.UTC)
    private val today = LocalDate.parse("2026-12-03")
    private var counter = 0
    private val ids = IdGenerator { "id-${++counter}" }
    private val store = FakeStore()
    private val save = SaveVehicle(store, ids, clock)
    private val addReading = AddOdometerReading(store, ids, clock)

    @Test
    fun creatingAVehicleRecordsItsStartingMileage() = runTest {
        val result = save(VehicleForm(nickname = "Ibiza", initialOdometer = "87.412"))

        assertEquals(SaveVehicle.Result.Saved("id-1"), result)
        assertEquals(clock.instant(), store.vehicles.value.getValue("id-1").createdAt)
        val reading = store.readings.single()
        assertEquals(87_412_000, reading.odometerM)
        assertEquals(OdometerSource.INITIAL, reading.source)
        assertEquals(today, reading.date)
    }

    @Test
    fun noStartingMileageMeansNoReading() = runTest {
        save(VehicleForm(nickname = "Ibiza"))
        assertTrue(store.readings.isEmpty())
    }

    @Test
    fun invalidFormsAreNotSaved() = runTest {
        val result = save(VehicleForm(nickname = ""))
        assertEquals(SaveVehicle.Result.Invalid(mapOf(VehicleField.NICKNAME to FieldError.REQUIRED)), result)
        assertTrue(store.vehicles.value.isEmpty())
    }

    @Test
    fun editingKeepsTheCreationTime() = runTest {
        save(VehicleForm(nickname = "Ibiza"))
        val created = store.vehicles.value.getValue("id-1").createdAt
        val later = SaveVehicle(store, ids, Clock.offset(clock, java.time.Duration.ofDays(1)))

        later(VehicleForm(nickname = "Ibiza FR"), existingId = "id-1")

        val vehicle = store.vehicles.value.getValue("id-1")
        assertEquals("Ibiza FR", vehicle.nickname)
        assertEquals(created, vehicle.createdAt)
        assertEquals(created.plusSeconds(86_400), vehicle.updatedAt)
    }

    @Test
    fun editingAMissingVehicleReportsNotFound() = runTest {
        assertEquals(SaveVehicle.Result.NotFound, save(VehicleForm(nickname = "x"), existingId = "gone"))
    }

    @Test
    fun aReadingThatGoesDownNeedsConfirmation() = runTest {
        save(VehicleForm(nickname = "Ibiza", initialOdometer = "87412"))

        val first = addReading("id-1", today, "80000", "", confirmed = false)
        assertIs<AddOdometerReading.Result.NeedsConfirmation>(first)
        assertIs<MileageCheck.LowerThanEarlier>(first.check)
        assertEquals(1, store.readings.size)

        assertEquals(AddOdometerReading.Result.Saved, addReading("id-1", today, "80000", " typo fixed ", confirmed = true))
        assertEquals("typo fixed", store.readings.last().notes)
    }

    @Test
    fun aNormalReadingIsSavedAtOnce() = runTest {
        save(VehicleForm(nickname = "Ibiza", initialOdometer = "87412"))
        assertEquals(AddOdometerReading.Result.Saved, addReading("id-1", today, "87.804", "", confirmed = false))
        assertNull(store.readings.last().notes)
    }

    @Test
    fun readingInputIsValidated() = runTest {
        assertEquals(AddOdometerReading.Result.Invalid(FieldError.REQUIRED), addReading("v", today, " ", "", false))
        assertEquals(AddOdometerReading.Result.Invalid(FieldError.INVALID_NUMBER), addReading("v", today, "abc", "", false))
        assertEquals(
            AddOdometerReading.Result.Invalid(FieldError.DATE_IN_FUTURE),
            addReading("v", today.plusDays(1), "5", "", false),
        )
    }
}

class OdometerEditTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-03T10:00:00Z"), ZoneOffset.UTC)
    private val t0 = Instant.EPOCH
    private val store = FakeStore()
    private val save = AddOdometerReading(store, IdGenerator { "new" }, clock)
    private val delete = DeleteOdometerReading(store, clock)

    private fun reading(id: String, date: String, km: Long, source: OdometerSource = OdometerSource.MANUAL) =
        OdometerReading(id, "v", LocalDate.parse(date), km * 1000, source, createdAt = t0, updatedAt = t0)

    @Test
    fun aMistypedReadingCanBeCorrectedWithoutComparingItWithItself() = runTest {
        store.readings += reading("a", "2026-01-01", 10_000, OdometerSource.INITIAL)
        store.readings += reading("typo", "2026-06-01", 1_200_000)
        store.readings += reading("fill", "2026-09-01", 15_000, OdometerSource.FUEL)

        val result = save("v", LocalDate.parse("2026-06-01"), "12000", "fixed", confirmed = false, existingId = "typo")

        assertEquals(AddOdometerReading.Result.Saved, result)
        val fixed = store.readings.single { it.id == "typo" }
        assertEquals(12_000_000, fixed.odometerM)
        assertEquals("fixed", fixed.notes)
        assertEquals(OdometerSource.MANUAL, fixed.source)
        assertEquals(clock.instant(), fixed.updatedAt)
        assertEquals(3, store.readings.size)
    }

    @Test
    fun readingsOwnedByARecordAreNotChangedHere() = runTest {
        store.readings += reading("fill", "2026-09-01", 15_000, OdometerSource.FUEL)
        assertEquals(
            AddOdometerReading.Result.NotEditable,
            save("v", LocalDate.parse("2026-09-01"), "16000", "", confirmed = true, existingId = "fill"),
        )
        assertEquals(false, delete("v", "fill"))
        assertEquals(15_000_000, store.readings.single().odometerM)
    }

    @Test
    fun aManualReadingCanBeDeleted() = runTest {
        store.readings += reading("typo", "2026-06-01", 1_200_000)
        assertTrue(delete("v", "typo"))
        assertTrue(store.readings.isEmpty())
    }
}
