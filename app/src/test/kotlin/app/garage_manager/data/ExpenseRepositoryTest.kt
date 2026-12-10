package app.garage_manager.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.garage_manager.core.model.Expense
import app.garage_manager.core.model.ExpenseCategory
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.Vehicle
import app.garage_manager.core.model.VehicleType
import app.garage_manager.data.local.GarageDatabase
import app.garage_manager.data.repository.RoomExpenseRepository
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
class ExpenseRepositoryTest {
    private lateinit var db: GarageDatabase
    private lateinit var vehicles: RoomVehicleRepository
    private lateinit var expenses: RoomExpenseRepository
    private val t0 = Instant.parse("2026-12-01T10:00:00Z")

    @Before
    fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, GarageDatabase::class.java).allowMainThreadQueries().build()
        vehicles = RoomVehicleRepository(db, db.vehicleDao(), db.odometerDao(), db.fuelDao(), db.maintenanceDao(), db.expenseDao(), db.documentDao(), db.insuranceDao(), db.reminderDao())
        expenses = RoomExpenseRepository(db, db.expenseDao())
        vehicles.create(Vehicle(id = "v1", nickname = "Ibiza", type = VehicleType.CAR, createdAt = t0, updatedAt = t0), null)
    }

    @After
    fun tearDown() = db.close()

    private fun insurance(id: String, date: String, cents: Long, currency: String = "EUR") = Expense(
        id = id, vehicleId = "v1", category = ExpenseCategory.INSURANCE, date = LocalDate.parse(date),
        amount = Money(cents, currency), description = "Policy", createdAt = t0, updatedAt = t0,
    )

    @Test
    fun roundTripNewestFirstAndUpdate() = runTest {
        expenses.save(insurance("e1", "2026-01-02", 41_000))
        expenses.save(insurance("e2", "2026-07-10", 1_500, "CHF"))

        assertEquals(listOf("e2", "e1"), expenses.observeForVehicle("v1").first().map { it.id })
        assertEquals(Money(1_500, "CHF"), expenses.get("e2")?.amount)

        expenses.save(insurance("e1", "2026-01-02", 42_000).copy(updatedAt = t0.plusSeconds(60)))
        assertEquals(Money(42_000), expenses.get("e1")?.amount)
        assertEquals(2L, db.expenseDao().getById("e1")!!.version)
    }

    @Test
    fun deleteAndVehicleCascade() = runTest {
        expenses.save(insurance("e1", "2026-01-02", 41_000))
        expenses.save(insurance("e2", "2026-02-02", 5_000))

        expenses.delete("e1", t0.plusSeconds(60))
        assertNull(expenses.get("e1"))

        vehicles.delete("v1", t0.plusSeconds(120))
        assertTrue(expenses.observeForVehicle("v1").first().isEmpty())
    }
}
