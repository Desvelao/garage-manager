package app.garage_manager.ui

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.garage_manager.core.common.IdGenerator
import app.garage_manager.core.fuel.EnergyUnit
import app.garage_manager.core.fuel.FuelForm
import app.garage_manager.core.model.FuelType
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.model.Vehicle
import app.garage_manager.core.model.VehicleType
import app.garage_manager.core.odometer.MileageCheck
import app.garage_manager.core.settings.UnitSystem
import app.garage_manager.core.usecase.SaveFuelEntry
import app.garage_manager.data.local.GarageDatabase
import app.garage_manager.data.repository.RoomFuelRepository
import app.garage_manager.data.repository.RoomOdometerRepository
import app.garage_manager.data.repository.RoomVehicleRepository
import app.garage_manager.data.settings.SettingsRepository
import app.garage_manager.ui.components.FORM_KEY
import app.garage_manager.ui.fuel.FUEL_ID_ARG
import app.garage_manager.ui.fuel.FuelEditViewModel
import app.garage_manager.ui.garage.VEHICLE_ID_ARG
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The fill-up editor end to end: save, the mileage warning and its confirmation, delete, and a restored form. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FuelEditViewModelTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneOffset.UTC)
    private val today = LocalDate.parse("2026-12-04")
    private val t0 = Instant.parse("2026-12-01T10:00:00Z")
    private val counter = AtomicInteger()
    private val ids = IdGenerator { "id-${counter.incrementAndGet()}" }
    private lateinit var db: GarageDatabase
    private lateinit var vehicles: RoomVehicleRepository
    private lateinit var odometer: RoomOdometerRepository
    private lateinit var fuel: RoomFuelRepository
    private lateinit var settings: SettingsRepository

    @Before
    fun setUp() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Direct executors: Room's work runs inline, so each view model call has finished when it returns.
        db = Room.inMemoryDatabaseBuilder(context, GarageDatabase::class.java)
            .allowMainThreadQueries().setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }.build()
        vehicles = RoomVehicleRepository(
            db, db.vehicleDao(), db.odometerDao(), db.fuelDao(), db.maintenanceDao(), db.expenseDao(), db.documentDao(),
            db.insuranceDao(), db.reminderDao(),
        )
        odometer = RoomOdometerRepository(db.odometerDao())
        fuel = RoomFuelRepository(db, db.fuelDao(), db.odometerDao())
        val prefs = File(context.filesDir, "test-${System.nanoTime()}.preferences_pb")
        settings = SettingsRepository(PreferenceDataStoreFactory.create { prefs })
        settings.setUnitSystem(UnitSystem.METRIC)
        vehicles.create(
            Vehicle(id = "v1", nickname = "Ibiza", type = VehicleType.CAR, createdAt = t0, updatedAt = t0),
            OdometerReading("o1", "v1", LocalDate.parse("2026-12-01"), 50_000_000, OdometerSource.INITIAL, createdAt = t0, updatedAt = t0),
        )
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun viewModel(vararg args: Pair<String, Any?>) = FuelEditViewModel(
        SavedStateHandle(mapOf(VEHICLE_ID_ARG to "v1", *args)), vehicles, fuel, SaveFuelEntry(fuel, odometer, ids, clock), settings,
        clock,
    )

    private fun FuelEditViewModel.fill(km: String) = update { it.copy(odometer = km, quantity = "40", total = "60") }

    private suspend fun runsOn(type: FuelType?) {
        val vehicle = vehicles.getVehicle("v1")!!
        vehicles.update(vehicle.copy(fuelType = type))
    }

    @Test
    fun anElectricCarOnlyCharges() = runTest {
        runsOn(FuelType.ELECTRIC)
        val vm = viewModel()
        assertEquals(listOf(FuelType.ELECTRIC), vm.fuelTypeOptions)
        assertFalse(vm.allowNoFuelType)
        assertEquals(FuelType.ELECTRIC, vm.form.fuelType)
        assertEquals(EnergyUnit.KWH, vm.form.unit)
    }

    @Test
    fun aPlugInHybridStartsWithPetrolAndCanCharge() = runTest {
        runsOn(FuelType.PLUG_IN_HYBRID)
        val vm = viewModel()
        assertEquals(listOf(FuelType.PETROL, FuelType.DIESEL, FuelType.ELECTRIC), vm.fuelTypeOptions)
        assertEquals(FuelType.PETROL, vm.form.fuelType)
    }

    @Test
    fun aVehicleWithoutAFuelTypeOffersEveryEnergyAndNone() = runTest {
        val vm = viewModel()
        assertTrue(vm.allowNoFuelType)
        assertNull(vm.form.fuelType)
        assertFalse(FuelType.HYBRID in vm.fuelTypeOptions)
    }

    @Test
    fun anOlderFillUpKeepsItsOwnTypeWhenEdited() = runTest {
        val create = viewModel()
        create.update { it.copy(fuelType = FuelType.DIESEL) }
        create.fill("50600")
        create.save()
        runsOn(FuelType.PETROL)
        val vm = viewModel(FUEL_ID_ARG to fuel.observeForVehicle("v1").first().single().id)
        assertEquals(listOf(FuelType.PETROL, FuelType.DIESEL), vm.fuelTypeOptions)
    }

    @Test
    fun usUnitsAreTypedInMilesAndGallonsAndStoredMetric() = runTest {
        settings.setUnitSystem(UnitSystem.US)
        val vm = viewModel()
        vm.update { it.copy(odometer = "31100", quantity = "10", pricePerUnit = "3.459") }
        vm.save()
        assertTrue(vm.finished)
        val saved = fuel.observeForVehicle("v1").first().single()
        assertEquals(50_050_598L, saved.odometerM) // 31 100 mi, to the metre
        assertEquals(37_854L, saved.volumeMl) // 10 gal
        val edit = viewModel(FUEL_ID_ARG to saved.id)
        assertEquals("31100", edit.form.odometer)
        assertEquals("10", edit.form.quantity)
        assertEquals("3.459", edit.form.pricePerUnit)
    }

    @Test
    fun aNewFillUpIsSavedAndTheScreenCloses() = runTest {
        val vm = viewModel()
        assertTrue(vm.loaded)
        assertEquals(50_000_000L, vm.lastOdometerM)
        vm.fill("50600")
        vm.save()
        assertTrue(vm.finished)
        val saved = fuel.observeForVehicle("v1").first().single()
        assertEquals(50_600_000L, saved.odometerM)
        assertTrue(odometer.getReadings("v1").any { it.odometerM == 50_600_000L && it.source == OdometerSource.FUEL })
    }

    @Test
    fun aMileageThatDoesNotFitAsksFirstThenSavesOnConfirmation() = runTest {
        val vm = viewModel()
        vm.fill("40000")
        vm.save()
        assertFalse(vm.finished)
        assertTrue(vm.warning is MileageCheck.LowerThanEarlier)
        vm.save() // the confirmed save
        assertTrue(vm.finished)
    }

    @Test
    fun editingTheFormClearsTheWarning() = runTest {
        val vm = viewModel()
        vm.fill("40000")
        vm.save()
        vm.update { it.copy(odometer = "51000") }
        assertNull(vm.warning)
    }

    @Test
    fun deletingCloses() = runTest {
        val create = viewModel()
        create.fill("50600")
        create.save()
        val id = fuel.observeForVehicle("v1").first().single().id

        val vm = viewModel(FUEL_ID_ARG to id)
        assertEquals("50600", vm.form.odometer)
        vm.delete()
        assertTrue(vm.finished)
        assertTrue(fuel.observeForVehicle("v1").first().isEmpty())
    }

    @Test
    fun aRestoredFormIsKeptInsteadOfTheVehiclesDefaults() = runTest {
        val typed = FuelForm(date = today, odometer = "50700", station = "Repsol")
        val vm = viewModel(FORM_KEY to typed)
        assertEquals(typed, vm.form)
    }
}
