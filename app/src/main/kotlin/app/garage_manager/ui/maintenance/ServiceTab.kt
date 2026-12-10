package app.garage_manager.ui.maintenance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.garage_manager.R
import app.garage_manager.ui.components.RowDelete
import app.garage_manager.ui.components.RowMenuButton
import app.garage_manager.ui.components.recordShareText
import app.garage_manager.core.maintenance.DueItem
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.model.MaintenanceRecord
import app.garage_manager.core.model.MaintenanceRule
import app.garage_manager.ui.components.Hint
import app.garage_manager.ui.components.Panel
import app.garage_manager.ui.components.SectionLabel
import app.garage_manager.ui.components.panelItems
import app.garage_manager.ui.format.dateText
import app.garage_manager.ui.format.distanceText
import app.garage_manager.ui.format.moneyText
import app.garage_manager.labels.label
import app.garage_manager.ui.theme.NumberStyles

/** What is due, the schedules and the history of one vehicle. */
data class ServiceOverview(
    val due: List<DueItem>,
    val rules: List<MaintenanceRule>,
    val records: List<MaintenanceRecord>,
)

class ServiceActions(
    val logService: (MaintenanceCategory?) -> Unit,
    val viewRecord: (String) -> Unit,
    val editRecord: (String) -> Unit,
    val addRule: () -> Unit,
    val editRule: (String) -> Unit,
)

fun LazyListScope.serviceTab(service: ServiceOverview?, actions: ServiceActions, onDeleteRecord: (String) -> Unit) {
    item {
        Button(onClick = { actions.logService(null) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, contentDescription = null, Modifier.size(18.dp))
            Text(stringResource(R.string.service_log), Modifier.padding(start = 8.dp))
        }
    }
    if (service == null) return

    item { SectionLabel(R.string.service_coming_up) }
    item {
        if (service.due.isEmpty()) {
            Hint(stringResource(R.string.service_no_schedules))
        } else {
            Panel {
                Column {
                    service.due.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DueItemRow(item, onClick = { actions.logService(item.category) })
                    }
                }
            }
        }
    }

    item { SectionLabel(R.string.service_schedules) }
    if (service.rules.isNotEmpty()) {
        item {
            Panel {
                Column {
                    service.rules.forEachIndexed { index, rule ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        RuleRow(rule, onClick = { actions.editRule(rule.id) })
                    }
                }
            }
        }
    }
    item {
        OutlinedButton(onClick = actions.addRule) {
            Icon(Icons.Default.Add, contentDescription = null, Modifier.size(18.dp))
            Text(stringResource(R.string.schedule_add), Modifier.padding(start = 8.dp))
        }
    }

    item { SectionLabel(R.string.service_history) }
    if (service.records.isEmpty()) {
        item { Hint(stringResource(R.string.service_none)) }
    } else {
        panelItems(service.records, key = { it.id }) { record ->
            RecordRow(record, onClick = { actions.viewRecord(record.id) }, onEdit = { actions.editRecord(record.id) }, onDelete = { onDeleteRecord(record.id) })
        }
    }
}

@Composable
private fun RuleRow(rule: MaintenanceRule, onClick: () -> Unit) {
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(rule.name ?: stringResource(rule.category.label), style = MaterialTheme.typography.titleSmall)
            Text(ruleSummary(rule), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RecordRow(record: MaintenanceRecord, onClick: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(record.category.label), style = MaterialTheme.typography.titleSmall)
                record.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Text(
                    listOfNotNull(dateText(record.date), record.odometerM?.let { distanceText(it) }, record.workshop).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            record.cost?.let { Text(moneyText(it), style = NumberStyles.medium) }
            RowMenuButton(onEdit, stringResource(record.category.label), recordShareText(record), RowDelete(R.string.service_delete_title, R.string.service_delete_body, onDelete))
        }
    }
}
