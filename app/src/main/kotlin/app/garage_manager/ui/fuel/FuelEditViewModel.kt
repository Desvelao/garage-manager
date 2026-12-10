package app.garage_manager.ui.fuel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.garage_manager.core.common.FieldError
import app.garage_manager.core.fuel.FuelField
import app.garage_manager.core.fuel.FuelForm
import app.garage_manager.core.fuel.defaultFillUpType
import app.garage_manager.core.fuel.fillUpTypes
import app.garage_manager.core.model.FuelType
import app.garage_manager.core.odometer.MileageCheck
import app.garage_manager.core.repository.FuelRepository
import app.garage_manager.core.repository.VehicleRepository
import app.garage_manager.core.usecase.SaveFuelEntry
import app.garage_manager.data.settings.SettingsRepository
import app.garage_manager.ui.components.FORM_KEY
import app.garage_manager.ui.components.SavedState
import app.garage_manager.ui.garage.VEHICLE_ID_ARG
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

const val FUEL_ID_ARG = "fuelId"

@HiltViewModel
class FuelEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    vehicles: VehicleRepository,
    private val fuel: FuelRepository,
    private val saveFuelEntry: SaveFuelEntry,
    private val settings: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {
    val vehicleId: String = checkNotNull(savedState[VEHICLE_ID_ARG])
    private val fuelId: String? = savedState[FUEL_ID_ARG]
    val isNew = fuelId == null

    private val formState = SavedState(savedState, FORM_KEY, FuelForm(date = LocalDate.now(clock)))
    var form by formState
        private set
    var errors by mutableStateOf<Map<FuelField, FieldError>>(emptyMap())
        private set

    /** Set when the odometer value does not fit the history: the next save is the confirmed one. */
    var warning by mutableStateOf<MileageCheck?>(null)
        private set
    var loaded by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set

    /** The vehicle's latest reading, shown as a hint when adding. */
    var lastOdometerM by mutableStateOf<Long?>(null)
        private set

    /**
     * The fuel types this vehicle can log (its own, or the ones that work with it), plus the record's own type when an
     * older fill-up has another one, so editing never drops it.
     */
    var fuelTypeOptions by mutableStateOf<List<FuelType>>(emptyList())
        private set

    /** Whether "no type" can be chosen: only when the vehicle does not say what it runs on. */
    var allowNoFuelType by mutableStateOf(true)
        private set

    /** True once saved, deleted, or found missing: the screen closes. */
    var finished by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            val summary = vehicles.observeVehicle(vehicleId).first()
            val vehicleType = summary?.vehicle?.fuelType
            val units = settings.unitSystem.first()
            allowNoFuelType = vehicleType == null || vehicleType == FuelType.OTHER
            if (fuelId == null) {
                lastOdometerM = summary?.currentOdometerM
                // A new fill-up starts with the vehicle's usual energy, typed in the user's units.
                if (!formState.restored) form = form.copy(fuelType = vehicleType.defaultFillUpType(), units = units)
            } else if (!formState.restored) {
                val record = fuel.get(fuelId)
                if (record == null) finished = true else form = FuelForm.from(record, units)
            }
            fuelTypeOptions = vehicleType.fillUpTypes().let { types ->
                val own = form.fuelType
                if (own != null && own !in types) types + own else types
            }
            loaded = true
        }
    }

    fun update(change: (FuelForm) -> FuelForm) {
        form = change(form)
        warning = null
        if (errors.isNotEmpty()) errors = form.validate(LocalDate.now(clock))
    }

    fun save() {
        if (saving) return
        saving = true
        viewModelScope.launch {
            when (val result = saveFuelEntry(vehicleId, form, fuelId, confirmed = warning != null)) {
                is SaveFuelEntry.Result.Saved -> finished = true
                is SaveFuelEntry.Result.NeedsConfirmation -> warning = result.check
                is SaveFuelEntry.Result.Invalid -> errors = result.errors
                SaveFuelEntry.Result.NotFound -> finished = true
            }
            saving = false
        }
    }

    fun delete() {
        val id = fuelId ?: return
        viewModelScope.launch {
            fuel.delete(id, clock.instant())
            finished = true
        }
    }
}
