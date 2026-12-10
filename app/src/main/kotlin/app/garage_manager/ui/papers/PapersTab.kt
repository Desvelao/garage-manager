package app.garage_manager.ui.papers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import app.garage_manager.R
import app.garage_manager.ui.components.reminderShareText
import app.garage_manager.ui.components.RowDelete
import app.garage_manager.ui.components.RowMenuButton
import app.garage_manager.ui.components.inspectionShareText
import app.garage_manager.ui.components.policyShareText
import app.garage_manager.core.deadline.Deadline
import app.garage_manager.core.deadline.DeadlineKind
import app.garage_manager.core.model.Document
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.model.Inspection
import app.garage_manager.core.model.InsurancePolicy
import app.garage_manager.core.model.Reminder
import app.garage_manager.core.papers.Papers
import app.garage_manager.ui.components.ChoiceChips
import app.garage_manager.ui.components.Hint
import app.garage_manager.ui.components.Panel
import app.garage_manager.ui.components.SavedState
import app.garage_manager.ui.components.SectionLabel
import app.garage_manager.ui.components.panelItems
import app.garage_manager.ui.format.dateText
import app.garage_manager.ui.format.distanceText
import app.garage_manager.ui.format.moneyText
import app.garage_manager.labels.label
import app.garage_manager.ui.maintenance.DeadlineRow
import app.garage_manager.ui.maintenance.StatusIcon
import app.garage_manager.ui.maintenance.statusColor
import app.garage_manager.ui.maintenance.statusLabel
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

/** Everything the Papers tab shows for one vehicle. */
data class PapersOverview(
    val policies: List<InsurancePolicy>,
    val inspections: List<Inspection>,
    val documents: List<Document>,
    val reminders: List<Reminder>,
    /** This vehicle's deadlines, for the status of the policy, the ITV and each reminder. */
    val deadlines: List<Deadline>,
    val today: LocalDate,
    /** Turns instants (when a reminder was completed) into dates, from the injected clock. */
    val zone: ZoneId,
)

class PapersActions(
    val addPolicy: () -> Unit,
    val renewPolicy: (policyId: String) -> Unit,
    val viewPolicy: (policyId: String) -> Unit,
    val editPolicy: (policyId: String) -> Unit,
    val addInspection: () -> Unit,
    val viewInspection: (inspectionId: String) -> Unit,
    val editInspection: (inspectionId: String) -> Unit,
    val addReminder: () -> Unit,
    val viewReminder: (reminderId: String) -> Unit,
    val editReminder: (reminderId: String) -> Unit,
    val completeReminder: (reminderId: String) -> Unit,
    val addDocument: () -> Unit,
    val viewDocument: (documentId: String) -> Unit,
    val editDocument: (documentId: String) -> Unit,
)

/** Deletes a policy, an inspection, a reminder (by id) or a document, straight from its row's menu. */
class PaperDeletes(val policy: (String) -> Unit, val inspection: (String) -> Unit, val reminder: (String) -> Unit, val document: (Document) -> Unit)

