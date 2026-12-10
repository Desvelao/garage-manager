package app.garage_manager.ui.garage

import app.garage_manager.labels.label
import android.widget.Toast
import androidx.compose.ui.platform.LocalResources
import app.garage_manager.core.model.VehicleSummary
import app.garage_manager.core.share.ShareText
import app.garage_manager.ui.components.shareFile
import app.garage_manager.data.backup.CsvExporter
import app.garage_manager.ui.format.LocalUnitSystem
import app.garage_manager.ui.format.formatDate
import app.garage_manager.ui.format.formatDistance
import app.garage_manager.ui.components.panelItems
import app.garage_manager.ui.timeline.EventOpener
import app.garage_manager.ui.timeline.timelineTab
import app.garage_manager.ui.papers.documentFile
import app.garage_manager.ui.papers.decodeThumbnail
import app.garage_manager.ui.papers.papersTab
import app.garage_manager.ui.detail.RecordKind
import app.garage_manager.ui.papers.PaperDeletes
import app.garage_manager.ui.papers.PapersActions
import app.garage_manager.core.model.Document
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.produceState
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.garage_manager.R
import app.garage_manager.core.common.FieldError
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.Vehicle
import app.garage_manager.core.odometer.MileageCheck
import app.garage_manager.ui.components.ConfirmDeleteDialog
import app.garage_manager.ui.components.DateField
import app.garage_manager.ui.components.OdometerDigits
import app.garage_manager.ui.components.Panel
import app.garage_manager.ui.components.PlateBadge
import app.garage_manager.ui.components.ScreenHeader
import app.garage_manager.ui.components.ShareMenuButton
import app.garage_manager.ui.components.SectionLabel
import app.garage_manager.ui.components.TextInput
import app.garage_manager.ui.format.currentLocale
import app.garage_manager.ui.format.dateText
import app.garage_manager.ui.format.formatNumber
import app.garage_manager.ui.format.distanceText
import app.garage_manager.ui.format.moneyText
import app.garage_manager.ui.format.distanceUnitLabel
import app.garage_manager.ui.expense.ExpenseActions
import app.garage_manager.ui.expense.expensesTab
import app.garage_manager.ui.maintenance.ServiceActions
import app.garage_manager.ui.maintenance.serviceTab
import app.garage_manager.ui.theme.NumberStyles

