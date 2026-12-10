package app.garage_manager.core.usecase

import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.IdGenerator
import app.garage_manager.core.fuel.FuelField
import app.garage_manager.core.fuel.FuelForm
import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.odometer.MileageCheck
import app.garage_manager.core.repository.FuelRepository
import app.garage_manager.core.repository.OdometerRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

/** Fuel and odometer together, as the Room implementation keeps them: a fill-up owns one reading. */
private class FakeFuelStore : FuelRepository, OdometerRepository {
    val fuel = linkedMapOf<String, FuelRecord>()
    val readings = linkedMapOf<String, OdometerReading>()

    override fun observeForVehicle(vehicleId: String): Flow<List<FuelRecord>> = flowOf(fuel.values.toList())
    override fun observeAll(): Flow<List<FuelRecord>> = flowOf(fuel.values.toList())
    override suspend fun get(id: String) = fuel[id]
    override suspend fun add(record: FuelRecord, reading: OdometerReading) {
        fuel[record.id] = record
        readings[reading.id] = reading
    }
    override suspend fun update(record: FuelRecord) {
        fuel[record.id] = record
        val id = record.odometerReadingId ?: return
        readings[id] = readings.getValue(id).copy(date = record.date, odometerM = record.odometerM)
    }
    override suspend fun delete(id: String, at: Instant) {
        fuel.remove(id)?.odometerReadingId?.let(readings::remove)
    }
    override fun observeReadings(vehicleId: String): Flow<List<OdometerReading>> = flowOf(readings.values.toList())
    override fun observeAllReadings(): Flow<List<OdometerReading>> = flowOf(readings.values.toList())
    override suspend fun getReadings(vehicleId: String) = readings.values.filter { it.vehicleId == vehicleId }
    override suspend fun add(reading: OdometerReading) { readings[reading.id] = reading }
    override suspend fun updateReading(reading: OdometerReading) { readings[reading.id] = reading }
    override suspend fun deleteReading(id: String, at: Instant) { readings.remove(id) }
}

class SaveFuelEntryTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-03T10:00:00Z"), ZoneOffset.UTC)
    private val today = LocalDate.parse("2026-12-03")
    private var counter = 0
    private val store = FakeFuelStore()
    private val save = SaveFuelEntry(store, store, IdGenerator { "id-${++counter}" }, clock)

    private fun form(km: String, litres: String = "24.50", price: String = "1.559") =
        FuelForm(date = today, odometer = km, quantity = litres, pricePerUnit = price, fullTank = false, station = " Km 12 ")

    @Test
    fun aFillUpCreatesItsOdometerReading() = runTest {
        val result = save("v1", form("87804"))

        assertEquals(SaveFuelEntry.Result.Saved("id-1"), result)
        val record = store.fuel.getValue("id-1")
        assertEquals(Money(3_820), record.total)
        assertEquals("Km 12", record.station)
        assertEquals(false, record.fullTank)
        val reading = store.readings.getValue("id-2")
        assertEquals(record.odometerReadingId, reading.id)
        assertEquals(87_804_000, reading.odometerM)
        assertEquals(OdometerSource.FUEL, reading.source)
    }

    @Test
    fun aLowerOdometerNeedsConfirmation() = runTest {
        save("v1", form("87804"))

        val result = save("v1", form("80000"))
        assertIs<SaveFuelEntry.Result.NeedsConfirmation>(result)
        assertIs<MileageCheck.LowerThanEarlier>(result.check)
        assertEquals(1, store.fuel.size)

        assertIs<SaveFuelEntry.Result.Saved>(save("v1", form("80000"), confirmed = true))
        assertEquals(2, store.fuel.size)
    }

    @Test
    fun editingIsNotCheckedAgainstItsOwnReading() = runTest {
        save("v1", form("87804"))

        // Correcting a typo downwards: the old value of this same fill-up must not trigger a warning.
        val result = save("v1", form("87704", litres = "30"), existingId = "id-1")

        assertEquals(SaveFuelEntry.Result.Saved("id-1"), result)
        assertEquals(30_000, store.fuel.getValue("id-1").volumeMl)
        assertEquals(87_704_000, store.readings.getValue("id-2").odometerM)
        assertEquals(1, store.readings.size)
    }

    @Test
    fun invalidFormsAreNotSaved() = runTest {
        val result = save("v1", form("", litres = ""))
        assertEquals(
            SaveFuelEntry.Result.Invalid(mapOf(FuelField.ODOMETER to FieldError.REQUIRED, FuelField.QUANTITY to FieldError.REQUIRED)),
            result,
        )
        assertEquals(0, store.fuel.size)
    }

    @Test
    fun editingAMissingFillUpReportsNotFound() = runTest {
        assertEquals(SaveFuelEntry.Result.NotFound, save("v1", form("1"), existingId = "gone"))
    }
}