fun LazyListScope.papersTab(overview: PapersOverview?, actions: PapersActions, search: DocumentSearch, deletes: PaperDeletes) {
    if (overview == null) return
    val byKey = overview.deadlines.associateBy { it.kind to it.sourceId }

    // Insurance: the policy that runs the longest, then the older ones.
    item { SectionLabel(R.string.insurance_title) }
    val current = Papers.currentPolicy(overview.policies)
    item {
        if (current == null) {
            Hint(stringResource(R.string.policy_none))
        } else {
            PolicyCard(current, byKey[DeadlineKind.INSURANCE to current.id], actions, deletes.policy)
        }
    }
    item { AddButton(R.string.policy_add, actions.addPolicy) }
    val older = overview.policies.filter { it.id != current?.id }
    if (older.isNotEmpty()) {
        item {
            SimpleList(older) { policy ->
                ListRow(
                    title = policy.provider,
                    detail = stringResource(R.string.policy_period, dateText(policy.startDate), dateText(policy.expiryDate)),
                    value = policy.premium?.let { moneyText(it) },
                    onClick = { actions.viewPolicy(policy.id) },
                )
            }
        }
    }

    // ITV: the latest inspection with its next due date, then the older ones.
    item { SectionLabel(R.string.itv_title) }
    val latest = overview.inspections.firstOrNull()
    item {
        if (latest == null) Hint(stringResource(R.string.inspection_none)) else InspectionCard(latest, byKey[DeadlineKind.ITV to latest.id], actions, deletes.inspection)
    }
    item { AddButton(R.string.inspection_add, actions.addInspection) }
    if (overview.inspections.size > 1) {
        item {
            SimpleList(overview.inspections.drop(1)) { inspection ->
                ListRow(
                    title = stringResource(inspection.result.label),
                    detail = listOfNotNull(dateText(inspection.date), inspection.station).joinToString(" · "),
                    value = inspection.cost?.let { moneyText(it) },
                    onClick = { actions.viewInspection(inspection.id) },
                )
            }
        }
    }

    // Reminders: open ones with their status, then the last few done.
    item { SectionLabel(R.string.reminders_title) }
    val (open, done) = Papers.openAndDone(overview.reminders, DONE_SHOWN)
    item {
        if (open.isEmpty()) {
            Hint(stringResource(R.string.reminder_none))
        } else {
            SimpleList(open) { reminder ->
                val deadline = byKey[DeadlineKind.REMINDER to reminder.id]
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (deadline != null) {
                            DeadlineRow(deadline, onClick = { actions.viewReminder(reminder.id) })
                        } else {
                            ListRow(reminder.title, null, null) { actions.viewReminder(reminder.id) }
                        }
                    }
                    RowMenuButton(
                        { actions.editReminder(reminder.id) }, reminder.title, reminderShareText(reminder),
                        RowDelete(R.string.reminder_delete_title, R.string.reminder_delete_body) { deletes.reminder(reminder.id) },
                    )
                    IconButton(onClick = { actions.completeReminder(reminder.id) }) {
                        Icon(Icons.Default.Check, contentDescription = stringResource(R.string.reminder_complete))
                    }
                }
            }
        }
    }
    item { AddButton(R.string.reminder_add, actions.addReminder) }
    if (done.isNotEmpty()) {
        item {
            Text(
                stringResource(R.string.reminder_done_section).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            SimpleList(done) { reminder ->
                ListRow(
                    title = reminder.title,
                    detail = reminder.completedAt?.let { stringResource(R.string.reminder_completed, dateText(it.atZone(overview.zone).toLocalDate())) },
                    value = null,
                    onClick = { actions.viewReminder(reminder.id) },
                )
            }
        }
    }

    // Documents, searchable by name or tag and filtered by category.
    item { SectionLabel(R.string.documents_title) }
    item { AddButton(R.string.document_add, actions.addDocument) }
    documentList(overview.documents, overview.today, actions, search, deletes.document)
}

private const val DONE_SHOWN = 5

/** The document search, kept by the view model (and across process death) so the list below it can be lazy. */
class DocumentSearch(handle: SavedStateHandle) {
    var query by SavedState(handle, "documentQuery", "")
    var category by SavedState<DocumentCategory?>(handle, "documentCategory", null)
}