@Composable
fun VehicleDetailScreen(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onAddFuel: (String) -> Unit,
    onViewFuel: (vehicleId: String, fuelId: String) -> Unit,
    onEditFuel: (vehicleId: String, fuelId: String) -> Unit,
    serviceNavigation: (vehicleId: String) -> ServiceActions,
    expenseNavigation: (vehicleId: String) -> ExpenseActions,
    papersNavigation: (vehicleId: String, completeReminder: (String) -> Unit) -> PapersActions,
    onOpenEvent: EventOpener,
    onAddPhoto: (vehicleId: String) -> Unit,
    onOpenDocument: (vehicleId: String, documentId: String) -> Unit,
    viewModel: VehicleDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val readings by viewModel.readings.collectAsStateWithLifecycle()
    val fuel by viewModel.fuel.collectAsStateWithLifecycle()
    val service by viewModel.service.collectAsStateWithLifecycle()
    val serviceActions = remember(viewModel.vehicleId) { serviceNavigation(viewModel.vehicleId) }
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val expenseActions = remember(viewModel.vehicleId) { expenseNavigation(viewModel.vehicleId) }
    val papers by viewModel.papers.collectAsStateWithLifecycle()
    val papersActions = remember(viewModel.vehicleId) { papersNavigation(viewModel.vehicleId, viewModel::completeReminder) }
    val paperDeletes = remember(viewModel) { PaperDeletes(
            { viewModel.deleteRecord(RecordKind.POLICY, it) },
            { viewModel.deleteRecord(RecordKind.INSPECTION, it) },
            { viewModel.deleteRecord(RecordKind.REMINDER, it) },
            viewModel::deleteDocument,
        ) }
    val timeline by viewModel.timeline.collectAsStateWithLifecycle()
    val photo by viewModel.photo.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(DetailTab.OVERVIEW) }
    val addFuel = { onAddFuel(viewModel.vehicleId) }
    val viewFuel = { fuelId: String -> onViewFuel(viewModel.vehicleId, fuelId) }
    val editFuel = { fuelId: String -> onEditFuel(viewModel.vehicleId, fuelId) }

    // Deleted (here or elsewhere) or never existed: leave.
    LaunchedEffect(state) { if (state == VehicleDetailState.Missing) onBack() }

    val summary = (state as? VehicleDetailState.Loaded)?.summary
    val context = LocalContext.current
    val shareCard = summary?.let { vehicleCardText(it) }
    val shareCsv = { kind: CsvExporter.Kind ->
        viewModel.shareCsv(kind) { uri ->
            if (uri != null) shareFile(context, uri, "text/csv") else Toast.makeText(context, R.string.export_csv_failed, Toast.LENGTH_SHORT).show()
        }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = summary?.vehicle?.nickname.orEmpty(),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
            },
            actions = {
                if (summary != null && shareCard != null) {
                    ShareMenuButton(
                        summary.vehicle.nickname,
                        shareCard,
                        extraItems = listOf(
                            stringResource(R.string.share_csv_fuel) to { shareCsv(CsvExporter.Kind.FUEL) },
                            stringResource(R.string.share_csv_services) to { shareCsv(CsvExporter.Kind.SERVICES) },
                            stringResource(R.string.share_csv_costs) to { shareCsv(CsvExporter.Kind.COSTS) },
                        ),
                    )
                }
                if (summary != null) {
                    IconButton(onClick = { onEdit(viewModel.vehicleId) }) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_edit))
                    }
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                    }
                }
            },
        )
        if (summary == null) return@Column
        val vehicle = summary.vehicle

        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                vehicle.displayName ?: stringResource(vehicle.type.label),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            vehicle.registrationNumber?.let { PlateBadge(it) }
        }
        DetailTabs(selected = tab, onSelect = { tab = it })

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (tab) {
                DetailTab.OVERVIEW -> {
                    item {
                        val current = photo
                        if (current != null) {
                            VehiclePhoto(current, vehicle.nickname, onClick = { onOpenDocument(viewModel.vehicleId, current.id) })
                        } else {
                            OutlinedButton(onClick = { onAddPhoto(viewModel.vehicleId) }) {
                                Icon(Icons.Default.Add, contentDescription = null, Modifier.size(18.dp))
                                Text(stringResource(R.string.vehicle_photo_add), Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                    item { OdometerCard(summary.currentOdometerM, onAdd = viewModel::openAddReading) }
                    item { SectionLabel(R.string.vehicle_details) }
                    item { SpecsPanel(vehicle) }
                }
                DetailTab.FUEL -> fuelTab(fuel, onAddFuel = addFuel, onViewFuel = viewFuel, onEditFuel = editFuel, onDeleteFuel = { viewModel.deleteRecord(RecordKind.FUEL, it) })
                DetailTab.SERVICE -> serviceTab(service, serviceActions) { viewModel.deleteRecord(RecordKind.SERVICE, it) }
                DetailTab.EXPENSES -> expensesTab(expenses, expenseActions, viewModel::deleteCost)
                DetailTab.PAPERS -> papersTab(papers, papersActions, viewModel.documentSearch, paperDeletes)
                DetailTab.TIMELINE -> timelineTab(timeline, viewModel.timelineSelection, { viewModel.timelineSelection = it }, onOpenEvent)
                DetailTab.MILEAGE -> {
                    item {
                        FilledTonalButton(onClick = viewModel::openAddReading) {
                            Icon(Icons.Default.Add, contentDescription = null, Modifier.size(18.dp))
                            Text(stringResource(R.string.odometer_add), Modifier.padding(start = 8.dp))
                        }
                    }
                    item { SectionLabel(R.string.odometer_history) }
                    if (readings.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.odometer_none),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        panelItems(readings, key = { it.id }) { reading ->
                            ReadingRow(reading, onClick = { viewModel.openEditReading(reading) })
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete && summary != null) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.vehicle_delete_title, summary.vehicle.nickname),
            body = stringResource(R.string.vehicle_delete_body),
            onConfirm = {
                confirmDelete = false
                viewModel.delete()
            },
            onDismiss = { confirmDelete = false },
        )
    }

    viewModel.readingDraft?.let { draft ->
        AddReadingDialog(
            draft = draft,
            busy = viewModel.readingBusy,
            onChange = viewModel::updateReading,
            onSave = viewModel::saveReading,
            onDelete = viewModel::deleteReading,
            onDismiss = viewModel::dismissReading,
        )
    }
}

/** The vehicle's photo, full width; tapping opens the document. */
@Composable
private fun VehiclePhoto(photo: Document, nickname: String, onClick: () -> Unit) {
    val context = LocalContext.current
    val widthPx = with(LocalDensity.current) { 400.dp.roundToPx() }
    val bitmap by produceState<ImageBitmap?>(null, photo.fileName) {
        value = decodeThumbnail(documentFile(context, photo.fileName), widthPx)?.asImageBitmap()
    }
    val image = bitmap ?: return
    Surface(onClick = onClick, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth().height(200.dp)) {
        Image(
            image,
            contentDescription = stringResource(R.string.vehicle_photo_description, nickname),
            contentScale = ContentScale.Crop,
            modifier = Modifier.clip(MaterialTheme.shapes.large),
        )
    }
}

/** Odometer shown as digit boxes (style B); the last digit is highlighted. */
@Composable
private fun OdometerCard(metres: Long?, onAdd: () -> Unit) {
    Panel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.odometer_title).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (metres != null) {
                OdometerDigits(metres)
            } else {
                Text(stringResource(R.string.odometer_none), style = MaterialTheme.typography.bodyLarge)
            }
            FilledTonalButton(onClick = onAdd) {
                Icon(Icons.Default.Add, contentDescription = null, Modifier.size(18.dp))
                Text(stringResource(R.string.odometer_add), Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun ReadingRow(reading: OdometerReading, onClick: () -> Unit) {
    // Only readings typed by hand can be changed here; the others change with their fill-up, service or inspection.
    val clickable = if (reading.isEditable) Modifier.clickable(onClickLabel = stringResource(R.string.odometer_edit), onClick = onClick) else Modifier
    Row(
        clickable.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(dateText(reading.date), style = MaterialTheme.typography.titleSmall)
            Text(
                reading.notes ?: stringResource(reading.source.label),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(distanceText(reading.odometerM), style = NumberStyles.medium)
    }
}

@Composable
private fun SpecsPanel(vehicle: Vehicle) {
    val locale = currentLocale()
    val rows = buildList {
        add(R.string.field_type to stringResource(vehicle.type.label))
        vehicle.fuelType?.let { add(R.string.field_fuel_type to stringResource(it.label)) }
        vehicle.engineCapacityCc?.let { add(R.string.field_engine_capacity to stringResource(R.string.unit_cc, formatNumber(it.toLong(), locale))) }
        vehicle.powerHp?.let { add(R.string.field_power to stringResource(R.string.unit_hp, formatNumber(it.toLong(), locale))) }
        vehicle.transmission?.let { add(R.string.field_transmission to stringResource(it.label)) }
        vehicle.color?.let { add(R.string.field_color to it) }
        vehicle.vin?.let { add(R.string.field_vin to it) }
        vehicle.registrationDate?.let { add(R.string.field_registration_date to dateText(it)) }
        vehicle.purchaseDate?.let { add(R.string.field_purchase_date to dateText(it)) }
        vehicle.purchasePrice?.let { add(R.string.field_purchase_price to moneyText(it)) }
        add(R.string.field_status to stringResource(vehicle.status.label))
        vehicle.notes?.let { add(R.string.field_notes to it) }
    }
    Panel {
        Column {
            rows.forEachIndexed { index, (label, value) ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        stringResource(label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1.4f))
                }
            }
        }
    }
}

@Composable
private fun AddReadingDialog(
    draft: ReadingDraft,
    busy: Boolean,
    onChange: ((ReadingDraft) -> ReadingDraft) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var confirmDeleteReading by remember { mutableStateOf(false) }
    if (confirmDeleteReading) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.odometer_delete_title),
            body = stringResource(R.string.odometer_delete_body),
            onConfirm = {
                confirmDeleteReading = false
                onDelete()
            },
            onDismiss = { confirmDeleteReading = false },
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (draft.editingId != null) R.string.odometer_edit else R.string.odometer_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DateField(
                    stringResource(R.string.field_date),
                    draft.date,
                    { d -> d?.let { onChange { it.copy(date = d) } } },
                    allowClear = false,
                    error = draft.error?.takeIf { it == FieldError.DATE_IN_FUTURE },
                )
                TextInput(
                    stringResource(R.string.field_odometer, distanceUnitLabel()),
                    draft.km,
                    { v -> onChange { it.copy(km = v) } },
                    error = draft.error?.takeIf { it != FieldError.DATE_IN_FUTURE },
                    keyboardType = KeyboardType.Number,
                )
                TextInput(stringResource(R.string.field_notes), draft.notes, { v -> onChange { it.copy(notes = v) } })
                draft.warning?.let { MileageWarning(it) }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = !busy) {
                Text(stringResource(if (draft.warning != null) R.string.action_save_anyway else R.string.action_save))
            }
        },
        dismissButton = {
            Row {
                if (draft.editingId != null) {
                    TextButton(onClick = { confirmDeleteReading = true }, enabled = !busy) { Text(stringResource(R.string.action_delete)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

@Composable
internal fun MileageWarning(check: MileageCheck) {
    val text = when (check) {
        is MileageCheck.LowerThanEarlier ->
            stringResource(R.string.odometer_warning_lower, distanceText(check.earlier.odometerM), dateText(check.earlier.date))
        is MileageCheck.HigherThanLater ->
            stringResource(R.string.odometer_warning_higher, distanceText(check.later.odometerM), dateText(check.later.date))
        MileageCheck.Ok -> return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun vehicleCardText(summary: VehicleSummary): String {
    val v = summary.vehicle
    val locale = currentLocale()
    val units = LocalUnitSystem.current
    val resources = LocalResources.current
    fun str(id: Int) = resources.getString(id)
    return ShareText.card(
        title = listOfNotNull(v.nickname, v.displayName?.takeIf { it != v.nickname }).joinToString(" · "),
        fields = listOf(
            str(R.string.share_vehicle_plate) to v.registrationNumber,
            str(R.string.share_vehicle_vin) to v.vin,
            str(R.string.share_vehicle_registered) to v.registrationDate?.let { formatDate(it, locale) },
            str(R.string.share_vehicle_fuel) to v.fuelType?.let { str(it.label) },
            str(R.string.share_vehicle_engine) to v.engineCapacityCc?.let {
                resources.getString(R.string.share_engine_cc, formatNumber(it.toLong(), locale))
            },
            str(R.string.share_vehicle_power) to v.powerHp?.let {
                resources.getString(R.string.share_power_hp, formatNumber(it.toLong(), locale))
            },
            str(R.string.share_vehicle_transmission) to v.transmission?.let { str(it.label) },
            str(R.string.share_vehicle_colour) to v.color,
            str(R.string.share_vehicle_odometer) to summary.currentOdometerM?.let {
                formatDistance(it, locale, units, resources)
            },
        ),
    )
}
