package app.garage_manager.notify

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import app.garage_manager.core.model.InsurancePolicy
import app.garage_manager.core.model.Vehicle
import app.garage_manager.core.model.VehicleType
import app.garage_manager.data.local.GarageDatabase
import app.garage_manager.data.repository.GarageDataSource
import app.garage_manager.data.repository.RoomDocumentRepository
import app.garage_manager.data.repository.RoomExpenseRepository
import app.garage_manager.data.repository.RoomFuelRepository
import app.garage_manager.data.repository.RoomInsuranceRepository
import app.garage_manager.data.repository.RoomMaintenanceRepository
import app.garage_manager.data.repository.RoomOdometerRepository
import app.garage_manager.data.repository.RoomReminderRepository
import app.garage_manager.data.repository.RoomVehicleRepository
import app.garage_manager.data.settings.SettingsRepository
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ReminderWorkerTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var db: GarageDatabase
    private lateinit var settings: SettingsRepository
    private lateinit var data: GarageDataSource
    private val t0 = Instant.parse("2026-12-01T10:00:00Z")
    private val clock = Clock.fixed(Instant.parse("2026-12-04T09:00:00Z"), ZoneOffset.UTC)

    @Before
    fun setUp() = runTest {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Notifications.createChannel(context)
        db = Room.inMemoryDatabaseBuilder(context, GarageDatabase::class.java).allowMainThreadQueries().build()
        val prefs = File(context.filesDir, "test-${System.nanoTime()}.preferences_pb")
        settings = SettingsRepository(PreferenceDataStoreFactory.create { prefs })
        val vehicles = RoomVehicleRepository(
            db, db.vehicleDao(), db.odometerDao(), db.fuelDao(), db.maintenanceDao(), db.expenseDao(), db.documentDao(),
            db.insuranceDao(), db.reminderDao(),
        )
        val insurance = RoomInsuranceRepository(db, db.insuranceDao(), db.odometerDao())
        data = GarageDataSource(
            vehicles, RoomFuelRepository(db, db.fuelDao(), db.odometerDao()), RoomMaintenanceRepository(db, db.maintenanceDao(), db.odometerDao()),
            RoomExpenseRepository(db, db.expenseDao()), insurance, RoomDocumentRepository(db, db.documentDao()),
            RoomReminderRepository(db, db.reminderDao()), RoomOdometerRepository(db.odometerDao()),
        )
        vehicles.create(Vehicle(id = "v1", nickname = "Ibiza", type = VehicleType.CAR, createdAt = t0, updatedAt = t0), null)
        insurance.savePolicy(
            InsurancePolicy("p1", "v1", "Mapfre", startDate = LocalDate.parse("2025-12-10"), expiryDate = LocalDate.parse("2026-12-10"), createdAt = t0, updatedAt = t0),
        )
    }

    @After
    fun tearDown() = db.close()

    private suspend fun runWorker() {
        val worker = TestListenableWorkerBuilder<ReminderWorker>(context)
            .setWorkerFactory(object : WorkerFactory() {
                override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker =
                    ReminderWorker(appContext, workerParameters, data, settings, clock)
            })
            .build()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
    }

    private fun posted() = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications

    @Test
    fun notifiesOnceForADeadlineThatIsDueSoon() = runTest {
        runWorker()
        assertEquals(1, posted().size)
        context.getSystemService(NotificationManager::class.java).cancelAll()
        runWorker()
        assertEquals(0, posted().size)
    }

    @Test
    fun nothingWhenTurnedOff() = runTest {
        settings.setNotificationsEnabled(false)
        runWorker()
        assertEquals(0, posted().size)
    }
}
