package app.garage_manager.ui.statistics

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.garage_manager.R
import app.garage_manager.ui.components.shareFile
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import app.garage_manager.ui.components.ShareMenuButton
import app.garage_manager.ui.components.statisticsShareText
import app.garage_manager.core.analytics.Analytics
import app.garage_manager.core.analytics.AnalyticsReport
import app.garage_manager.core.analytics.Period
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.VehicleSummary
import app.garage_manager.data.backup.CsvExporter
import app.garage_manager.data.repository.GarageDataSource
import app.garage_manager.ui.charts.BarChart
import app.garage_manager.ui.charts.ChartPoint
import app.garage_manager.ui.charts.LineChart
import app.garage_manager.ui.components.Caption
import app.garage_manager.ui.components.Chip
import app.garage_manager.ui.components.Hint
import app.garage_manager.ui.components.Panel
import app.garage_manager.ui.components.ScreenHeader
import app.garage_manager.ui.components.SectionLabel
import app.garage_manager.ui.format.LocalUnitSystem
import app.garage_manager.ui.format.consumptionFormat
import app.garage_manager.ui.format.consumptionText
import app.garage_manager.ui.format.currentLocale
import app.garage_manager.ui.format.distanceUnitLabel
import app.garage_manager.ui.format.perDistanceText
import app.garage_manager.ui.format.dateText
import app.garage_manager.ui.format.formatDecimal
import app.garage_manager.ui.format.formatMoney
import app.garage_manager.ui.format.formatNumber
import app.garage_manager.ui.format.formatPercent
import app.garage_manager.ui.format.distanceText
import app.garage_manager.labels.label
import app.garage_manager.ui.format.shortMonthYear
import app.garage_manager.ui.theme.NumberStyles
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the Statistics screen shows: the vehicles to choose from and the report for the current choice. */
data class StatisticsState(val vehicles: List<VehicleSummary>, val selectedId: String?, val year: Int?, val report: AnalyticsReport)

