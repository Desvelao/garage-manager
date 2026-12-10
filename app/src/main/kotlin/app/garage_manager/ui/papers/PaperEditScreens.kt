package app.garage_manager.ui.papers

import app.garage_manager.share.IncomingShareHolder
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.garage_manager.R
import app.garage_manager.core.common.FieldError
import app.garage_manager.core.expense.ExpenseForm
import app.garage_manager.core.model.InspectionResult
import app.garage_manager.core.model.ReminderCategory
import app.garage_manager.core.odometer.MileageCheck
import app.garage_manager.core.papers.InspectionField
import app.garage_manager.core.papers.InspectionForm
import app.garage_manager.core.papers.PolicyField
import app.garage_manager.core.papers.PolicyForm
import app.garage_manager.core.reminder.ReminderField
import app.garage_manager.core.reminder.ReminderForm
import app.garage_manager.core.repository.InsuranceRepository
import app.garage_manager.core.repository.ReminderRepository
import app.garage_manager.core.usecase.SaveInspection
import app.garage_manager.core.usecase.SaveInsurancePolicy
import app.garage_manager.core.usecase.SaveReminder
import app.garage_manager.data.settings.SettingsRepository
import app.garage_manager.ui.components.ChoiceChips
import app.garage_manager.ui.components.ConfirmDeleteDialog
import app.garage_manager.ui.components.DateField
import app.garage_manager.ui.components.EditScaffold
import app.garage_manager.ui.components.FORM_KEY
import app.garage_manager.ui.components.FieldLabel
import app.garage_manager.ui.components.SavedState
import app.garage_manager.ui.components.SectionLabel
import app.garage_manager.ui.components.TextInput
import app.garage_manager.ui.components.errorText
import app.garage_manager.ui.format.distanceUnitLabel
import app.garage_manager.ui.garage.MileageWarning
import app.garage_manager.ui.garage.VEHICLE_ID_ARG
import app.garage_manager.labels.label
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.Serializable
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

const val POLICY_ID_ARG = "policyId"
const val RENEW_FROM_ARG = "renewFrom"
const val INSPECTION_ID_ARG = "inspectionId"
const val REMINDER_ID_ARG = "reminderId"

/**
 * State shared by the simple editors: loading, saving, closing. The form is kept in [savedState], so what was typed
 * survives Android ending the app; a restored form is not loaded again.
 */
abstract class EditorViewModel<F : Serializable>(savedState: SavedStateHandle, initial: F, val isNew: Boolean) : ViewModel() {
    private val formState = SavedState(savedState, FORM_KEY, initial)
    protected val restored: Boolean get() = formState.restored
    var form by formState
        protected set
    var loaded by mutableStateOf(isNew || formState.restored)
        protected set
    var saving by mutableStateOf(false)
        protected set
    var finished by mutableStateOf(false)
        protected set

    protected fun load(block: suspend () -> F?) {
        if (restored) return
        viewModelScope.launch {
            val value = block()
            if (value == null) finished = true else form = value
            loaded = true
        }
    }

    /** A new form that needs something read first (the unit system): shown once [block] has given it. */
    protected fun startWith(block: suspend () -> F) {
        if (restored) return
        loaded = false
        viewModelScope.launch {
            form = block()
            loaded = true
        }
    }

    protected fun saving(block: suspend () -> Unit) {
        if (saving) return
        saving = true
        viewModelScope.launch {
            block()
            saving = false
        }
    }
}

