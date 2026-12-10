package app.garage_manager.ui.expense

import app.garage_manager.share.IncomingShareHolder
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
import app.garage_manager.core.expense.ExpenseField
import app.garage_manager.core.expense.ExpenseForm
import app.garage_manager.core.model.ExpenseCategory
import app.garage_manager.core.repository.ExpenseRepository
import app.garage_manager.core.usecase.SaveExpense
import app.garage_manager.ui.components.ChoiceChips
import app.garage_manager.ui.components.ConfirmDeleteDialog
import app.garage_manager.ui.components.DateField
import app.garage_manager.ui.components.EditScaffold
import app.garage_manager.ui.components.FORM_KEY
import app.garage_manager.ui.components.FieldLabel
import app.garage_manager.ui.components.SavedState
import app.garage_manager.ui.components.TextInput
import app.garage_manager.ui.components.errorText
import app.garage_manager.ui.garage.VEHICLE_ID_ARG
import app.garage_manager.labels.label
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.launch

const val EXPENSE_ID_ARG = "expenseId"

@HiltViewModel
class ExpenseEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val expenses: ExpenseRepository,
    private val saveExpense: SaveExpense,
    private val incoming: IncomingShareHolder,
    private val clock: Clock,
) : ViewModel() {
    private val vehicleId: String = checkNotNull(savedState[VEHICLE_ID_ARG])
    private val expenseId: String? = savedState[EXPENSE_ID_ARG]
    val isNew = expenseId == null

    private val formState = SavedState(savedState, FORM_KEY, ExpenseForm(date = LocalDate.now(clock)))
    var form by formState
        private set
    var errors by mutableStateOf<Map<ExpenseField, FieldError>>(emptyMap())
        private set
    var loaded by mutableStateOf(isNew || formState.restored)
        private set
    var saving by mutableStateOf(false)
        private set
    var finished by mutableStateOf(false)
        private set

    init {
        // Text shared into the app from another app: the first line is the description, the rest the notes.
        if (isNew && !formState.restored) {
            incoming.takeText()?.let { form = form.copy(description = it.title, notes = it.notes) }
        }
        if (expenseId != null && !formState.restored) {
            viewModelScope.launch {
                val expense = expenses.get(expenseId)
                if (expense == null) finished = true else form = ExpenseForm.from(expense)
                loaded = true
            }
        }
    }

    fun update(change: (ExpenseForm) -> ExpenseForm) {
        form = change(form)
        if (errors.isNotEmpty()) errors = form.validate(LocalDate.now(clock))
    }

    fun save() {
        if (saving) return
        saving = true
        viewModelScope.launch {
            when (val result = saveExpense(vehicleId, form, expenseId)) {
                is SaveExpense.Result.Saved, SaveExpense.Result.NotFound -> finished = true
                is SaveExpense.Result.Invalid -> errors = result.errors
            }
            saving = false
        }
    }

    fun delete() {
        val id = expenseId ?: return
        viewModelScope.launch {
            expenses.delete(id, clock.instant())
            finished = true
        }
    }
}

/** Add or edit a manual expense (fill-ups and services are edited in their own screens). */
@Composable
fun ExpenseEditScreen(onClose: () -> Unit, viewModel: ExpenseEditViewModel = hiltViewModel()) {
    LaunchedEffect(viewModel.finished) { if (viewModel.finished) onClose() }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val form = viewModel.form
    val errors = viewModel.errors
    val update = viewModel::update

    EditScaffold(
        title = stringResource(if (viewModel.isNew) R.string.expense_add else R.string.expense_edit_title),
        canDelete = !viewModel.isNew,
        saveLabel = stringResource(R.string.action_save),
        saveEnabled = viewModel.loaded && !viewModel.saving,
        onClose = onClose,
        onSave = viewModel::save,
        onDelete = { confirmDelete = true },
        loaded = viewModel.loaded,
    ) {
        FieldLabel(stringResource(R.string.field_category))
        ChoiceChips(ExpenseCategory.manual, form.category, { stringResource(it.label) }, { c -> c?.let { update { f -> f.copy(category = c) } } })
        errors[ExpenseField.CATEGORY]?.let {
            Text(errorText(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        TextInput(
            stringResource(R.string.field_amount),
            form.amount,
            { v -> update { it.copy(amount = v) } },
            error = errors[ExpenseField.AMOUNT],
            keyboardType = KeyboardType.Decimal,
        )
        FieldLabel(stringResource(R.string.field_currency))
        ChoiceChips(ExpenseForm.CURRENCIES, form.currency, { it }, { c -> c?.let { update { f -> f.copy(currency = c) } } })
        DateField(
            stringResource(R.string.field_date),
            form.date,
            { d -> d?.let { update { f -> f.copy(date = d) } } },
            allowClear = false,
            error = errors[ExpenseField.DATE],
        )
        TextInput(stringResource(R.string.field_description), form.description, { v -> update { it.copy(description = v) } })
        TextInput(stringResource(R.string.field_notes), form.notes, { v -> update { it.copy(notes = v) } }, singleLine = false)
    }

    if (confirmDelete) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.expense_delete_title),
            body = stringResource(R.string.expense_delete_body),
            onConfirm = {
                confirmDelete = false
                viewModel.delete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}
