package app.garage_manager.ui.maintenance

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.garage_manager.core.common.FieldError
import app.garage_manager.core.maintenance.MaintenanceField
import app.garage_manager.core.maintenance.MaintenanceForm
import app.garage_manager.core.maintenance.RuleField
import app.garage_manager.core.maintenance.RuleForm
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.odometer.MileageCheck
import app.garage_manager.core.model.Document
import app.garage_manager.core.model.DocumentOwnerType
import app.garage_manager.core.repository.DocumentRepository
import app.garage_manager.core.repository.MaintenanceRepository
import app.garage_manager.core.repository.VehicleRepository
import app.garage_manager.core.usecase.SaveMaintenance
import app.garage_manager.core.usecase.SaveMaintenanceRule
import app.garage_manager.data.settings.SettingsRepository
import app.garage_manager.ui.components.FORM_KEY
import app.garage_manager.ui.components.SavedState
import app.garage_manager.ui.garage.VEHICLE_ID_ARG
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

const val RECORD_ID_ARG = "recordId"
const val RULE_ID_ARG = "ruleId"
const val CATEGORY_ARG = "category"

@HiltViewModel
class MaintenanceEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    vehicles: VehicleRepository,
    private val maintenance: MaintenanceRepository,
    documentRepository: DocumentRepository,
    private val saveMaintenance: SaveMaintenance,
    private val settings: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {
    val vehicleId: String = checkNotNull(savedState[VEHICLE_ID_ARG])
    val recordId: String? = savedState[RECORD_ID_ARG]
    val isNew = recordId == null

    /** Invoices and other documents attached to this record. */
    val documents: StateFlow<List<Document>> = documentRepository.observeForVehicle(vehicleId)
        .map { list -> list.filter { it.ownerType == DocumentOwnerType.MAINTENANCE && it.ownerId == recordId && recordId != null } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val formState = SavedState(
        savedState,
        FORM_KEY,
        MaintenanceForm(
            // Opened from a due item: start with its category.
            category = savedState.get<String>(CATEGORY_ARG)?.let { name -> MaintenanceCategory.entries.firstOrNull { it.name == name } },
            date = LocalDate.now(clock),
        ),
    )
    var form by formState
        private set
    var errors by mutableStateOf<Map<MaintenanceField, FieldError>>(emptyMap())
        private set
    var warning by mutableStateOf<MileageCheck?>(null)
        private set
    var loaded by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    var lastOdometerM by mutableStateOf<Long?>(null)
        private set
    var finished by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            val units = settings.unitSystem.first()
            if (recordId == null) {
                lastOdometerM = vehicles.observeVehicle(vehicleId).first()?.currentOdometerM
                if (!formState.restored) form = form.copy(units = units)
            } else if (!formState.restored) {
                val record = maintenance.getRecord(recordId)
                if (record == null) finished = true else form = MaintenanceForm.from(record, units)
            }
            loaded = true
        }
    }

    /** Today, from the injected clock: attached documents are marked expired against it, not the service date. */
    fun today(): LocalDate = LocalDate.now(clock)

    fun update(change: (MaintenanceForm) -> MaintenanceForm) {
        form = change(form)
        warning = null
        if (errors.isNotEmpty()) errors = form.validate(LocalDate.now(clock))
    }

    fun save() {
        if (saving) return
        saving = true
        viewModelScope.launch {
            when (val result = saveMaintenance(vehicleId, form, recordId, confirmed = warning != null)) {
                is SaveMaintenance.Result.Saved, SaveMaintenance.Result.NotFound -> finished = true
                is SaveMaintenance.Result.NeedsConfirmation -> warning = result.check
                is SaveMaintenance.Result.Invalid -> errors = result.errors
            }
            saving = false
        }
    }

    fun delete() {
        val id = recordId ?: return
        viewModelScope.launch {
            maintenance.deleteRecord(id, clock.instant())
            finished = true
        }
    }
}

@HiltViewModel
class RuleEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val maintenance: MaintenanceRepository,
    private val saveRule: SaveMaintenanceRule,
    private val settings: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {
    private val vehicleId: String = checkNotNull(savedState[VEHICLE_ID_ARG])
    private val ruleId: String? = savedState[RULE_ID_ARG]
    val isNew = ruleId == null

    private val formState = SavedState(savedState, FORM_KEY, RuleForm())
    var form by formState
        private set
    var errors by mutableStateOf<Map<RuleField, FieldError>>(emptyMap())
        private set
    var loaded by mutableStateOf(formState.restored)
        private set
    var saving by mutableStateOf(false)
        private set
    var finished by mutableStateOf(false)
        private set

    init {
        if (!formState.restored) {
            viewModelScope.launch {
                val units = settings.unitSystem.first()
                if (ruleId == null) {
                    form = form.copy(units = units)
                } else {
                    val rule = maintenance.getRule(ruleId)
                    if (rule == null) finished = true else form = RuleForm.from(rule, units)
                }
                loaded = true
            }
        }
    }

    fun update(change: (RuleForm) -> RuleForm) {
        form = change(form)
        // The "already scheduled" error depends on the category: drop it when the category changes.
        errors = if (errors.isEmpty()) errors else form.validate()
    }

    fun save() {
        if (saving) return
        saving = true
        viewModelScope.launch {
            when (val result = saveRule(vehicleId, form, ruleId)) {
                is SaveMaintenanceRule.Result.Saved, SaveMaintenanceRule.Result.NotFound -> finished = true
                is SaveMaintenanceRule.Result.Invalid -> errors = result.errors
            }
            saving = false
        }
    }

    fun delete() {
        val id = ruleId ?: return
        viewModelScope.launch {
            maintenance.deleteRule(id, clock.instant())
            finished = true
        }
    }
}
