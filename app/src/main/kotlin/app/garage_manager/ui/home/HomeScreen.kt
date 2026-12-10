package app.garage_manager.ui.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.garage_manager.R
import app.garage_manager.core.dashboard.Dashboard
import app.garage_manager.core.deadline.Deadline
import app.garage_manager.core.timeline.TimelineEvent
import app.garage_manager.data.repository.GarageDataSource
import app.garage_manager.data.settings.SettingsRepository
import app.garage_manager.ui.components.Chip
import app.garage_manager.ui.components.Hint
import app.garage_manager.ui.maintenance.DeadlineRow
import app.garage_manager.ui.timeline.EventOpener
import app.garage_manager.ui.timeline.TimelineList
import app.garage_manager.core.dashboard.DashboardBuilder
import app.garage_manager.core.dashboard.VehicleDashboard
import app.garage_manager.core.model.Money
import app.garage_manager.ui.components.OdometerDigits
import app.garage_manager.ui.components.Panel
import app.garage_manager.ui.components.PlateBadge
import app.garage_manager.ui.components.ScreenHeader
import app.garage_manager.ui.components.SectionLabel
import app.garage_manager.ui.format.consumptionText
import app.garage_manager.ui.format.currentLocale
import app.garage_manager.ui.format.distanceText
import app.garage_manager.ui.format.distanceUnitLabel
import app.garage_manager.ui.format.formatMoney
import app.garage_manager.ui.format.formatNumber
import app.garage_manager.ui.format.perDistanceText
import app.garage_manager.ui.theme.NumberStyles
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