@HiltViewModel
class PolicyEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val insurance: InsuranceRepository,
    private val savePolicy: SaveInsurancePolicy,
    private val clock: Clock,
) : EditorViewModel<PolicyForm>(savedState, PolicyForm.new(LocalDate.now(clock)), savedState.get<String>(POLICY_ID_ARG) == null) {
    private val vehicleId: String = checkNotNull(savedState[VEHICLE_ID_ARG])
    private val policyId: String? = savedState[POLICY_ID_ARG]
    var errors by mutableStateOf<Map<PolicyField, FieldError>>(emptyMap())
        private set

    init {
        if (policyId != null) {
            load { insurance.getPolicy(policyId)?.let(PolicyForm::from) }
        } else {
            savedState.get<String>(RENEW_FROM_ARG)?.takeIf { !restored }?.let { from ->
                viewModelScope.launch { insurance.getPolicy(from)?.let { form = PolicyForm.renewal(it) } }
            }
        }
    }

    fun update(change: (PolicyForm) -> PolicyForm) {
        form = change(form)
        if (errors.isNotEmpty()) errors = form.validate()
    }

    fun save() = saving {
        when (val result = savePolicy(vehicleId, form, policyId)) {
            is SaveInsurancePolicy.Result.Saved, SaveInsurancePolicy.Result.NotFound -> finished = true
            is SaveInsurancePolicy.Result.Invalid -> errors = result.errors
        }
    }

    fun delete() {
        val id = policyId ?: return
        viewModelScope.launch {
            insurance.deletePolicy(id, clock.instant())
            finished = true
        }
    }
}

@Composable
fun PolicyEditScreen(onClose: () -> Unit, viewModel: PolicyEditViewModel = hiltViewModel()) {
    val form = viewModel.form
    val errors = viewModel.errors
    val update = viewModel::update
    EditorScaffold(
        title = if (viewModel.isNew) R.string.policy_new_title else R.string.policy_edit_title,
        viewModel = viewModel,
        onClose = onClose,
        onSave = viewModel::save,
        delete = if (viewModel.isNew) null else Triple(R.string.policy_delete_title, R.string.policy_delete_body, viewModel::delete),
    ) {
        TextInput(stringResource(R.string.field_provider), form.provider, { v -> update { it.copy(provider = v) } }, error = errors[PolicyField.PROVIDER])
        TextInput(stringResource(R.string.field_policy_number), form.policyNumber, { v -> update { it.copy(policyNumber = v) } })
        DateField(
            stringResource(R.string.field_start_date),
            form.startDate,
            { d -> d?.let { update { f -> f.copy(startDate = d) } } },
            allowClear = false,
            error = errors[PolicyField.START_DATE],
        )
        DateField(
            stringResource(R.string.field_expiry_date),
            form.expiryDate,
            { d -> update { it.copy(expiryDate = d) } },
            error = errors[PolicyField.EXPIRY_DATE],
        )
        TextInput(
            stringResource(R.string.field_premium),
            form.premium,
            { v -> update { it.copy(premium = v) } },
            error = errors[PolicyField.PREMIUM],
            keyboardType = KeyboardType.Decimal,
            hint = stringResource(R.string.policy_premium_hint),
        )
        FieldLabel(stringResource(R.string.field_currency))
        ChoiceChips(ExpenseForm.CURRENCIES, form.currency, { it }, { c -> c?.let { update { f -> f.copy(currency = c) } } })
        TextInput(stringResource(R.string.field_notes), form.notes, { v -> update { it.copy(notes = v) } }, singleLine = false)
    }
}

@HiltViewModel
class InspectionEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val insurance: InsuranceRepository,
    private val saveInspection: SaveInspection,
    private val settings: SettingsRepository,
    private val clock: Clock,
) : EditorViewModel<InspectionForm>(savedState, InspectionForm(date = LocalDate.now(clock)), savedState.get<String>(INSPECTION_ID_ARG) == null) {
    private val vehicleId: String = checkNotNull(savedState[VEHICLE_ID_ARG])
    private val inspectionId: String? = savedState[INSPECTION_ID_ARG]
    var errors by mutableStateOf<Map<InspectionField, FieldError>>(emptyMap())
        private set

    /** Set when the odometer value does not fit the history; the next save confirms it. */
    var warning by mutableStateOf<MileageCheck?>(null)
        private set

    init {
        if (inspectionId != null) {
            load { insurance.getInspection(inspectionId)?.let { InspectionForm.from(it, settings.unitSystem.first()) } }
        } else {
            startWith { form.copy(units = settings.unitSystem.first()) }
        }
    }

    fun update(change: (InspectionForm) -> InspectionForm) {
        val before = form.odometer to form.date
        form = change(form)
        if (before != (form.odometer to form.date)) warning = null
        if (errors.isNotEmpty()) errors = form.validate(LocalDate.now(clock))
    }

    fun save() = saving {
        when (val result = saveInspection(vehicleId, form, inspectionId, confirmed = warning != null)) {
            is SaveInspection.Result.Saved, SaveInspection.Result.NotFound -> finished = true
            is SaveInspection.Result.Invalid -> errors = result.errors
            is SaveInspection.Result.NeedsConfirmation -> warning = result.check
        }
    }

    fun delete() {
        val id = inspectionId ?: return
        viewModelScope.launch {
            insurance.deleteInspection(id, clock.instant())
            finished = true
        }
    }
}

