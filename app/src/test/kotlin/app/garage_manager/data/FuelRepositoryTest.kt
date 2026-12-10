package app.garage_manager.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.FuelType
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.model.Vehicle
import app.garage_manager.core.model.VehicleType
import app.garage_manager.data.local.GarageDatabase
import app.garage_manager.data.repository.RoomFuelRepository
import app.garage_manager.data.repository.RoomOdometerRepository
import app.garage_manager.data.repository.RoomVehicleRepository
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FuelRepositoryTest {
    private lateinit var db: GarageDatabase
    private lateinit var vehicles: RoomVehicleRepository
    private lateinit var odometer: RoomOdometerRepository
    private lateinit var fuel: RoomFuelRepository
    private val t0 = Instant.parse("2026-12-01T10:00:00Z")

    @Before
    fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, GarageDatabase::class.java).allowMainThreadQueries().build()
        vehicles = RoomVehicleRepository(db, db.vehicleDao(), db.odometerDao(), db.fuelDao(), db.maintenanceDao(), db.expenseDao(), db.documentDao(), db.insuranceDao(), db.reminderDao())
        odometer = RoomOdometerRepository(db.odometerDao())
        fuel = RoomFuelRepository(db, db.fuelDao(), db.odometerDao())
        vehicles.create(Vehicle(id = "v1", nickname = "Ibiza", type = VehicleType.CAR, createdAt = t0, updatedAt = t0), null)
    }

    @After
    fun tearDown() = db.close()

    private fun fillUp(id: String, readingId: String, km: Long) = FuelRecord(
        id = id, vehicleId = "v1", date = LocalDate.parse("2026-12-01"), odometerM = km, volumeMl = 24_500,
        pricePerUnitMicro = 1_559_000, total = Money(3_820), fuelType = FuelType.PETROL, fullTank = false,
        station = "Km 12", odometerReadingId = readingId, createdAt = t0, updatedAt = t0,
    )

    private fun readingFor(record: FuelRecord) = OdometerReading(
        record.odometerReadingId!!, "v1", record.date, record.odometerM, OdometerSource.FUEL, null, t0, t0,
    )

    @Test
    fun aFillUpRoundTripsAndSetsTheCurrentMileage() = runTest {
        val record = fillUp("f1", "r1", 87_804)
        fuel.add(record, readingFor(record))

        assertEquals(record, fuel.get("f1"))
        assertEquals(87_804L, vehicles.observeVehicle("v1").first()?.currentOdometerM)
        assertEquals(OdometerSource.FUEL, odometer.getReadings("v1").single().source)
    }

    @Test
    fun editingAFillUpMovesItsReading() = runTest {
        val record = fillUp("f1", "r1", 87_804)
        fuel.add(record, readingFor(record))

        fuel.update(record.copy(odometerM = 87_704, date = LocalDate.parse("2026-11-30"), updatedAt = t0.plusSeconds(60)))

        val reading = odometer.getReadings("v1").single()
        assertEquals(87_704L, reading.odometerM)
        assertEquals(LocalDate.parse("2026-11-30"), reading.date)
        assertEquals(2L, db.fuelDao().getById("f1")!!.version)
    }

    @Test
    fun deletingAFillUpDeletesItsReadingOnly() = runTest {
        val a = fillUp("f1", "r1", 87_000)
        val b = fillUp("f2", "r2", 87_804)
        fuel.add(a, readingFor(a))
        fuel.add(b, readingFor(b))

        fuel.delete("f2", t0.plusSeconds(60))

        assertNull(fuel.get("f2"))
        assertEquals(listOf("f1"), fuel.observeForVehicle("v1").first().map { it.id })
        assertEquals(listOf("r1"), odometer.getReadings("v1").map { it.id })
        assertEquals(87_000L, vehicles.observeVehicle("v1").first()?.currentOdometerM)
    }

    @Test
    fun deletingTheVehicleDeletesItsFillUps() = runTest {
        val record = fillUp("f1", "r1", 87_804)
        fuel.add(record, readingFor(record))

        vehicles.delete("v1", t0.plusSeconds(60))

        assertTrue(fuel.observeForVehicle("v1").first().isEmpty())
        assertNull(fuel.get("f1"))
    }
}
