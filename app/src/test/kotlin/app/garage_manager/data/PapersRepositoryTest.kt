package app.garage_manager.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.garage_manager.core.model.Document
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.model.DocumentFile
import app.garage_manager.core.model.DocumentFileType
import app.garage_manager.core.model.Inspection
import app.garage_manager.core.model.InspectionResult
import app.garage_manager.core.model.InsurancePolicy
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.model.Reminder
import app.garage_manager.core.model.ReminderCategory
import app.garage_manager.core.model.Vehicle
import app.garage_manager.core.model.VehicleType
import app.garage_manager.core.usecase.CompleteReminder
import app.garage_manager.data.local.GarageDatabase
import app.garage_manager.data.repository.RoomDocumentRepository
import app.garage_manager.data.repository.RoomInsuranceRepository
import app.garage_manager.data.repository.RoomOdometerRepository
import app.garage_manager.data.repository.RoomReminderRepository
import app.garage_manager.data.repository.RoomVehicleRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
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
class PapersRepositoryTest {
    private lateinit var db: GarageDatabase
    private lateinit var vehicles: RoomVehicleRepository
    private lateinit var insurance: RoomInsuranceRepository
    private lateinit var documents: RoomDocumentRepository
    private lateinit var reminders: RoomReminderRepository
    private lateinit var odometer: RoomOdometerRepository
    private val t0 = Instant.parse("2026-12-01T10:00:00Z")

    @Before
    fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, GarageDatabase::class.java).allowMainThreadQueries().build()
        vehicles = RoomVehicleRepository(
            db, db.vehicleDao(), db.odometerDao(), db.fuelDao(), db.maintenanceDao(), db.expenseDao(), db.documentDao(),
            db.insuranceDao(), db.reminderDao(),
        )
        insurance = RoomInsuranceRepository(db, db.insuranceDao(), db.odometerDao())
        documents = RoomDocumentRepository(db, db.documentDao())
        reminders = RoomReminderRepository(db, db.reminderDao())
        odometer = RoomOdometerRepository(db.odometerDao())
        vehicles.create(Vehicle(id = "v1", nickname = "Ibiza", type = VehicleType.CAR, createdAt = t0, updatedAt = t0), null)
    }

    @After
    fun tearDown() = db.close()

    private fun inspection(km: Long?, readingId: String?) = Inspection(
        "i1", "v1", LocalDate.parse("2026-11-20"), InspectionResult.FAVOURABLE, LocalDate.parse("2028-11-20"), km,
        cost = Money(4_500), odometerReadingId = readingId, createdAt = t0, updatedAt = t0,
    )

    @Test
    fun inspectionOwnsItsOdometerReading() = runTest {
        insurance.saveInspection(inspection(87_000, "r1"))
        assertEquals(OdometerSource.INSPECTION, odometer.getReadings("v1").single().source)

        insurance.saveInspection(inspection(87_100, "r1"))
        assertEquals(87_100L, odometer.getReadings("v1").single().odometerM)

        insurance.saveInspection(inspection(null, null))
        assertTrue(odometer.getReadings("v1").isEmpty())

        insurance.saveInspection(inspection(87_200, "r2"))
        insurance.deleteInspection("i1", t0)
        assertNull(insurance.getInspection("i1"))
        assertTrue(odometer.getReadings("v1").isEmpty())
    }

    @Test
    fun deletingTheVehicleTombstonesItsPapers() = runTest {
        insurance.savePolicy(InsurancePolicy("p1", "v1", "Mapfre", null, LocalDate.parse("2026-01-01"), LocalDate.parse("2027-01-01"), createdAt = t0, updatedAt = t0))
        documents.save(
            Document(
                id = "d1", vehicleId = "v1", category = DocumentCategory.ITV, name = "ITV", tags = listOf("itv", "2026"),
                files = listOf(DocumentFile("f1", "d1.pdf", DocumentFileType.PDF, 10, "a".repeat(64))), createdAt = t0, updatedAt = t0,
            ),
        )
        reminders.save(Reminder("r1", "v1", ReminderCategory.VEHICLE_TAX, "Tax", dueDate = LocalDate.parse("2027-03-01"), createdAt = t0, updatedAt = t0))
        assertEquals(listOf("itv", "2026"), documents.get("d1")?.tags)

        vehicles.delete("v1", t0)

        assertTrue(insurance.observeAllPolicies().first().isEmpty())
        assertTrue(documents.observeAll().first().isEmpty())
        assertTrue(reminders.observeAll().first().isEmpty())
        // Tombstones, not removed rows: they stay for sync and backups.
        assertEquals(1, db.backupDao().documents().count { it.deletedAt != null })
    }

    @Test
    fun completingARecurringReminderCreatesTheNextOne() = runTest {
        reminders.save(
            Reminder("r1", "v1", ReminderCategory.VEHICLE_TAX, "Tax", dueDate = LocalDate.parse("2026-12-10"), repeatMonths = 12, createdAt = t0, updatedAt = t0),
        )
        val clock = Clock.fixed(Instant.parse("2026-12-05T09:00:00Z"), ZoneOffset.UTC)
        val nextId = CompleteReminder(reminders, { "r2" }, clock)("r1", currentM = null)

        assertEquals("r2", nextId)
        assertTrue(reminders.get("r1")!!.isCompleted)
        assertEquals(LocalDate.parse("2027-12-10"), reminders.get("r2")?.dueDate)
        // Open first, then done.
        assertEquals(listOf("r2", "r1"), reminders.observeForVehicle("v1").first().map { it.id })
        assertNull(CompleteReminder(reminders, { "r3" }, clock)("r1", null))
    }
}