/** Documents, searchable by name or tag and filtered by category; one lazy item per document. */
private fun LazyListScope.documentList(documents: List<Document>, today: LocalDate, actions: PapersActions, search: DocumentSearch, onDelete: (Document) -> Unit) {
    if (documents.isEmpty()) {
        item { Hint(stringResource(R.string.document_none)) }
        return
    }
    val categories = documents.map { it.category }.distinct().sortedBy { it.ordinal }
    val q = search.query.trim().lowercase()
    val shown = documents.filter { d ->
        (search.category == null || d.category == search.category) &&
            (q.isEmpty() || d.name.lowercase().contains(q) || d.tags.any { it.lowercase().contains(q) })
    }
    if (documents.size > 3 || categories.size > 1) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (documents.size > 3) {
                    OutlinedTextField(
                        value = search.query,
                        onValueChange = { search.query = it },
                        label = { Text(stringResource(R.string.document_search)) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (categories.size > 1) {
                    ChoiceChips(categories, search.category, { stringResource(it.label) }, { search.category = it }, allowNone = true)
                }
            }
        }
    }
    if (shown.isEmpty()) {
        item { Hint(stringResource(R.string.document_none_found)) }
    } else {
        panelItems(shown, key = { it.id }) { doc ->
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            DocumentRow(
                doc, today,
                onClick = { actions.viewDocument(doc.id) },
                onEdit = { actions.editDocument(doc.id) },
                menu = DocumentMenu(
                    onShareFile = { scope.launch { shareDocument(context, doc.fileName, doc.fileType, doc.name, 0) } },
                    onDelete = { onDelete(doc) },
                ),
            )
        }
    }
}

@Composable
private fun PolicyCard(policy: InsurancePolicy, deadline: Deadline?, actions: PapersActions, onDelete: (String) -> Unit) {
    Panel(onClick = { actions.viewPolicy(policy.id) }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(policy.provider, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                RowMenuButton({ actions.editPolicy(policy.id) }, policy.provider, policyShareText(policy), RowDelete(R.string.policy_delete_title, R.string.policy_delete_body) { onDelete(policy.id) })
            }
            policy.policyNumber?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Text(
                stringResource(R.string.policy_period, dateText(policy.startDate), dateText(policy.expiryDate)),
                style = MaterialTheme.typography.bodyMedium,
            )
            policy.premium?.let { Text(moneyText(it), style = MaterialTheme.typography.bodyMedium) }
            deadline?.let { Status(it, stringResource(R.string.deadline_expires, dateText(policy.expiryDate))) }
            FilledTonalButton(onClick = { actions.renewPolicy(policy.id) }) { Text(stringResource(R.string.policy_renew)) }
        }
    }
}

@Composable
private fun InspectionCard(inspection: Inspection, deadline: Deadline?, actions: PapersActions, onDelete: (String) -> Unit) {
    Panel(onClick = { actions.viewInspection(inspection.id) }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(inspection.result.label), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                RowMenuButton(
                    { actions.editInspection(inspection.id) },
                    stringResource(R.string.share_itv_title, stringResource(inspection.result.label)),
                    inspectionShareText(inspection),
                    RowDelete(R.string.inspection_delete_title, R.string.inspection_delete_body) { onDelete(inspection.id) },
                )
            }
            Text(
                listOfNotNull(dateText(inspection.date), inspection.odometerM?.let { distanceText(it) }, inspection.station).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            inspection.advisoryNotes?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            val due = inspection.expiryDate
            if (due != null && deadline != null) {
                Status(deadline, stringResource(R.string.itv_next_due, dateText(due)))
            } else {
                Text(stringResource(R.string.itv_no_next_due), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A status line: icon, word and text, so the state never depends on colour alone. */
@Composable
private fun Status(deadline: Deadline, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        StatusIcon(deadline.status)
        Text(
            stringResource(statusLabel(deadline.status)).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = statusColor(deadline.status),
        )
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun <T> SimpleList(items: List<T>, row: @Composable (T) -> Unit) {
    Panel {
        Column {
            items.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                row(item)
            }
        }
    }
}

@Composable
private fun ListRow(title: String, detail: String?, value: String?, onClick: () -> Unit) {
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            value?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun AddButton(label: Int, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick) {
        Icon(Icons.Default.Add, contentDescription = null, Modifier.size(18.dp))
        Text(stringResource(label), Modifier.padding(start = 8.dp))
    }
}