@HiltViewModel
class StatisticsViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    data: GarageDataSource,
    private val exporter: CsvExporter,
    @ApplicationContext private val context: Context,
    private val clock: Clock,
) : ViewModel() {
    private val selectedId = savedState.getStateFlow<String?>(VEHICLE_KEY, null)

    /** A calendar year, or null for the last twelve months. */
    private val year = savedState.getStateFlow<Int?>(YEAR_KEY, null)

    val state: StateFlow<StatisticsState?> = combine(data.observe(), selectedId, year) { garage, id, y ->
        val today = LocalDate.now(clock)
        // A stale selection (vehicle deleted) falls back to all vehicles; with one vehicle there is nothing to choose.
        val chosen = garage.vehicles.singleOrNull()?.vehicle?.id ?: id?.takeIf { s -> garage.vehicles.any { it.vehicle.id == s } }
        val period = y?.let { Period.year(it) } ?: Period.last12Months(today)
        StatisticsState(
            vehicles = garage.vehicles,
            selectedId = chosen,
            year = y,
            report = Analytics.report(chosen?.let { garage.forVehicle(it) } ?: garage, period),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val currentYear: Int get() = LocalDate.now(clock).year

    fun select(vehicleId: String?) {
        savedState[VEHICLE_KEY] = vehicleId
    }

    fun showYear(year: Int?) {
        savedState[YEAR_KEY] = year?.coerceAtMost(currentYear)
    }

    /** Writes the costs CSV to the cache and hands back a URI to share; null when it could not be written. */
    fun shareCosts(onReady: (Uri?) -> Unit) {
        val vehicle = state.value?.selectedId
        viewModelScope.launch {
            val uri = try {
                exporter.writeForSharing(CsvExporter.Kind.COSTS, LocalDateTime.now(clock).format(STAMP), vehicle)
            } catch (e: Exception) {
                null
            }
            onReady(uri)
        }
    }

    fun exportCosts(uri: Uri, onDone: (Boolean) -> Unit) {
        val vehicle = state.value?.selectedId
        viewModelScope.launch {
            val ok = try {
                context.contentResolver.openOutputStream(uri, "wt")?.use { exporter.write(CsvExporter.Kind.COSTS, it, vehicle) } != null
            } catch (e: Exception) {
                false
            }
            onDone(ok)
        }
    }

    private companion object {
        const val VEHICLE_KEY = "vehicle"
        const val YEAR_KEY = "year"
        val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")
    }
}

@Composable
fun StatisticsScreen(viewModel: StatisticsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let {
            viewModel.exportCosts(it) { ok ->
                Toast.makeText(context, if (ok) R.string.export_csv_done else R.string.export_csv_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        val current = state
        ScreenHeader(stringResource(R.string.nav_statistics), actions = {
            if (current != null && current.vehicles.isNotEmpty()) {
                val scope = current.vehicles.firstOrNull { it.vehicle.id == current.selectedId }?.vehicle?.nickname
                    ?: stringResource(R.string.home_all_vehicles)
                ShareMenuButton(
                    stringResource(R.string.nav_statistics),
                    statisticsShareText(current.report, scope),
                    extraItems = listOf(
                        stringResource(R.string.share_csv_costs) to {
                            viewModel.shareCosts { uri ->
                                if (uri != null) shareFile(context, uri, "text/csv")
                                else Toast.makeText(context, R.string.export_csv_failed, Toast.LENGTH_SHORT).show()
                            }
                        },
                    ),
                )
            }
        })
        val s = current ?: return@Column
        if (s.vehicles.isEmpty()) {
            Text(
                stringResource(R.string.home_empty_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
            return@Column
        }
        Controls(s, viewModel)
        val report = s.report
        val single = s.selectedId != null
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Totals(report) }
            if (report.totals.size > 1) {
                item { Hint(stringResource(R.string.stats_currency_note, report.currency)) }
            }
            if (report.entryCount == 0) {
                item { Hint(stringResource(R.string.stats_no_data)) }
            } else {
                item { SectionLabel(R.string.stats_by_month) }
                item { Panel { MonthBars(report, Modifier.padding(16.dp)) } }
                if (report.byCategory.isNotEmpty()) {
                    item { SectionLabel(R.string.stats_by_category) }
                    item {
                        ShareTable(report.byCategory.map { Share(stringResource(it.category.label), it.amount, it.percent) })
                    }
                }
                if (report.maintenance.isNotEmpty()) {
                    item { SectionLabel(R.string.stats_maintenance) }
                    item {
                        ShareTable(report.maintenance.map { Share(stringResource(it.category.label), it.amount, it.percent) })
                    }
                }
            }
            if (single) {
                item { SectionLabel(R.string.stats_consumption) }
                item { Panel { Consumption(report, Modifier.padding(16.dp)) } }
            }
            if (report.mileageByMonth.any { it.second > 0 }) {
                item { SectionLabel(R.string.stats_mileage) }
                item { Panel { MileageBars(report, Modifier.padding(16.dp)) } }
            }
            if (report.vehicles.size > 1) {
                item { SectionLabel(R.string.stats_compare) }
                item { Comparison(report) }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { export.launch("costs.csv") }) { Text(stringResource(R.string.export_csv_costs)) }
                }
            }
        }
    }
}

@Composable
private fun Controls(state: StatisticsState, viewModel: StatisticsViewModel) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (state.vehicles.size > 1) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(stringResource(R.string.home_all_vehicles), state.selectedId == null) { viewModel.select(null) }
                state.vehicles.forEach { v -> Chip(v.vehicle.nickname, state.selectedId == v.vehicle.id) { viewModel.select(v.vehicle.id) } }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Chip(stringResource(R.string.stats_last_12_months), state.year == null) { viewModel.showYear(null) }
            val year = state.year ?: viewModel.currentYear
            IconButton(onClick = { viewModel.showYear(year - 1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.stats_previous_year))
            }
            Chip(year.toString(), state.year != null) { viewModel.showYear(year) }
            IconButton(onClick = { viewModel.showYear(year + 1) }, enabled = state.year != null && year < viewModel.currentYear) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.stats_next_year))
            }
        }
    }
}