private const val SELECTED_KEY = "selectedVehicleId"

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    data: GarageDataSource,
    settings: SettingsRepository,
    clock: Clock,
) : ViewModel() {
    /** Null while loading. */
    val dashboard: StateFlow<Dashboard?> = combine(data.observe(), settings.thresholds) { garage, thresholds ->
        DashboardBuilder.build(garage, LocalDate.now(clock), thresholds, clock.zone)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The chosen vehicle, or null for all vehicles. Survives rotation and process death. */
    val selectedId: StateFlow<String?> = savedState.getStateFlow(SELECTED_KEY, null)

    fun select(vehicleId: String?) {
        savedState[SELECTED_KEY] = vehicleId
    }
}

/** Home: one vehicle's dashboard, or all vehicles together. */
@Composable
fun HomeScreen(
    onOpenGarage: () -> Unit,
    onAddFuel: (vehicleId: String) -> Unit,
    onOpenDeadline: (Deadline) -> Unit,
    onOpenEvent: EventOpener,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val dashboard by viewModel.dashboard.collectAsStateWithLifecycle()
    val selectedId by viewModel.selectedId.collectAsStateWithLifecycle()
    var pickingVehicle by rememberSaveable { mutableStateOf(false) }

    val data = dashboard
    val vehicles = data?.vehicles.orEmpty()
    // With one vehicle there is nothing to choose; a stale selection (vehicle sold or deleted) falls back to all.
    val selected = vehicles.singleOrNull() ?: vehicles.firstOrNull { it.summary.vehicle.id == selectedId }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(stringResource(R.string.nav_home))
            if (data == null) return@Column
            if (vehicles.isEmpty()) {
                EmptyHome(onOpenGarage)
                return@Column
            }
            if (vehicles.size > 1) VehicleChips(vehicles, selected?.summary?.vehicle?.id, viewModel::select)
            val names = vehicles.associate { it.summary.vehicle.id to it.summary.vehicle.nickname }
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (selected != null) {
                    vehicleSection(selected, onOpenDeadline, onOpenEvent)
                } else {
                    allVehiclesSection(data, names, onSelect = viewModel::select, onOpenDeadline, onOpenEvent)
                }
            }
        }

        if (vehicles.isNotEmpty()) {
            ExtendedFloatingActionButton(
                onClick = {
                    val target = selected?.summary?.vehicle?.id
                    if (target != null) onAddFuel(target) else pickingVehicle = true
                },
                icon = { Icon(painterResource(R.drawable.ic_fuel), contentDescription = null) },
                text = { Text(stringResource(R.string.fuel_add)) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
        }
    }

    if (pickingVehicle) {
        AlertDialog(
            onDismissRequest = { pickingVehicle = false },
            title = { Text(stringResource(R.string.home_pick_vehicle)) },
            text = {
                Column {
                    vehicles.forEach { vehicle ->
                        TextButton(
                            onClick = {
                                pickingVehicle = false
                                onAddFuel(vehicle.summary.vehicle.id)
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(vehicle.summary.vehicle.nickname, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickingVehicle = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun EmptyHome(onOpenGarage: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.garage_empty_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.home_empty_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onOpenGarage) { Text(stringResource(R.string.home_go_to_garage)) }
    }
}

/** "All vehicles" plus one chip per vehicle; a check mark marks the selection besides the colour. */
@Composable
private fun VehicleChips(vehicles: List<VehicleDashboard>, selectedId: String?, onSelect: (String?) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Chip(stringResource(R.string.home_all_vehicles), selectedId == null) { onSelect(null) }
        vehicles.forEach { vehicle ->
            val id = vehicle.summary.vehicle.id
            Chip(vehicle.summary.vehicle.nickname, selectedId == id) { onSelect(id) }
        }
    }
}

private fun LazyListScope.vehicleSection(
    vehicle: VehicleDashboard,
    onOpenDeadline: (Deadline) -> Unit,
    onOpenEvent: EventOpener,
) {
    item {
        Panel {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(vehicle.summary.vehicle.nickname, style = MaterialTheme.typography.titleLarge)
                        vehicle.summary.vehicle.displayName?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    vehicle.summary.vehicle.registrationNumber?.let { PlateBadge(it) }
                }
                val metres = vehicle.summary.currentOdometerM
                if (metres != null) {
                    OdometerDigits(metres)
                } else {
                    Text(stringResource(R.string.odometer_none), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
    item {
        val notEnough = stringResource(R.string.fuel_stat_not_enough)
        Panel {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    MoneyStat(stringResource(R.string.fuel_stat_this_month), vehicle.thisMonth, Modifier.weight(1f))
                    MoneyStat(stringResource(R.string.fuel_stat_this_year), vehicle.thisYear, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Stat(
                        stringResource(R.string.fuel_stat_consumption),
                        vehicle.fuel.primaryAverage?.let { consumptionText(it) },
                        notEnough,
                        Modifier.weight(1f),
                    )
                    Stat(
                        stringResource(R.string.fuel_stat_cost_per_km, distanceUnitLabel()),
                        vehicle.fuel.costPerKm?.let { perDistanceText(it) },
                        notEnough,
                        Modifier.weight(1f),
                    )
                }
            }
        }
    }
    upcomingSection(vehicle.upcoming, names = null, onOpenDeadline)
    recentSection(vehicle.recent, names = null, onOpenEvent)
}

private fun LazyListScope.allVehiclesSection(
    dashboard: Dashboard,
    names: Map<String, String>,
    onSelect: (String?) -> Unit,
    onOpenDeadline: (Deadline) -> Unit,
    onOpenEvent: EventOpener,
) {
    item {
        Panel {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MoneyStat(stringResource(R.string.fuel_stat_this_month), dashboard.thisMonth, Modifier.weight(1f))
                MoneyStat(stringResource(R.string.fuel_stat_this_year), dashboard.thisYear, Modifier.weight(1f))
            }
        }
    }
    item { SectionLabel(R.string.home_vehicles) }
    dashboard.vehicles.forEach { vehicle ->
        item(key = vehicle.summary.vehicle.id) { VehicleCard(vehicle, onClick = { onSelect(vehicle.summary.vehicle.id) }) }
    }
    upcomingSection(dashboard.upcoming, names, onOpenDeadline)
    recentSection(dashboard.recent, names, onOpenEvent)
}

@Composable
private fun VehicleCard(vehicle: VehicleDashboard, onClick: () -> Unit) {
    val locale = currentLocale()
    Panel(onClick = onClick) {
        Row(
            Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    vehicle.summary.vehicle.nickname,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    vehicle.summary.currentOdometerM?.let { distanceText(it) }
                        ?: stringResource(R.string.odometer_none),
                    style = NumberStyles.medium,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    stringResource(R.string.fuel_stat_this_month).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // One line per currency: amounts in different currencies are never added together.
                vehicle.thisMonth.ifEmpty { listOf(Money(0)) }.forEach { Text(formatMoney(it, locale), style = NumberStyles.medium) }
            }
        }
    }
}

private fun LazyListScope.upcomingSection(
    items: List<Deadline>,
    names: Map<String, String>?,
    onOpenDeadline: (Deadline) -> Unit,
) {
    item { SectionLabel(R.string.service_coming_up) }
    item {
        if (items.isEmpty()) {
            Hint(stringResource(R.string.home_nothing_due))
        } else {
            Panel {
                Column {
                    items.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DeadlineRow(item, onClick = { onOpenDeadline(item) }, subtitle = names?.get(item.vehicleId))
                    }
                }
            }
        }
    }
}

private fun LazyListScope.recentSection(events: List<TimelineEvent>, names: Map<String, String>?, onOpenEvent: EventOpener) {
    item { SectionLabel(R.string.home_recent) }
    item {
        if (events.isEmpty()) Hint(stringResource(R.string.home_no_activity)) else TimelineList(events, names, onOpenEvent)
    }
}

/** A figure with its caption; [fallback] in words when there is no value. */
@Composable
private fun Stat(label: String, value: String?, fallback: String, modifier: Modifier = Modifier) {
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
    }
}

/** One line per currency; zero in the default currency when there were no costs. */
@Composable
private fun MoneyStat(label: String, amounts: List<Money>, modifier: Modifier = Modifier) {
    val locale = currentLocale()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        amounts.ifEmpty { listOf(Money(0)) }.forEach { Text(formatMoney(it, locale), style = NumberStyles.large) }
    }
}
