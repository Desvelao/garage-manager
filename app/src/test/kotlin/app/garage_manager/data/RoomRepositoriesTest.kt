package app.garage_manager.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.model.Vehicle
import app.garage_manager.core.model.VehicleStatus
import app.garage_manager.core.model.VehicleType
import app.garage_manager.data.local.GarageDatabase
import app.garage_manager.data.repository.RoomOdometerRepository
import app.garage_manager.data.repository.RoomVehicleRepository
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the real Room SQL on the JVM (Robolectric), against an in-memory database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomRepositoriesTest {
    private lateinit var db: GarageDatabase
    private lateinit var vehicles: RoomVehicleRepository
    private lateinit var odometer: RoomOdometerRepository
    private val t0 = Instant.parse("2026-12-01T10:00:00Z")

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, GarageDatabase::class.java).allowMainThreadQueries().build()
        vehicles = RoomVehicleRepository(db, db.vehicleDao(), db.odometerDao(), db.fuelDao(), db.maintenanceDao(), db.expenseDao(), db.documentDao(), db.insuranceDao(), db.reminderDao())
        odometer = RoomOdometerRepository(db.odometerDao())
    }

    @After
    fun tearDown() = db.close()

    private fun vehicle(id: String, nickname: String, status: VehicleStatus = VehicleStatus.ACTIVE) = Vehicle(
        id = id,
        nickname = nickname,
        type = VehicleType.CAR,
        purchasePrice = Money(1_250_050),
        registrationDate = LocalDate.parse("2019-06-14"),
        status = status,
        createdAt = t0,
        updatedAt = t0,
    )

    private fun reading(id: String, vehicleId: String, date: String, km: Long) =
        OdometerReading(id, vehicleId, LocalDate.parse(date), km, OdometerSource.MANUAL, null, t0, t0)

    @Test
    fun aVehicleRoundTripsWithAllItsFields() = runTest {
        val original = vehicle("v1", "Ibiza")
        vehicles.create(original, initialReading = null)
        assertEquals(original, vehicles.getVehicle("v1"))
    }

    @Test
    fun currentMileageIsTheLatestReadingByDate() = runTest {
        vehicles.create(vehicle("v1", "Ibiza"), reading("r1", "v1", "2026-09-01", 85_000))
        odometer.add(reading("r2", "v1", "2026-11-28", 87_412))
        // Backdated and lower: history, not the current value.
        odometer.add(reading("r3", "v1", "2026-10-01", 86_000))

        assertEquals(87_412L, vehicles.observeVehicle("v1").first()?.currentOdometerM)
        assertEquals(listOf("r2", "r3", "r1"), odometer.observeReadings("v1").first().map { it.id })
    }

    @Test
    fun aVehicleWithoutReadingsHasNoMileage() = runTest {
        vehicles.create(vehicle("v1", "Ibiza"), initialReading = null)
        assertNull(vehicles.observeVehicles().first().single().currentOdometerM)
    }

    @Test
    fun activeVehiclesComeFirstThenByName() = runTest {
        vehicles.create(vehicle("a", "zeta"), null)
        vehicles.create(vehicle("b", "Alpha", VehicleStatus.SOLD), null)
        vehicles.create(vehicle("c", "beta"), null)
        assertEquals(listOf("beta", "zeta", "Alpha"), vehicles.observeVehicles().first().map { it.vehicle.nickname })
    }

    @Test
    fun updatingBumpsTheVersion() = runTest {
        vehicles.create(vehicle("v1", "Ibiza"), null)
        vehicles.update(vehicle("v1", "Ibiza FR").copy(updatedAt = t0.plusSeconds(60)))

        val row = db.vehicleDao().getById("v1")!!
        assertEquals("Ibiza FR", row.nickname)
        assertEquals(2L, row.version)
    }

    @Test
    fun deletingLeavesTombstonesForTheVehicleAndItsReadings() = runTest {
        vehicles.create(vehicle("v1", "Ibiza"), reading("r1", "v1", "2026-09-01", 85_000))
        vehicles.create(vehicle("v2", "CB500X"), reading("r2", "v2", "2026-09-01", 23_105))
        val at = t0.plusSeconds(3_600)

        vehicles.delete("v1", at)

        assertNull(vehicles.getVehicle("v1"))
        assertEquals(listOf("CB500X"), vehicles.observeVehicles().first().map { it.vehicle.nickname })
        assertEquals(emptyList<OdometerReading>(), odometer.getReadings("v1"))
        assertEquals(1, odometer.getReadings("v2").size)
        // Rows stay, marked deleted, so a later sync can propagate the deletion.
        val tombstones = db.query("SELECT deleted_at FROM odometer_records WHERE vehicle_id = 'v1'", null)
        tombstones.use {
            it.moveToFirst()
            assertEquals(at.toEpochMilli(), it.getLong(0))
        }
    }
}