@Composable
fun InspectionEditScreen(onClose: () -> Unit, viewModel: InspectionEditViewModel = hiltViewModel()) {
    val form = viewModel.form
    val errors = viewModel.errors
    val update = viewModel::update
    EditorScaffold(
        title = if (viewModel.isNew) R.string.inspection_new_title else R.string.inspection_edit_title,
        viewModel = viewModel,
        onClose = onClose,
        onSave = viewModel::save,
        saveLabel = if (viewModel.warning != null) R.string.action_save_anyway else R.string.action_save,
        delete = if (viewModel.isNew) null else Triple(R.string.inspection_delete_title, R.string.inspection_delete_body, viewModel::delete),
    ) {
        DateField(
            stringResource(R.string.field_date),
            form.date,
            { d -> d?.let { update { f -> f.copy(date = d) } } },
            allowClear = false,
            error = errors[InspectionField.DATE],
        )
        FieldLabel(stringResource(R.string.field_result))
        ChoiceChips(InspectionResult.entries, form.result, { stringResource(it.label) }, { r -> r?.let { update { f -> f.copy(result = r) } } })
        DateField(
            stringResource(R.string.field_next_itv),
            form.expiryDate,
            { d -> update { it.copy(expiryDate = d) } },
            error = errors[InspectionField.EXPIRY_DATE],
        )
        Text(stringResource(R.string.itv_next_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextInput(
            stringResource(R.string.field_odometer, distanceUnitLabel()),
            form.odometer,
            { v -> update { it.copy(odometer = v) } },
            error = errors[InspectionField.ODOMETER],
            keyboardType = KeyboardType.Number,
        )
        viewModel.warning?.let { MileageWarning(it) }
        TextInput(stringResource(R.string.field_itv_station), form.station, { v -> update { it.copy(station = v) } })
        TextInput(
            stringResource(R.string.field_cost),
            form.cost,
            { v -> update { it.copy(cost = v) } },
            error = errors[InspectionField.COST],
            keyboardType = KeyboardType.Decimal,
        )
        TextInput(
            stringResource(R.string.field_advisory_notes),
            form.advisoryNotes,
            { v -> update { it.copy(advisoryNotes = v) } },
            singleLine = false,
        )
    }
}

@HiltViewModel
class ReminderEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val reminders: ReminderRepository,
    private val saveReminder: SaveReminder,
    private val settings: SettingsRepository,
    private val incoming: IncomingShareHolder,
    private val clock: Clock,
) : EditorViewModel<ReminderForm>(savedState, ReminderForm(), savedState.get<String>(REMINDER_ID_ARG) == null) {
    private val vehicleId: String = checkNotNull(savedState[VEHICLE_ID_ARG])
    private val reminderId: String? = savedState[REMINDER_ID_ARG]
    var errors by mutableStateOf<Map<ReminderField, FieldError>>(emptyMap())
        private set

    init {
        if (reminderId != null) {
            load { reminders.get(reminderId)?.let { ReminderForm.from(it, settings.unitSystem.first()) } }
        } else {
            // Text shared into the app from another app: the first line is the title, the rest the notes.
            val shared = if (restored) null else incoming.takeText()
            startWith {
                form.copy(units = settings.unitSystem.first()).let { f ->
                    if (shared != null) f.copy(title = shared.title, notes = shared.notes) else f
                }
            }
        }
    }

    fun update(change: (ReminderForm) -> ReminderForm) {
        form = change(form)
        if (errors.isNotEmpty()) errors = form.validate()
    }

    fun save() = saving {
        when (val result = saveReminder(vehicleId, form, reminderId)) {
            is SaveReminder.Result.Saved, SaveReminder.Result.NotFound -> finished = true
            is SaveReminder.Result.Invalid -> errors = result.errors
        }
    }

    fun delete() {
        val id = reminderId ?: return
        viewModelScope.launch {
            reminders.delete(id, clock.instant())
            finished = true
        }
    }
}

@Composable
fun ReminderEditScreen(onClose: () -> Unit, viewModel: ReminderEditViewModel = hiltViewModel()) {
    val form = viewModel.form
    val errors = viewModel.errors
    val update = viewModel::update
    EditorScaffold(
        title = if (viewModel.isNew) R.string.reminder_new_title else R.string.reminder_edit_title,
        viewModel = viewModel,
        onClose = onClose,
        onSave = viewModel::save,
        delete = if (viewModel.isNew) null else Triple(R.string.reminder_delete_title, R.string.reminder_delete_body, viewModel::delete),
    ) {
        FieldLabel(stringResource(R.string.field_category))
        ChoiceChips(ReminderCategory.entries, form.category, { stringResource(it.label) }, { c -> c?.let { update { f -> f.copy(category = c) } } })
        TextInput(stringResource(R.string.field_reminder_title), form.title, { v -> update { it.copy(title = v) } }, error = errors[ReminderField.TITLE])
        DateField(stringResource(R.string.field_due_date), form.dueDate, { d -> update { it.copy(dueDate = d) } })
        TextInput(
            stringResource(R.string.field_due_km, distanceUnitLabel()),
            form.dueDistance,
            { v -> update { it.copy(dueDistance = v) } },
            error = errors[ReminderField.DUE_KM],
            keyboardType = KeyboardType.Number,
        )
        val dueError = errors[ReminderField.DUE]
        Text(
            dueError?.let { errorText(it) } ?: stringResource(R.string.reminder_due_hint),
            style = MaterialTheme.typography.bodySmall,
            color = if (dueError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SectionLabel(R.string.reminder_repeat_section)
        Text(stringResource(R.string.reminder_repeat_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextInput(
            stringResource(R.string.field_repeat_months),
            form.repeatMonths,
            { v -> update { it.copy(repeatMonths = v) } },
            error = errors[ReminderField.REPEAT_MONTHS],
            keyboardType = KeyboardType.Number,
        )
        TextInput(
            stringResource(R.string.field_repeat_km, distanceUnitLabel()),
            form.repeatDistance,
            { v -> update { it.copy(repeatDistance = v) } },
            error = errors[ReminderField.REPEAT_KM],
            keyboardType = KeyboardType.Number,
        )
        TextInput(
            stringResource(R.string.field_lead_days),
            form.leadDays,
            { v -> update { it.copy(leadDays = v) } },
            error = errors[ReminderField.LEAD_DAYS],
            keyboardType = KeyboardType.Number,
            hint = stringResource(R.string.reminder_lead_hint),
        )
        TextInput(stringResource(R.string.field_notes), form.notes, { v -> update { it.copy(notes = v) } }, singleLine = false)
    }
}

/** Header with close, delete and save; a scrolling form below; the delete confirmation. */
@Composable
private fun EditorScaffold(
    title: Int,
    viewModel: EditorViewModel<*>,
    onClose: () -> Unit,
    onSave: () -> Unit,
    delete: Triple<Int, Int, () -> Unit>?,
    saveLabel: Int = R.string.action_save,
    content: @Composable ColumnScope.() -> Unit,
) {
    LaunchedEffect(viewModel.finished) { if (viewModel.finished) onClose() }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    EditScaffold(
        title = stringResource(title),
        canDelete = delete != null,
        saveLabel = stringResource(saveLabel),
        saveEnabled = viewModel.loaded && !viewModel.saving,
        onClose = onClose,
        onSave = onSave,
        onDelete = { confirmDelete = true },
        loaded = viewModel.loaded,
        content = content,
    )
    if (confirmDelete && delete != null) {
        ConfirmDeleteDialog(
            title = stringResource(delete.first),
            body = stringResource(delete.second),
            onConfirm = {
                confirmDelete = false
                delete.third()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}