@Composable
private fun Totals(report: AnalyticsReport) {
    val locale = currentLocale()
    Panel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                stringResource(R.string.stats_period, dateText(report.period.from), dateText(report.period.to)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Caption(stringResource(R.string.stats_spent))
                    report.totals.ifEmpty { listOf(Money(0, report.currency)) }.forEach { Text(formatMoney(it, locale), style = NumberStyles.large) }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Caption(stringResource(R.string.stats_driven))
                    val metres = report.distanceM
                    if (metres != null) Text(distanceText(metres), style = NumberStyles.large) else Hint(stringResource(R.string.stats_driven_unknown))
                }
            }
            report.costPerKm?.let { perKm ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Caption(stringResource(R.string.stats_cost_per_km, distanceUnitLabel()))
                    Text(perDistanceText(perKm, report.currency), style = NumberStyles.large)
                    Text(stringResource(R.string.stats_estimated), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun MonthBars(report: AnalyticsReport, modifier: Modifier) {
    val locale = currentLocale()
    val points = report.byMonth.map { (month, money) ->
        ChartPoint(
            shortMonthYear(month, locale),
            money.minorUnits.toDouble(),
            formatMoney(money, locale),
        )
    }
    val top = points.maxBy { it.value }
    BarChart(points, stringResource(R.string.stats_chart_months, points.size, top.text, top.label), modifier)
}

@Composable
private fun MileageBars(report: AnalyticsReport, modifier: Modifier) {
    val locale = currentLocale()
    val units = LocalUnitSystem.current
    val points = report.mileageByMonth.map { (month, metres) ->
        ChartPoint(shortMonthYear(month, locale), units.metresToDisplay(metres).toDouble(), distanceText(metres))
    }
    val top = points.maxBy { it.value }
    BarChart(points, stringResource(R.string.stats_chart_months, points.size, top.text, top.label), modifier)
}

/** One chart per energy (a plug-in hybrid has two), each in its own unit: L/100 km or mpg, kWh per 100 km or mi. */
@Composable
private fun Consumption(report: AnalyticsReport, modifier: Modifier) {
    val locale = currentLocale()
    if (report.consumption.isEmpty()) {
        Hint(stringResource(R.string.stats_consumption_none), modifier)
        return
    }
    val resources = LocalResources.current
    val units = LocalUnitSystem.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        report.consumption.forEach { (unit, stretches) ->
            val format = { v: BigDecimal -> resources.getString(consumptionFormat(unit, units), formatDecimal(v, locale, 1)) }
            val points = stretches.map { (date, m) -> m.value(units).let { ChartPoint(dateText(date), it.toDouble(), format(it)) } }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                report.averageConsumption[unit]?.let {
                    Text(stringResource(R.string.stats_consumption_avg, format(it.value(units))), style = MaterialTheme.typography.bodyMedium)
                }
                LineChart(points, stringResource(R.string.stats_chart_line, points.size, points.first().text, points.last().text))
            }
        }
    }
}

private data class Share(val label: String, val amount: Money, val percent: BigDecimal)

/** A table of shares: each row names the part, shows its amount and share as text, and a bar for its size. */
@Composable
private fun ShareTable(rows: List<Share>) {
    val locale = currentLocale()
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val bar = MaterialTheme.colorScheme.primary
    Panel {
        Column {
            rows.forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(row.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(formatPercent(row.percent, locale), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatMoney(row.amount, locale), style = NumberStyles.medium)
                    }
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.extraSmall).background(track)) {
                        val fraction = (row.percent.toFloat() / 100f).coerceIn(0f, 1f)
                        if (fraction > 0f) {
                            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(MaterialTheme.shapes.extraSmall).background(bar))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Comparison(report: AnalyticsReport) {
    val locale = currentLocale()
    val units = LocalUnitSystem.current
    val none = stringResource(R.string.stats_none_value)
    Panel {
        Column(Modifier.padding(vertical = 8.dp)) {
            ComparisonRow(
                listOf(
                    stringResource(R.string.stats_col_vehicle),
                    stringResource(R.string.stats_col_spent),
                    distanceUnitLabel(),
                    stringResource(R.string.stats_col_cost_km, distanceUnitLabel()),
                    stringResource(R.string.stats_col_consumption),
                ),
                header = true,
            )
            report.vehicles.forEach { v ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ComparisonRow(
                    listOf(
                        v.summary.vehicle.nickname,
                        formatMoney(v.spent, locale),
                        v.distanceM?.let { formatNumber(units.metresToDisplay(it), locale) } ?: none,
                        v.costPerKm?.let { perDistanceText(it, report.currency) } ?: none,
                        v.averageConsumption.values.map { consumptionText(it) }.joinToString("\n").ifEmpty { none },
                    ),
                    header = false,
                )
            }
        }
    }
}

@Composable
private fun ComparisonRow(cells: List<String>, header: Boolean) {
    // Weighted columns fill the width (the vehicle name and the consumption get more room). Long values are cut with
    // an ellipsis, except the consumption: a plug-in hybrid has one line per energy, each with its unit.
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        cells.forEachIndexed { index, text ->
            val last = index == cells.lastIndex
            Text(
                text,
                style = if (header) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall,
                color = if (header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textAlign = if (index == 0) TextAlign.Start else TextAlign.End,
                modifier = Modifier.weight(if (index == 0 || last) 1.4f else 1f),
                maxLines = if (last) 3 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

