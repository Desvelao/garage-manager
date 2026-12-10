package app.garage_manager.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.MaintenanceRule
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.model.Vehicle
import app.garage_manager.core.model.VehicleType
import app.garage_manager.data.local.GarageDatabase
import app.garage_manager.data.repository.RoomMaintenanceRepository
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
class MaintenanceRepositoryTest {
    private lateinit var db: GarageDatabase
    private lateinit var vehicles: RoomVehicleRepository
    private lateinit var odometer: RoomOdometerRepository
    private lateinit var maintenance: RoomMaintenanceRepository
    private val t0 = Instant.parse("2026-12-01T10:00:00Z")

    @Before
    fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, GarageDatabase::class.java).allowMainThreadQueries().build()
        vehicles = RoomVehicleRepository(db, db.vehicleDao(), db.odometerDao(), db.fuelDao(), db.maintenanceDao(), db.expenseDao(), db.documentDao(), db.insuranceDao(), db.reminderDao())
        odometer = RoomOdometerRepository(db.odometerDao())
        maintenance = RoomMaintenanceRepository(db, db.maintenanceDao(), db.odometerDao())
        vehicles.create(Vehicle(id = "v1", nickname = "Ibiza", type = VehicleType.CAR, createdAt = t0, updatedAt = t0), null)
    }

    @After
    fun tearDown() = db.close()

    private fun oil(km: Long?, readingId: String?) = MaintenanceRecord(
        id = "s1", vehicleId = "v1", category = MaintenanceCategory.ENGINE_OIL, description = "Oil and filter",
        date = LocalDate.parse("2026-02-12"), odometerM = km, workshop = "Talleres", cost = Money(13_400),
        nextDueDate = LocalDate.parse("2027-02-12"), nextDueM = 89_000, odometerReadingId = readingId,
        createdAt = t0, updatedAt = t0,
    )

    @Test
    fun aRecordRoundTripsAndCreatesItsReading() = runTest {
        maintenance.saveRecord(oil(74_000, "r1"))

        assertEquals(oil(74_000, "r1"), maintenance.getRecord("s1"))
        val reading = odometer.getReadings("v1").single()
        assertEquals("r1", reading.id)
        assertEquals(OdometerSource.MAINTENANCE, reading.source)
        assertEquals(74_000L, reading.odometerM)
    }

    @Test
    fun editingMovesTheReadingAndRemovingTheValueDeletesIt() = runTest {
        maintenance.saveRecord(oil(74_000, "r1"))

        maintenance.saveRecord(oil(74_500, "r1").copy(updatedAt = t0.plusSeconds(60)))
        assertEquals(74_500L, odometer.getReadings("v1").single().odometerM)
        assertEquals(2L, db.maintenanceDao().getRecord("s1")!!.version)

        maintenance.saveRecord(oil(null, null).copy(updatedAt = t0.plusSeconds(120)))
        assertTrue(odometer.getReadings("v1").isEmpty())
    }

    @Test
    fun deletingARecordDeletesItsReading() = runTest {
        maintenance.saveRecord(oil(74_000, "r1"))
        maintenance.deleteRecord("s1", t0.plusSeconds(60))
        assertNull(maintenance.getRecord("s1"))
        assertTrue(odometer.getReadings("v1").isEmpty())
    }

    @Test
    fun rulesAndRecordsGoWithTheVehicle() = runTest {
        maintenance.saveRecord(oil(74_000, "r1"))
        maintenance.saveRule(
            MaintenanceRule("m1", "v1", MaintenanceCategory.ENGINE_OIL, intervalMonths = 12, intervalM = 15_000, createdAt = t0, updatedAt = t0),
        )
        assertEquals(1, maintenance.observeAllRules().first().size)

        vehicles.delete("v1", t0.plusSeconds(60))

        assertTrue(maintenance.observeAllRules().first().isEmpty())
        assertTrue(maintenance.observeAllRecords().first().isEmpty())
    }
}
