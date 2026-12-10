package app.garage_manager.ui.timeline

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.garage_manager.R
import app.garage_manager.core.fuel.EnergyUnit
import app.garage_manager.core.timeline.TimelineEvent
import app.garage_manager.core.timeline.TimelineFilter
import app.garage_manager.core.timeline.TimelineKind
import app.garage_manager.ui.components.Chip
import app.garage_manager.ui.components.Panel
import app.garage_manager.ui.components.panelItems
import app.garage_manager.ui.format.currentLocale
import app.garage_manager.ui.format.dateText
import app.garage_manager.ui.format.formatDecimal
import app.garage_manager.ui.format.distanceText
import app.garage_manager.ui.format.moneyText
import app.garage_manager.ui.format.quantityText
import app.garage_manager.labels.label
import app.garage_manager.ui.theme.NumberStyles
import java.io.Serializable
import java.math.BigDecimal
import java.time.LocalDate

/** The Timeline tab's filter: kinds shown and an optional year. */
data class TimelineSelection(val kinds: Set<TimelineKind> = TimelineKind.entries.toSet(), val year: Int? = null) : Serializable {
    fun toFilter() = TimelineFilter(
        kinds = kinds,
        from = year?.let { LocalDate.of(it, 1, 1) },
        to = year?.let { LocalDate.of(it, 12, 31) },
    )
}

/** What tapping an event does: open its record, or null when it has nothing to open (the row is then not tappable). */
typealias EventOpener = (TimelineEvent) -> (() -> Unit)?

fun LazyListScope.timelineTab(
    events: List<TimelineEvent>?,
    selection: TimelineSelection,
    onSelect: (TimelineSelection) -> Unit,
    onOpen: EventOpener,
) {
    if (events == null) return
    val years = events.map { it.date.year }.distinct().sortedDescending()
    val kinds = TimelineKind.entries.filter { kind -> events.any { it.kind == kind } }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ChipRow {
                Chip(stringResource(R.string.timeline_all_years), selection.year == null) { onSelect(selection.copy(year = null)) }
                years.forEach { year -> Chip(year.toString(), selection.year == year) { onSelect(selection.copy(year = year)) } }
            }
            if (kinds.size > 1) {
                ChipRow {
                    kinds.forEach { kind ->
                        val on = kind in selection.kinds
                        Chip(stringResource(kind.label), on) {
                            onSelect(selection.copy(kinds = if (on) selection.kinds - kind else selection.kinds + kind))
                        }
                    }
                }
            }
        }
    }
    val filter = selection.toFilter()
    val shown = events.filter(filter::matches)
    if (shown.isEmpty()) {
        item {
            Text(stringResource(R.string.timeline_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        panelItems(shown, key = { "${it.kind}:${it.sourceId}" }) { event -> TimelineRow(event, prefix = null, onClick = onOpen(event)) }
    }
}

@Composable
fun TimelineList(events: List<TimelineEvent>, names: Map<String, String>?, onOpen: EventOpener) {
    Panel {
        Column {
            events.forEachIndexed { index, event ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TimelineRow(event, names?.get(event.vehicleId), onClick = onOpen(event))
            }
        }
    }
}

/** One event: what it was (kind and its category or result), its title, date and mileage, and its amount. */
@Composable
fun TimelineRow(event: TimelineEvent, prefix: String?, onClick: (() -> Unit)?) {
    val locale = currentLocale()
    val what = listOfNotNull(
        stringResource(event.kind.label),
        event.maintenanceCategory?.let { stringResource(it.label) },
        event.expenseCategory?.let { stringResource(it.label) },
        event.documentCategory?.let { stringResource(it.label) },
        event.inspectionResult?.let { stringResource(it.label) },
    ).distinct().joinToString(" · ")
    val title = if (event.kind == TimelineKind.PURCHASE) stringResource(R.string.timeline_bought) else event.title
    val details = listOfNotNull(
        prefix,
        dateText(event.date),
        event.odometerM?.let { distanceText(it) },
        event.volumeMl?.let { quantityText(it, event.unit ?: EnergyUnit.LIQUID) },
    ).joinToString(" · ")
    val content: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(what, style = MaterialTheme.typography.titleSmall)
                title?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            event.amount?.let { Text(moneyText(it), style = NumberStyles.medium) }
        }
    }
    if (onClick != null) {
        Surface(onClick = onClick, color = MaterialTheme.colorScheme.surfaceContainer, content = content)
    } else {
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, content = content)
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        content()
    }
}

