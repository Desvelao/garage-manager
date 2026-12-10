package app.garage_manager.ui.garage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.garage_manager.labels.label
import app.garage_manager.R
import app.garage_manager.core.expense.ExpenseForm
import app.garage_manager.core.model.FuelType
import app.garage_manager.core.model.Transmission
import app.garage_manager.core.model.VehicleStatus
import app.garage_manager.core.model.VehicleType
import app.garage_manager.core.vehicle.VehicleField
import app.garage_manager.ui.components.ChoiceChips
import app.garage_manager.ui.components.DateField
import app.garage_manager.ui.components.FieldLabel
import app.garage_manager.ui.components.ScreenHeader
import app.garage_manager.ui.components.SectionLabel
import app.garage_manager.ui.components.TextInput
import app.garage_manager.ui.format.distanceUnitLabel

/** Add or edit a vehicle. Only the nickname is required. */
@Composable
fun VehicleEditScreen(
    onClose: () -> Unit,
    onSaved: (String) -> Unit,
    viewModel: VehicleEditViewModel = hiltViewModel(),
) {
    val savedId = viewModel.savedId
    LaunchedEffect(savedId) { savedId?.let(onSaved) }
    val form = viewModel.form
    val errors = viewModel.errors
    val update = viewModel::update

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenHeader(
            title = stringResource(if (viewModel.isNew) R.string.vehicle_new_title else R.string.vehicle_edit_title),
            navigationIcon = {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                }
            },
            actions = {
                Button(
                    onClick = viewModel::save,
                    enabled = viewModel.loaded && !viewModel.saving,
                    modifier = Modifier.padding(end = 12.dp),
                ) { Text(stringResource(R.string.action_save)) }
            },
        )
        if (!viewModel.loaded) return@Column

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionLabel(R.string.vehicle_section_basics)
            TextInput(
                stringResource(R.string.field_nickname),
                form.nickname,
                { v -> update { it.copy(nickname = v) } },
                error = errors[VehicleField.NICKNAME],
            )
            FieldLabel(stringResource(R.string.field_type))
            ChoiceChips(
                VehicleType.entries,
                form.type,
                { stringResource(it.label) },
                { t -> t?.let { update { f -> f.copy(type = t) } } },
            )
            TextInput(stringResource(R.string.field_manufacturer), form.manufacturer, { v -> update { it.copy(manufacturer = v) } })
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(
                    stringResource(R.string.field_model),
                    form.model,
                    { v -> update { it.copy(model = v) } },
                    Modifier.weight(1f),
                )
                TextInput(
                    stringResource(R.string.field_trim),
                    form.trim,
                    { v -> update { it.copy(trim = v) } },
                    Modifier.weight(1f),
                )
            }
            if (viewModel.isNew) {
                TextInput(
                    stringResource(R.string.field_initial_odometer, distanceUnitLabel()),
                    form.initialOdometer,
                    { v -> update { it.copy(initialOdometer = v) } },
                    error = errors[VehicleField.INITIAL_ODOMETER],
                    keyboardType = KeyboardType.Number,
                )
            }

            SectionLabel(R.string.vehicle_section_identification)
            TextInput(
                stringResource(R.string.field_registration_number),
                form.registrationNumber,
                { v -> update { it.copy(registrationNumber = v) } },
                capitalization = KeyboardCapitalization.Characters,
            )
            TextInput(
                stringResource(R.string.field_vin),
                form.vin,
                { v -> update { it.copy(vin = v) } },
                capitalization = KeyboardCapitalization.Characters,
            )
            DateField(
                stringResource(R.string.field_registration_date),
                form.registrationDate,
                { d -> update { it.copy(registrationDate = d) } },
            )

            SectionLabel(R.string.vehicle_section_purchase)
            DateField(
                stringResource(R.string.field_purchase_date),
                form.purchaseDate,
                { d -> update { it.copy(purchaseDate = d) } },
            )
            TextInput(
                stringResource(R.string.field_purchase_price),
                form.purchasePrice,
                { v -> update { it.copy(purchasePrice = v) } },
                error = errors[VehicleField.PURCHASE_PRICE],
                keyboardType = KeyboardType.Decimal,
            )
            FieldLabel(stringResource(R.string.field_currency))
            ChoiceChips(ExpenseForm.CURRENCIES, form.currency, { it }, { c -> c?.let { update { f -> f.copy(currency = c) } } })

            SectionLabel(R.string.vehicle_section_technical)
            FieldLabel(stringResource(R.string.field_fuel_type))
            ChoiceChips(
                FuelType.entries,
                form.fuelType,
                { stringResource(it.label) },
                { t -> update { it.copy(fuelType = t) } },
                allowNone = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(
                    stringResource(R.string.field_engine_capacity),
                    form.engineCapacityCc,
                    { v -> update { it.copy(engineCapacityCc = v) } },
                    Modifier.weight(1f),
                    error = errors[VehicleField.ENGINE_CAPACITY],
                    keyboardType = KeyboardType.Number,
                )
                TextInput(
                    stringResource(R.string.field_power),
                    form.powerHp,
                    { v -> update { it.copy(powerHp = v) } },
                    Modifier.weight(1f),
                    error = errors[VehicleField.POWER],
                    keyboardType = KeyboardType.Number,
                )
            }
            FieldLabel(stringResource(R.string.field_transmission))
            ChoiceChips(
                Transmission.entries,
                form.transmission,
                { stringResource(it.label) },
                { t -> update { it.copy(transmission = t) } },
                allowNone = true,
            )
            TextInput(stringResource(R.string.field_color), form.color, { v -> update { it.copy(color = v) } })

            SectionLabel(R.string.vehicle_section_other)
            if (!viewModel.isNew) {
                FieldLabel(stringResource(R.string.field_status))
                ChoiceChips(
                    VehicleStatus.entries,
                    form.status,
                    { stringResource(it.label) },
                    { s -> s?.let { update { f -> f.copy(status = s) } } },
                )
            }
            TextInput(
                stringResource(R.string.field_notes),
                form.notes,
                { v -> update { it.copy(notes = v) } },
                singleLine = false,
            )
        }
    }
}
