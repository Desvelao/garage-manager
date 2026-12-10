package app.garage_manager.ui.fuel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.garage_manager.R
import app.garage_manager.core.fuel.EnergyUnit
import app.garage_manager.core.fuel.FuelField
import app.garage_manager.ui.components.ChoiceChips
import app.garage_manager.ui.components.ConfirmDeleteDialog
import app.garage_manager.ui.components.DateField
import app.garage_manager.ui.components.EditScaffold
import app.garage_manager.ui.components.FieldLabel
import app.garage_manager.ui.components.Panel
import app.garage_manager.ui.components.TextInput
import app.garage_manager.ui.format.currentLocale
import app.garage_manager.ui.format.distanceText
import app.garage_manager.ui.format.distanceUnitLabel
import app.garage_manager.ui.format.formatPricePerUnit
import app.garage_manager.ui.format.moneyText
import app.garage_manager.ui.format.priceFieldLabel
import app.garage_manager.ui.format.quantityFieldLabel
import app.garage_manager.ui.garage.MileageWarning
import app.garage_manager.labels.label
import app.garage_manager.ui.theme.NumberStyles

/**
 * Add or edit a fill-up or charge: the quantity plus the price or the total; the other is calculated. The fields follow
 * the fuel type's unit (litres or gallons, kWh, kg) and the user's unit system.
 */
@Composable
fun FuelEditScreen(onClose: () -> Unit, viewModel: FuelEditViewModel = hiltViewModel()) {
    LaunchedEffect(viewModel.finished) { if (viewModel.finished) onClose() }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val form = viewModel.form
    val errors = viewModel.errors
    val update = viewModel::update
    val locale = currentLocale()

    EditScaffold(
        title = stringResource(if (viewModel.isNew) R.string.fuel_add else R.string.fuel_edit_title),
        canDelete = !viewModel.isNew,
        saveLabel = stringResource(if (viewModel.warning != null) R.string.action_save_anyway else R.string.action_save),
        saveEnabled = viewModel.loaded && !viewModel.saving,
        onClose = onClose,
        onSave = viewModel::save,
        onDelete = { confirmDelete = true },
        loaded = viewModel.loaded,
    ) {
        viewModel.warning?.let { MileageWarning(it) }
        DateField(
            stringResource(R.string.field_date),
            form.date,
            { d -> d?.let { update { f -> f.copy(date = d) } } },
            allowClear = false,
            error = errors[FuelField.DATE],
        )
        TextInput(
            stringResource(R.string.field_odometer, distanceUnitLabel()),
            form.odometer,
            { v -> update { it.copy(odometer = v) } },
            error = errors[FuelField.ODOMETER],
            keyboardType = KeyboardType.Number,
            hint = viewModel.lastOdometerM?.let { stringResource(R.string.fuel_last_odometer, distanceText(it)) },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextInput(
                quantityFieldLabel(form.unit),
                form.quantity,
                { v -> update { it.copy(quantity = v) } },
                Modifier.weight(1f),
                error = errors[FuelField.QUANTITY],
                keyboardType = KeyboardType.Decimal,
            )
            TextInput(
                priceFieldLabel(form.unit),
                form.pricePerUnit,
                { v -> update { it.copy(pricePerUnit = v) } },
                Modifier.weight(1f),
                error = errors[FuelField.PRICE_PER_UNIT],
                keyboardType = KeyboardType.Decimal,
            )
        }
        TextInput(
            stringResource(R.string.field_total),
            form.total,
            { v -> update { it.copy(total = v) } },
            error = errors[FuelField.TOTAL],
            keyboardType = KeyboardType.Decimal,
        )

        // The calculated figure, while one of price and total is left empty.
        val charging = form.unit == EnergyUnit.KWH
        val calculated = when {
            form.total.isBlank() -> form.previewTotal()?.let { stringResource(R.string.fuel_total_calculated) to moneyText(it) }
            form.pricePerUnit.isBlank() -> form.previewPricePerUnit()?.let {
                stringResource(R.string.fuel_price_calculated) to formatPricePerUnit(it, locale, form.currency)
            }
            else -> null
        }
        calculated?.let { (label, value) ->
            Panel {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        label.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(value, style = NumberStyles.large, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .toggleable(value = form.fullTank, role = Role.Switch, onValueChange = { v -> update { it.copy(fullTank = v) } }),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(if (charging) R.string.fuel_full_charge else R.string.fuel_full_tank), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(checked = form.fullTank, onCheckedChange = null)
        }
        if (!form.fullTank) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    stringResource(if (charging) R.string.fuel_partial_charge_note else R.string.fuel_partial_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(
                    value = form.missedPrevious,
                    role = Role.Checkbox,
                    onValueChange = { v -> update { it.copy(missedPrevious = v) } },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.fuel_missed_previous), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.fuel_missed_previous_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Checkbox(checked = form.missedPrevious, onCheckedChange = null)
        }

        // Only the types this vehicle can log; nothing to choose when it runs on one energy and that one is set.
        val options = viewModel.fuelTypeOptions
        if (!(options.size == 1 && form.fuelType == options.single() && !viewModel.allowNoFuelType)) {
            FieldLabel(stringResource(R.string.field_fuel_type))
            ChoiceChips(
                options,
                form.fuelType,
                { stringResource(it.label) },
                { t -> update { it.copy(fuelType = t) } },
                allowNone = viewModel.allowNoFuelType,
            )
        }
        TextInput(stringResource(R.string.field_station), form.station, { v -> update { it.copy(station = v) } })
        TextInput(
            stringResource(R.string.field_notes),
            form.notes,
            { v -> update { it.copy(notes = v) } },
            singleLine = false,
        )
    }

    if (confirmDelete) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.fuel_delete_title),
            body = stringResource(R.string.fuel_delete_body),
            onConfirm = {
                confirmDelete = false
                viewModel.delete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}
