package app.garage_manager.ui.maintenance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.garage_manager.R
import app.garage_manager.core.deadline.Deadline
import app.garage_manager.core.deadline.DeadlineKind
import app.garage_manager.core.maintenance.DueItem
import app.garage_manager.core.maintenance.DueStatus
import app.garage_manager.core.maintenance.MaintenanceSchedule
import app.garage_manager.core.model.MaintenanceRule
import app.garage_manager.ui.format.dateText
import app.garage_manager.ui.format.distanceText
import app.garage_manager.labels.label
import kotlin.math.abs

/** The item's name: the schedule's own name, or its category. */
@Composable
fun dueTitle(item: DueItem): String = item.rule?.name ?: stringResource(item.category.label)

/** "Every 12 months · 15,000 km". */
@Composable
fun ruleSummary(rule: MaintenanceRule): String {
    val parts = listOfNotNull(
        rule.intervalMonths?.let { pluralStringResource(R.plurals.months_count, it, it) },
        rule.intervalM?.let { distanceText(it) },
    )
    return stringResource(R.string.schedule_every, parts.joinToString(" · "))
}

/** One due item: status (icon and word, never colour alone), name, when it is due and how much is left. */
@Composable
fun DueItemRow(item: DueItem, onClick: () -> Unit, subtitle: String? = null) {
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusIcon(item.status)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(dueTitle(item), style = MaterialTheme.typography.titleSmall)
                subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(dueWhen(item), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(statusLabel(item.status)).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor(item.status),
                )
                remaining(item.metresLeft, item.daysLeft)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
                }
            }
        }
    }
}

@Composable
internal fun dueWhen(item: DueItem): String {
    val parts = listOfNotNull(
        item.dueM?.let { stringResource(R.string.due_at_km, distanceText(it)) },
        item.dueDate?.let { stringResource(R.string.due_by_date, dateText(it)) },
    )
    return if (parts.isEmpty()) stringResource(R.string.due_no_history) else parts.joinToString(" · ")
}

/** The nearer of the two limits, in its own unit. */
@Composable
internal fun remaining(metres: Long?, days: Long?): String? {
    // Prefer the distance when it is the tighter limit on the scale used for sorting.
    return when {
        metres != null && MaintenanceSchedule.distanceIsNearer(metres, days) -> {
            val text = distanceText(abs(metres))
            if (metres > 0) stringResource(R.string.due_km_left, text) else stringResource(R.string.due_km_over, text)
        }
        days != null -> if (days >= 0) {
            pluralStringResource(R.plurals.due_days_left, days.toInt(), days)
        } else {
            pluralStringResource(R.plurals.due_days_over, abs(days).toInt(), abs(days))
        }
        else -> null
    }
}

internal fun statusLabel(status: DueStatus) = when (status) {
    DueStatus.OVERDUE -> R.string.due_overdue
    DueStatus.DUE_SOON -> R.string.due_soon
    DueStatus.OK -> R.string.due_ok
    DueStatus.NO_HISTORY -> R.string.due_no_history
}

@Composable
internal fun statusColor(status: DueStatus): Color = when (status) {
    DueStatus.OVERDUE -> MaterialTheme.colorScheme.error
    DueStatus.DUE_SOON -> MaterialTheme.colorScheme.primary
    DueStatus.OK, DueStatus.NO_HISTORY -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
internal fun StatusIcon(status: DueStatus) {
    val icon: ImageVector = when (status) {
        DueStatus.OVERDUE -> Icons.Default.Warning
        DueStatus.DUE_SOON -> Icons.Default.DateRange
        DueStatus.OK -> Icons.Default.CheckCircle
        DueStatus.NO_HISTORY -> Icons.Default.Info
    }
    Icon(icon, contentDescription = null, tint = statusColor(status), modifier = Modifier.size(24.dp))
}

/** The deadline's name: the service, "Insurance", "ITV", the document's or the reminder's own name. */
@Composable
fun deadlineTitle(deadline: Deadline): String = when (deadline.kind) {
    DeadlineKind.MAINTENANCE -> deadline.maintenance?.let { dueTitle(it) }.orEmpty()
    DeadlineKind.INSURANCE -> stringResource(R.string.deadline_insurance)
    DeadlineKind.ITV -> stringResource(R.string.deadline_itv)
    DeadlineKind.DOCUMENT -> deadline.document?.name.orEmpty()
    DeadlineKind.REMINDER -> deadline.reminder?.title.orEmpty()
}

/** Any deadline, shown like a service item: status icon and word, name, when, and what is left. */
@Composable
fun DeadlineRow(deadline: Deadline, onClick: () -> Unit, subtitle: String? = null) {
    val item = deadline.maintenance
    if (item != null) {
        DueItemRow(item, onClick, subtitle)
        return
    }
    val detail = when (deadline.kind) {
        DeadlineKind.INSURANCE -> deadline.policy?.provider
        DeadlineKind.DOCUMENT -> deadline.document?.category?.let { stringResource(it.label) }
        DeadlineKind.REMINDER -> deadline.reminder?.category?.let { stringResource(it.label) }
        else -> null
    }
    val whenText = listOfNotNull(
        deadline.dueM?.let { stringResource(R.string.due_at_km, distanceText(it)) },
        deadline.dueDate?.let { stringResource(R.string.due_by_date, dateText(it)) },
    ).joinToString(" · ")
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusIcon(deadline.status)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(deadlineTitle(deadline), style = MaterialTheme.typography.titleSmall)
                listOfNotNull(subtitle, detail).takeIf { it.isNotEmpty() }?.let {
                    Text(it.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (whenText.isNotEmpty()) {
                    Text(whenText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(statusLabel(deadline.status)).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor(deadline.status),
                )
                remaining(deadline.metresLeft, deadline.daysLeft)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
                }
            }
        }
    }
}
