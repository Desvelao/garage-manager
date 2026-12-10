package app.garage_manager.ui.garage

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import app.garage_manager.R
import app.garage_manager.ui.components.RowDelete
import app.garage_manager.ui.components.RowMenuButton
import app.garage_manager.ui.components.fuelShareText
import app.garage_manager.core.fuel.Consumption
import app.garage_manager.core.fuel.EnergyUnit
import app.garage_manager.core.fuel.FuelSummary
import app.garage_manager.core.model.FuelRecord
import app.garage_manager.ui.components.Panel
import app.garage_manager.ui.components.SectionLabel
import app.garage_manager.ui.components.panelItems
import app.garage_manager.ui.format.consumptionText
import app.garage_manager.ui.format.dateText
import app.garage_manager.ui.format.distanceText
import app.garage_manager.ui.format.distanceUnitLabel
import app.garage_manager.ui.format.moneyText
import app.garage_manager.ui.format.perDistanceText
import app.garage_manager.ui.format.pricePerUnitText
import app.garage_manager.ui.format.quantityText
import app.garage_manager.ui.theme.NumberStyles

enum class DetailTab(val label: Int) {
    OVERVIEW(R.string.tab_overview),
    FUEL(R.string.tab_fuel),
    SERVICE(R.string.tab_service),
    EXPENSES(R.string.tab_expenses),
    MILEAGE(R.string.tab_mileage),
    PAPERS(R.string.tab_papers),
    TIMELINE(R.string.tab_timeline),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailTabs(selected: DetailTab, onSelect: (DetailTab) -> Unit) {
    // Scrollable: seven tabs do not fit a phone's width at a readable size.
    PrimaryScrollableTabRow(
        selectedTabIndex = selected.ordinal,
        containerColor = MaterialTheme.colorScheme.surface,
        edgePadding = 16.dp,
    ) {
        DetailTab.entries.forEach { tab ->
            Tab(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                text = { Text(stringResource(tab.label)) },
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The Fuel tab: figures, then every fill-up with what can be said about its consumption. */
fun LazyListScope.fuelTab(fuel: FuelOverview?, onAddFuel: () -> Unit, onViewFuel: (String) -> Unit, onEditFuel: (String) -> Unit, onDeleteFuel: (String) -> Unit) {
    item {
        Button(onClick = onAddFuel, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, contentDescription = null, Modifier.size(18.dp))
            Text(stringResource(R.string.fuel_add), Modifier.padding(start = 8.dp))
        }
    }
    if (fuel == null) return
    if (fuel.records.isEmpty()) {
        item {
            Text(
                stringResource(R.string.fuel_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    item { FuelFigures(fuel) }
    item { SectionLabel(R.string.fuel_history) }
    panelItems(fuel.records, key = { it.id }) { record ->
        FuelRow(record, fuel.summary.consumption[record.id], onClick = { onViewFuel(record.id) }, onEdit = { onEditFuel(record.id) }, onDelete = { onDeleteFuel(record.id) })
    }
}

@Composable
private fun FuelFigures(fuel: FuelOverview) {
    val summary = fuel.summary
    val notEnough = stringResource(R.string.fuel_stat_not_enough)
    // The headline energy first; a plug-in hybrid then shows its other energy's figures too.
    val energies = summary.byUnit.keys.sortedBy { it != summary.primary }
    Panel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ConsumptionFigure(summary, summary.primary, notEnough, Modifier.weight(1f))
                Figure(
                    stringResource(R.string.fuel_stat_cost_per_km, distanceUnitLabel()),
                    summary.costPerKm?.let { perDistanceText(it) },
                    fallback = notEnough,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Figure(stringResource(R.string.fuel_stat_this_month), moneyText(fuel.thisMonth), modifier = Modifier.weight(1f))
                Figure(stringResource(R.string.fuel_stat_this_year), moneyText(fuel.thisYear), modifier = Modifier.weight(1f))
            }
            energies.forEachIndexed { index, unit ->
                val price = summary.byUnit[unit]?.averagePricePerUnit?.let { pricePerUnitText(it, unit) }
                if (index == 0) {
                    Figure(stringResource(R.string.fuel_stat_avg_price), price, fallback = notEnough)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        ConsumptionFigure(summary, unit, notEnough, Modifier.weight(1f))
                        Figure(stringResource(R.string.fuel_stat_avg_price), price, fallback = notEnough, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** One energy's average consumption, with the distance it was measured over. */
@Composable
private fun ConsumptionFigure(summary: FuelSummary, unit: EnergyUnit?, notEnough: String, modifier: Modifier) {
    val average = unit?.let(summary::measured)
    Figure(
        stringResource(R.string.fuel_stat_consumption),
        average?.let { consumptionText(it) },
        fallback = notEnough,
        caption = average?.let { stringResource(R.string.fuel_stat_basis, distanceText(it.distanceM)) },
        modifier = modifier,
    )
}

@Composable
private fun Figure(label: String, value: String?, modifier: Modifier = Modifier, fallback: String = "", caption: String? = null) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (value != null) {
            // One line: a long value ("6.0 L/100 km") shrinks to fit the tile instead of wrapping.
            Text(
                value,
                style = NumberStyles.large,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = NumberStyles.large.fontSize),
            )
        } else {
            Text(fallback, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        caption?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FuelRow(record: FuelRecord, consumption: Consumption?, onClick: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(dateText(record.date), style = MaterialTheme.typography.titleSmall)
                    if (!record.fullTank) PartialTag()
                }
                Text(
                    quantityText(record.volumeMl, record.unit) + " · " + moneyText(record.total),
                    style = NumberStyles.medium,
                )
                Text(
                    listOfNotNull(distanceText(record.odometerM), record.station).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ConsumptionText(consumption, Modifier.weight(1f))
            RowMenuButton(onEdit, dateText(record.date), fuelShareText(record), RowDelete(R.string.fuel_delete_title, R.string.fuel_delete_body, onDelete))
        }
    }
}

/** "Partial" in words, not only colour. */
@Composable
private fun PartialTag() {
    Surface(shape = MaterialTheme.shapes.extraSmall, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(
            stringResource(R.string.fuel_partial).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun ConsumptionText(consumption: Consumption?, modifier: Modifier) {
    when (consumption) {
        is Consumption.Measured -> Text(
            consumptionText(consumption),
            style = NumberStyles.medium,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.End,
            modifier = modifier,
        )
        null -> Unit
        else -> Text(
            stringResource(
                when (consumption) {
                    Consumption.CountedInNextFullTank -> R.string.fuel_consumption_counted
                    Consumption.WaitingForFullTank -> R.string.fuel_consumption_waiting
                    Consumption.NoStartingPoint -> R.string.fuel_consumption_start
                    Consumption.InvalidDistance -> R.string.fuel_consumption_invalid
                    Consumption.MissedFillUp -> R.string.fuel_consumption_missed
                    is Consumption.Measured -> error("handled above")
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = modifier,
        )
    }
}
