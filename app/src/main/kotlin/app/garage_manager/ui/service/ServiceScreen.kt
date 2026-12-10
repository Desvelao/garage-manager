package app.garage_manager.ui.service

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.garage_manager.R
import app.garage_manager.core.deadline.Deadline
import app.garage_manager.core.deadline.Deadlines
import app.garage_manager.core.model.VehicleStatus
import app.garage_manager.core.model.VehicleSummary
import app.garage_manager.data.repository.GarageDataSource
import app.garage_manager.data.settings.SettingsRepository
import app.garage_manager.ui.components.Panel
import app.garage_manager.ui.components.ScreenHeader
import app.garage_manager.ui.maintenance.DeadlineRow
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class VehicleDue(val summary: VehicleSummary, val items: List<Deadline>)

data class ServiceOverviewState(val vehicles: List<VehicleSummary>, val due: List<VehicleDue>)

@HiltViewModel
class ServiceViewModel @Inject constructor(
    data: GarageDataSource,
    settings: SettingsRepository,
    clock: Clock,
) : ViewModel() {
    /**
     * Active vehicles with something due (services, insurance, ITV, documents, reminders), the one with the most
     * urgent item first. Null while loading.
     */
    val state: StateFlow<ServiceOverviewState?> = combine(data.observe(), settings.thresholds) { garage, thresholds ->
        val today = LocalDate.now(clock)
        val active = garage.vehicles.filter { it.vehicle.status == VehicleStatus.ACTIVE }
        val due = active.map { s -> VehicleDue(s, garage.forVehicle(s.vehicle.id).deadlines(today, thresholds)) }
            .filter { it.items.isNotEmpty() }
            .sortedWith(compareBy(Deadlines.urgency) { it.items.first() })
        ServiceOverviewState(active, due)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** The Service tab: everything that is due across all vehicles. Tapping an item deals with it. */
@Composable
fun ServiceScreen(
    onOpenDeadline: (Deadline) -> Unit,
    onAddReminder: (vehicleId: String) -> Unit,
    viewModel: ServiceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }
    val vehicles = state?.vehicles.orEmpty()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(stringResource(R.string.nav_service))
            val list = state?.due ?: return@Column
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (list.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.service_overview_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                list.forEach { vehicleDue ->
                    item(key = vehicleDue.summary.vehicle.id) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                vehicleDue.summary.vehicle.nickname,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics { heading() },
                            )
                            Panel {
                                Column {
                                    vehicleDue.items.forEachIndexed { index, item ->
                                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        DeadlineRow(item, onClick = { onOpenDeadline(item) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (vehicles.isNotEmpty()) {
            ExtendedFloatingActionButton(
                onClick = { vehicles.singleOrNull()?.let { onAddReminder(it.vehicle.id) } ?: run { picking = true } },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.reminder_add)) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
        }
    }

    if (picking) {
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text(stringResource(R.string.reminder_pick_vehicle)) },
            text = {
                Column {
                    vehicles.forEach { summary ->
                        TextButton(
                            onClick = {
                                picking = false
                                onAddReminder(summary.vehicle.id)
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(summary.vehicle.nickname, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
