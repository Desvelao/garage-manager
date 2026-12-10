package app.garage_manager.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import app.garage_manager.ui.format.currentLocale
import app.garage_manager.ui.theme.NumberStyles
import app.garage_manager.ui.format.LocalUnitSystem
import app.garage_manager.ui.format.distanceText
import app.garage_manager.ui.format.distanceUnitLabel
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.garage_manager.R
import app.garage_manager.core.common.FieldError
import app.garage_manager.ui.format.dateText
import app.garage_manager.ui.theme.JetBrainsMono
import java.time.LocalDate

/** A screen's top row: optional navigation button, title, actions. */
@Composable
fun ScreenHeader(
    title: String,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (navigationIcon != null) navigationIcon() else Spacer(Modifier.width(12.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { heading() },
        )
        actions()
    }
}

/** Small uppercase caption above a group ("ODOMETER", "MILEAGE HISTORY"). */
@Composable
fun SectionLabel(@StringRes text: Int, modifier: Modifier = Modifier) {
    Text(
        stringResource(text).uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(top = 8.dp).semantics { heading() },
    )
}

/** Bordered card surface used for panels and list items. */
@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val shape = MaterialTheme.shapes.large
    val color = MaterialTheme.colorScheme.surfaceContainer
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    if (onClick != null) {
        Surface(onClick = onClick, shape = shape, color = color, border = border, modifier = modifier.fillMaxWidth()) {
            content()
        }
    } else {
        Surface(shape = shape, color = color, border = border, modifier = modifier.fillMaxWidth()) { content() }
    }
}

/** Number plate badge: dark on light in the dark theme and the reverse in light, like a real plate. */
@Composable
fun PlateBadge(plate: String, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        modifier = modifier,
    ) {
        Text(
            plate,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun errorText(error: FieldError): String = stringResource(
    when (error) {
        FieldError.REQUIRED -> R.string.error_required
        FieldError.INVALID_NUMBER -> R.string.error_invalid_number
        FieldError.INVALID_DECIMAL -> R.string.error_invalid_decimal
        FieldError.INVALID_AMOUNT -> R.string.error_invalid_amount
        FieldError.MUST_BE_POSITIVE -> R.string.error_must_be_positive
        FieldError.DATE_IN_FUTURE -> R.string.error_date_in_future
        FieldError.PRICE_OR_TOTAL_REQUIRED -> R.string.error_price_or_total
        FieldError.INTERVAL_REQUIRED -> R.string.error_interval_required
        FieldError.ALREADY_SCHEDULED -> R.string.error_already_scheduled
        FieldError.END_BEFORE_START -> R.string.error_end_before_start
        FieldError.DUE_REQUIRED -> R.string.error_due_required
        FieldError.FILE_REQUIRED -> R.string.error_file_required
        FieldError.KM_TOO_LARGE -> R.string.error_km_too_large
        FieldError.NEXT_DUE_BEFORE_SERVICE -> R.string.error_next_due_before_service
        FieldError.OUT_OF_RANGE -> R.string.error_out_of_range
    },
)

/** A labelled text field with an optional error shown below it. */
@Composable
fun TextInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: FieldError? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    singleLine: Boolean = true,
    hint: String? = null,
) {
    // An error says what is wrong; the hint, kept below it, says what is allowed.
    val supporting = listOfNotNull(error?.let { errorText(it) }, hint).joinToString("\n").ifEmpty { null }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = supporting?.let { { Text(it) } },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        keyboardOptions = KeyboardOptions(capitalization = capitalization, keyboardType = keyboardType),
        modifier = modifier.fillMaxWidth(),
    )
}

/** One-tap choice among a few options. With [allowNone], tapping the selected chip clears it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T?) -> Unit,
    modifier: Modifier = Modifier,
    allowNone: Boolean = false,
) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            val isSelected = option == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(if (isSelected && allowNone) null else option) },
                label = { Text(label(option)) },
                // A check mark, so the selection is not shown by colour alone.
                leadingIcon = if (isSelected) {
                    { Icon(Icons.Default.Check, contentDescription = null, Modifier.size(FilterChipDefaults.IconSize)) }
                } else {
                    null
                },
            )
        }
    }
}

/** Caption for a chip group, matching a text field's label. */
@Composable
fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private const val MILLIS_PER_DAY = 86_400_000L

/** A date shown as text, picked with Material's date picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    label: String,
    value: LocalDate?,
    onValueChange: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
    allowClear: Boolean = true,
    error: FieldError? = null,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = value?.let { dateText(it) }.orEmpty(),
        onValueChange = {},
        readOnly = true,
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(errorText(it)) } },
        trailingIcon = {
            Row {
                if (allowClear && value != null) {
                    IconButton(onClick = { onValueChange(null) }) {
                        Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.date_clear))
                    }
                }
                IconButton(onClick = { picking = true }) {
                    Icon(Icons.Default.DateRange, contentDescription = stringResource(R.string.date_pick))
                }
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
    if (picking) {
        // The picker works in UTC milliseconds at midnight; LocalDate has no zone, so convert via epoch days.
        val state = rememberDatePickerState(initialSelectedDateMillis = value?.let { it.toEpochDay() * MILLIS_PER_DAY })
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onValueChange(LocalDate.ofEpochDay(Math.floorDiv(it, MILLIS_PER_DAY))) }
                    picking = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { picking = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        ) { DatePicker(state) }
    }
}

/** The odometer as digit boxes (design B) in the user's units, at least six digits, the last one highlighted. Read out as "87,412 km". */
@Composable
fun OdometerDigits(metres: Long, modifier: Modifier = Modifier) {
    val description = distanceText(metres)
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
    ) {
        val digits = LocalUnitSystem.current.metresToDisplay(metres).toString().padStart(6, '0')
        digits.forEachIndexed { index, digit -> DigitBox(digit, highlighted = index == digits.lastIndex) }
        Text(
            distanceUnitLabel().uppercase(currentLocale()),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp, bottom = 4.dp),
        )
    }
}

@Composable
private fun DigitBox(digit: Char, highlighted: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (highlighted) colors.primaryContainer else colors.surface,
        contentColor = if (highlighted) colors.onPrimaryContainer else colors.onSurface,
        border = if (highlighted) null else BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Box(Modifier.size(width = 36.dp, height = 52.dp), contentAlignment = Alignment.Center) {
            Text(digit.toString(), style = NumberStyles.digit)
        }
    }
}
