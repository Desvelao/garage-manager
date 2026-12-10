package app.garage_manager.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.garage_manager.R
import app.garage_manager.core.expense.CostEntry
import app.garage_manager.core.expense.CostSource
import app.garage_manager.ui.components.ConfirmDeleteDialog
import app.garage_manager.ui.components.Panel
import app.garage_manager.ui.components.ScreenHeader
import app.garage_manager.ui.components.ShareCard
import app.garage_manager.ui.components.ShareMenuButton
import app.garage_manager.ui.components.costCard
import app.garage_manager.ui.components.fuelCard
import app.garage_manager.ui.components.inspectionCard
import app.garage_manager.ui.components.policyCard
import app.garage_manager.ui.components.recordCard
import app.garage_manager.ui.components.reminderCard

/**
 * A read-only view of one record (fill-up, expense, service, policy, inspection or reminder): its fields as the share
 * card shows them, with Share, Copy, Edit and Delete in the header. Closes when the record is gone.
 */
@Composable
fun RecordDetailScreen(
    onClose: () -> Unit,
    onEdit: (kind: RecordKind, vehicleId: String, id: String) -> Unit,
    viewModel: RecordDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state) { if (state == DetailState.Missing) onClose() }

    val card = detailCard(state)
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = card?.title.orEmpty(),
            navigationIcon = {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
            },
            actions = {
                if (card != null) {
                    ShareMenuButton(card.title, card.text)
                    IconButton(onClick = { onEdit(viewModel.kind, viewModel.vehicleId, viewModel.id) }) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_edit))
                    }
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                    }
                }
            },
        )
        if (card == null) return@Column
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
        ) {
            Panel {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    card.fields.forEach { (label, value) ->
                        if (value.isNullOrBlank()) return@forEach
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(value, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        val (title, body) = deleteStrings(viewModel.kind)
        ConfirmDeleteDialog(
            title = stringResource(title),
            body = stringResource(body),
            onConfirm = { confirmDelete = false; viewModel.delete() },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun detailCard(state: DetailState): ShareCard? = when (state) {
    DetailState.Loading, DetailState.Missing -> null
    is DetailState.Fuel -> fuelCard(state.record)
    is DetailState.Service -> recordCard(state.record)
    is DetailState.Policy -> policyCard(state.record)
    is DetailState.Inspection -> inspectionCard(state.record)
    is DetailState.Reminder -> reminderCard(state.record)
    is DetailState.Expense -> with(state.record) {
        costCard(CostEntry(CostSource.MANUAL, id, vehicleId, category, date, amount, description), notes)
    }
}

private fun deleteStrings(kind: RecordKind): Pair<Int, Int> = when (kind) {
    RecordKind.FUEL -> R.string.fuel_delete_title to R.string.fuel_delete_body
    RecordKind.EXPENSE -> R.string.expense_delete_title to R.string.expense_delete_body
    RecordKind.SERVICE -> R.string.service_delete_title to R.string.service_delete_body
    RecordKind.POLICY -> R.string.policy_delete_title to R.string.policy_delete_body
    RecordKind.INSPECTION -> R.string.inspection_delete_title to R.string.inspection_delete_body
    RecordKind.REMINDER -> R.string.reminder_delete_title to R.string.reminder_delete_body
}
