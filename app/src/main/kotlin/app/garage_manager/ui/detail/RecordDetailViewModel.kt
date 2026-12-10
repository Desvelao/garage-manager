package app.garage_manager.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.garage_manager.core.model.Expense
import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.Inspection
import app.garage_manager.core.model.InsurancePolicy
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.Reminder
import app.garage_manager.core.repository.ExpenseRepository
import app.garage_manager.core.repository.FuelRepository
import app.garage_manager.core.repository.InsuranceRepository
import app.garage_manager.core.repository.MaintenanceRepository
import app.garage_manager.core.repository.ReminderRepository
import app.garage_manager.ui.garage.VEHICLE_ID_ARG
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

const val DETAIL_KIND_ARG = "kind"
const val DETAIL_ID_ARG = "recordId"

/** The record on a detail screen. */
sealed interface DetailState {
    data object Loading : DetailState
    /** Never existed or deleted (here or elsewhere): the screen closes. */
    data object Missing : DetailState
    data class Fuel(val record: FuelRecord) : DetailState
    data class Expense(val record: app.garage_manager.core.model.Expense) : DetailState
    data class Service(val record: MaintenanceRecord) : DetailState
    data class Policy(val record: InsurancePolicy) : DetailState
    data class Inspection(val record: app.garage_manager.core.model.Inspection) : DetailState
    data class Reminder(val record: app.garage_manager.core.model.Reminder) : DetailState
}

@HiltViewModel
class RecordDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    fuel: FuelRepository,
    maintenance: MaintenanceRepository,
    expenses: ExpenseRepository,
    insurance: InsuranceRepository,
    reminders: ReminderRepository,
    private val deleter: RecordDeleter,
) : ViewModel() {
    val vehicleId: String = checkNotNull(savedState[VEHICLE_ID_ARG])
    val kind: RecordKind = RecordKind.valueOf(checkNotNull(savedState[DETAIL_KIND_ARG]))
    val id: String = checkNotNull(savedState[DETAIL_ID_ARG])

    private fun <T> Flow<List<T>>.pick(idOf: (T) -> String, wrap: (T) -> DetailState): Flow<DetailState> =
        map { list -> list.firstOrNull { idOf(it) == id }?.let(wrap) ?: DetailState.Missing }

    /** Follows the repository, so an edit shows here and a deletion closes the screen. */
    val state: StateFlow<DetailState> = when (kind) {
        RecordKind.FUEL -> fuel.observeForVehicle(vehicleId).pick({ it.id }, DetailState::Fuel)
        RecordKind.EXPENSE -> expenses.observeForVehicle(vehicleId).pick({ it.id }, DetailState::Expense)
        RecordKind.SERVICE -> maintenance.observeRecords(vehicleId).pick({ it.id }, DetailState::Service)
        RecordKind.POLICY -> insurance.observePolicies(vehicleId).pick({ it.id }, DetailState::Policy)
        RecordKind.INSPECTION -> insurance.observeInspections(vehicleId).pick({ it.id }, DetailState::Inspection)
        RecordKind.REMINDER -> reminders.observeForVehicle(vehicleId).pick({ it.id }, DetailState::Reminder)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailState.Loading)

    fun delete() {
        viewModelScope.launch { deleter.delete(kind, id) }
    }
}
