package app.garage_manager.ui.garage

import app.garage_manager.labels.label
import app.garage_manager.core.model.Document
import app.garage_manager.ui.papers.DocumentThumbnail
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.garage_manager.R
import app.garage_manager.core.model.VehicleStatus
import app.garage_manager.core.model.VehicleSummary
import app.garage_manager.ui.components.Panel
import app.garage_manager.ui.components.PlateBadge
import app.garage_manager.ui.components.ScreenHeader
import app.garage_manager.ui.format.currentLocale
import app.garage_manager.ui.format.formatNumber
import app.garage_manager.ui.format.LocalUnitSystem
import app.garage_manager.ui.format.distanceUnitLabel
import app.garage_manager.ui.theme.NumberStyles

@Composable
fun GarageScreen(
    onAddVehicle: () -> Unit,
    onOpenVehicle: (String) -> Unit,
    viewModel: GarageViewModel = hiltViewModel(),
) {
    val vehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(stringResource(R.string.nav_garage))
            val list = vehicles
            when {
                list == null -> Unit
                list.isEmpty() -> EmptyGarage(onAddVehicle)
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(list, key = { it.vehicle.id }) { summary ->
                        VehicleCard(summary, photos[summary.vehicle.id], onClick = { onOpenVehicle(summary.vehicle.id) })
                    }
                }
            }
        }
        if (!vehicles.isNullOrEmpty()) {
            ExtendedFloatingActionButton(
                onClick = onAddVehicle,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.vehicle_add)) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
        }
    }
}

@Composable
private fun EmptyGarage(onAddVehicle: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.garage_empty_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.garage_empty_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onAddVehicle) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.vehicle_add))
        }
    }
}

@Composable
private fun VehicleCard(summary: VehicleSummary, photo: Document?, onClick: () -> Unit) {
    val vehicle = summary.vehicle
    Panel(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (photo != null) DocumentThumbnail(photo.fileName, photo.fileType, 72.dp, Modifier.padding(start = 16.dp))
            Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        vehicle.nickname,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    vehicle.registrationNumber?.let { PlateBadge(it, Modifier.padding(start = 8.dp)) }
                }
                vehicle.displayName?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    val metres = summary.currentOdometerM
                    if (metres != null) {
                        Text(formatNumber(LocalUnitSystem.current.metresToDisplay(metres), currentLocale()), style = NumberStyles.large)
                        Text(
                            distanceUnitLabel(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, bottom = 3.dp),
                        )
                    } else {
                        Text(
                            stringResource(R.string.odometer_none),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (vehicle.status != VehicleStatus.ACTIVE) {
                        Text(
                            stringResource(vehicle.status.label).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
