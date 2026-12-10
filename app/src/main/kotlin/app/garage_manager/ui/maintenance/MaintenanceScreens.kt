package app.garage_manager.ui.maintenance

import app.garage_manager.ui.components.ConfirmDeleteDialog
import app.garage_manager.ui.components.EditScaffold
import app.garage_manager.ui.papers.DocumentRow
import app.garage_manager.ui.components.Panel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.garage_manager.R
import app.garage_manager.core.common.FieldError
import app.garage_manager.core.maintenance.MaintenanceField
import app.garage_manager.core.maintenance.RuleField
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.ui.components.ChoiceChips
import app.garage_manager.ui.components.DateField
import app.garage_manager.ui.components.FieldLabel
import app.garage_manager.ui.components.SectionLabel
import app.garage_manager.ui.components.TextInput
import app.garage_manager.ui.components.errorText
import app.garage_manager.ui.format.distanceText
import app.garage_manager.ui.garage.MileageWarning
import app.garage_manager.ui.format.distanceUnitLabel
import app.garage_manager.labels.label

/** Add or edit a service record. Only the category and date are required. */
@Composable
fun MaintenanceEditScreen(
    onClose: () -> Unit,
    onAttach: (vehicleId: String, recordId: String) -> Unit,
    onOpenDocument: (vehicleId: String, documentId: String) -> Unit,
    viewModel: MaintenanceEditViewModel = hiltViewModel(),
) {
    LaunchedEffect(viewModel.finished) { if (viewModel.finished) onClose() }
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val form = viewModel.form
    val errors = viewModel.errors
    val update = viewModel::update

    EditScaffold(
        title = stringResource(if (viewModel.isNew) R.string.service_log else R.string.service_edit_title),
        canDelete = !viewModel.isNew,
        saveLabel = stringResource(if (viewModel.warning != null) R.string.action_save_anyway else R.string.action_save),
        saveEnabled = viewModel.loaded && !viewModel.saving,
        onClose = onClose,
        onSave = viewModel::save,
        onDelete = { confirmDelete = true },
    ) {
        if (!viewModel.loaded) return@EditScaffold
        viewModel.warning?.let { MileageWarning(it) }
        CategoryChips(form.category, errors[MaintenanceField.CATEGORY]) { c -> update { it.copy(category = c) } }
        TextInput(stringResource(R.string.field_description), form.description, { v -> update { it.copy(description = v) } })
        DateField(
            stringResource(R.string.field_date),
            form.date,
            { d -> d?.let { update { f -> f.copy(date = d) } } },
            allowClear = false,
            error = errors[MaintenanceField.DATE],
        )
        TextInput(
            stringResource(R.string.field_odometer, distanceUnitLabel()),
            form.odometer,
            { v -> update { it.copy(odometer = v) } },
            error = errors[MaintenanceField.ODOMETER],
            keyboardType = KeyboardType.Number,
            hint = viewModel.lastOdometerM?.let { stringResource(R.string.fuel_last_odometer, distanceText(it)) },
        )
        TextInput(stringResource(R.string.field_workshop), form.workshop, { v -> update { it.copy(workshop = v) } })
        TextInput(
            stringResource(R.string.field_cost),
            form.cost,
            { v -> update { it.copy(cost = v) } },
            error = errors[MaintenanceField.COST],
            keyboardType = KeyboardType.Decimal,
        )
        TextInput(stringResource(R.string.field_parts), form.parts, { v -> update { it.copy(parts = v) } }, singleLine = false)

        SectionLabel(R.string.service_next_section)
        Text(
            stringResource(R.string.service_next_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        DateField(
            stringResource(R.string.field_next_due_date),
            form.nextDueDate,
            { d -> update { it.copy(nextDueDate = d) } },
            error = errors[MaintenanceField.NEXT_DUE_DATE],
        )
        TextInput(
            stringResource(R.string.field_next_due_km, distanceUnitLabel()),
            form.nextDue,
            { v -> update { it.copy(nextDue = v) } },
            error = errors[MaintenanceField.NEXT_DUE_KM],
            keyboardType = KeyboardType.Number,
        )
        TextInput(stringResource(R.string.field_notes), form.notes, { v -> update { it.copy(notes = v) } }, singleLine = false)

        SectionLabel(R.string.service_documents)
        val recordId = viewModel.recordId
        if (recordId == null) {
            Text(
                stringResource(R.string.service_attach_after_save),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            if (documents.isNotEmpty()) {
                Panel {
                    Column {
                        documents.forEachIndexed { index, doc ->
                            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DocumentRow(doc, viewModel.today(), onClick = { onOpenDocument(viewModel.vehicleId, doc.id) })
                        }
                    }
                }
            }
            OutlinedButton(onClick = { onAttach(viewModel.vehicleId, recordId) }) { Text(stringResource(R.string.service_attach)) }
        }
    }

    if (confirmDelete) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.service_delete_title),
            body = stringResource(R.string.service_delete_body),
            onConfirm = {
                confirmDelete = false
                viewModel.delete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** Add or edit a schedule. The intervals always come from the user. */
@Composable
fun RuleEditScreen(onClose: () -> Unit, viewModel: RuleEditViewModel = hiltViewModel()) {
    LaunchedEffect(viewModel.finished) { if (viewModel.finished) onClose() }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val form = viewModel.form
    val errors = viewModel.errors
    val update = viewModel::update

    EditScaffold(
        title = stringResource(if (viewModel.isNew) R.string.schedule_new_title else R.string.schedule_edit_title),
        canDelete = !viewModel.isNew,
        saveLabel = stringResource(R.string.action_save),
        saveEnabled = viewModel.loaded && !viewModel.saving,
        onClose = onClose,
        onSave = viewModel::save,
        onDelete = { confirmDelete = true },
    ) {
        if (!viewModel.loaded) return@EditScaffold
        Text(
            stringResource(R.string.schedule_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CategoryChips(form.category, errors[RuleField.CATEGORY]) { c -> update { it.copy(category = c) } }
        TextInput(stringResource(R.string.field_schedule_name), form.name, { v -> update { it.copy(name = v) } })
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextInput(
                stringResource(R.string.schedule_every_months),
                form.intervalMonths,
                { v -> update { it.copy(intervalMonths = v) } },
                Modifier.weight(1f),
                error = errors[RuleField.INTERVAL_MONTHS],
                keyboardType = KeyboardType.Number,
            )
            TextInput(
                stringResource(R.string.schedule_every_km, distanceUnitLabel()),
                form.interval,
                { v -> update { it.copy(interval = v) } },
                Modifier.weight(1f),
                error = errors[RuleField.INTERVAL_KM],
                keyboardType = KeyboardType.Number,
            )
        }
        Text(
            stringResource(R.string.schedule_whichever),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextInput(stringResource(R.string.field_notes), form.notes, { v -> update { it.copy(notes = v) } }, singleLine = false)
    }

    if (confirmDelete) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.schedule_delete_title),
            body = stringResource(R.string.schedule_delete_body),
            onConfirm = {
                confirmDelete = false
                viewModel.delete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun CategoryChips(selected: MaintenanceCategory?, error: FieldError?, onSelect: (MaintenanceCategory?) -> Unit) {
    FieldLabel(stringResource(R.string.field_category))
    ChoiceChips(MaintenanceCategory.entries, selected, { stringResource(it.label) }, { c -> c?.let(onSelect) })
    error?.let { Text(errorText(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
}

