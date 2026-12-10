package app.garage_manager.ui.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.garage_manager.R
import app.garage_manager.core.common.FieldError
import app.garage_manager.core.common.Numbers
import app.garage_manager.core.maintenance.DueThresholds
import app.garage_manager.core.settings.UnitSystem
import app.garage_manager.data.backup.CsvExporter
import app.garage_manager.data.settings.SettingsRepository
import app.garage_manager.notify.Notifications
import app.garage_manager.ui.components.TextInput
import app.garage_manager.ui.format.LocalUnitSystem
import app.garage_manager.ui.format.currentLocale
import app.garage_manager.ui.format.distanceUnitLabel
import app.garage_manager.ui.format.formatNumber
import app.garage_manager.ui.format.distanceText

/** Notifications on or off (with Android's permission) and how early things count as due soon. */
@Composable
fun RemindersSection(viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val enabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val thresholds by viewModel.thresholds.collectAsStateWithLifecycle()
    var canPost by remember { mutableStateOf(Notifications.canPost(context)) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var permissionAsked by rememberSaveable { mutableStateOf(false) }
    // The user may change the permission in the system settings and come back.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { canPost = Notifications.canPost(context) } }
    val openSystemSettings = {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        runCatching { context.startActivity(intent) }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        canPost = Notifications.canPost(context)
        if (granted) viewModel.setNotificationsEnabled(true)
    }
    // Asks Android for the permission; when it will not ask again (denied twice) or notifications are off for the
    // app in the system, the system settings are the only way.
    val allow = {
        val activity = context as? android.app.Activity
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        if (needsPermission && (activity == null || !permissionAsked ||
                activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))
        ) {
            permissionAsked = true
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openSystemSettings()
        }
    }

    SettingsSection(R.string.settings_section_reminders) {
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp)
                    .toggleable(value = enabled, role = Role.Switch) { on ->
                        viewModel.setNotificationsEnabled(on)
                        if (on && !canPost) allow()
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_notifications), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.settings_notifications_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = null)
            }
            if (enabled && !canPost) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ActionRow(stringResource(R.string.settings_notifications_blocked), null) { allow() }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ActionRow(
                stringResource(R.string.settings_due_soon),
                stringResource(R.string.settings_due_soon_body, formatNumber(thresholds.soonDays, currentLocale()), distanceText(thresholds.soonM)),
            ) { editing = true }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                stringResource(R.string.settings_notifications_battery),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }

    if (editing) {
        ThresholdsDialog(
            thresholds, LocalUnitSystem.current,
            onSave = { viewModel.setThresholds(it); editing = false }, onDismiss = { editing = false },
        )
    }
}

@Composable
private fun ThresholdsDialog(current: DueThresholds, units: UnitSystem, onSave: (DueThresholds) -> Unit, onDismiss: () -> Unit) {
    // The distance is typed in km or miles and stored in km.
    val kmRange = SettingsRepository.SOON_M_RANGE.let { units.metresToDisplay(it.first)..units.metresToDisplay(it.last) }
    var days by rememberSaveable { mutableStateOf(current.soonDays.toString()) }
    var km by rememberSaveable { mutableStateOf(units.metresToDisplay(current.soonM).toString()) }
    val locale = currentLocale()
    val dayValue = Numbers.parseWholeNumber(days)?.takeIf { it in SettingsRepository.SOON_DAYS_RANGE }
    val kmValue = Numbers.parseWholeNumber(km)?.takeIf { it in kmRange }?.let(units::metresFromInput)
    // Text that is not a number, or a number outside the range the setting allows (shown as the hint).
    fun error(text: String, range: LongRange) = when {
        Numbers.parseWholeNumber(text) == null -> FieldError.INVALID_NUMBER
        Numbers.parseWholeNumber(text) !in range -> FieldError.OUT_OF_RANGE
        else -> null
    }
    val dayRange = SettingsRepository.SOON_DAYS_RANGE
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_due_soon)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput(
                    stringResource(R.string.settings_due_soon_days), days, { days = it },
                    keyboardType = KeyboardType.Number,
                    error = error(days, dayRange),
                    hint = stringResource(R.string.settings_range_hint, formatNumber(dayRange.first, locale), formatNumber(dayRange.last, locale)),
                )
                TextInput(
                    stringResource(R.string.settings_due_soon_km, distanceUnitLabel()), km, { km = it },
                    keyboardType = KeyboardType.Number,
                    error = error(km, kmRange),
                    hint = stringResource(R.string.settings_range_hint, formatNumber(kmRange.first, locale), formatNumber(kmRange.last, locale)),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(DueThresholds(checkNotNull(dayValue), checkNotNull(kmValue))) }, enabled = dayValue != null && kmValue != null) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Backup export and import, and the CSV exports. Files go wherever the user picks (Storage Access Framework). */
@Composable
fun BackupSection(viewModel: SettingsViewModel) {
    val context = LocalContext.current
    var confirmReplace by rememberSaveable { mutableStateOf(false) }
    val exportBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let(viewModel::exportBackup)
    }
    val importBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::openBackup) }
    var csvKind by rememberSaveable { mutableStateOf<CsvExporter.Kind?>(null) }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val kind = csvKind
        if (uri != null && kind != null) viewModel.exportCsv(kind, uri)
    }
    val stamp = viewModel.fileStamp()

    viewModel.message?.let { message ->
        val text = stringResource(
            when (message) {
                SettingsMessage.BACKUP_SAVED -> R.string.backup_exported
                SettingsMessage.BACKUP_SAVE_FAILED -> R.string.backup_export_failed
                SettingsMessage.BACKUP_IMPORTED -> R.string.backup_imported
                SettingsMessage.NOT_BACKUP -> R.string.backup_error_not_backup
                SettingsMessage.TOO_NEW -> R.string.backup_error_too_new
                SettingsMessage.TOO_LARGE -> R.string.backup_error_too_large
                SettingsMessage.READ_FAILED -> R.string.backup_error_failed
                SettingsMessage.CSV_SAVED -> R.string.export_csv_done
                SettingsMessage.CSV_FAILED -> R.string.export_csv_failed
            },
        )
        LaunchedEffect(message) {
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
            viewModel.messageShown()
        }
    }

    SettingsSection(R.string.settings_section_backup) {
        Column {
            val enabled = !viewModel.busy
            ActionRow(stringResource(R.string.backup_export), stringResource(R.string.backup_export_body), enabled) {
                exportBackup.launch("garage-backup-$stamp.zip")
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ActionRow(stringResource(R.string.backup_import), stringResource(R.string.backup_import_body), enabled) {
                importBackup.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed"))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ActionRow(stringResource(R.string.export_csv_costs), stringResource(R.string.export_csv_costs_body), enabled) {
                csvKind = CsvExporter.Kind.COSTS
                exportCsv.launch("costs-$stamp.csv")
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ActionRow(stringResource(R.string.export_csv_fuel), null, enabled) {
                csvKind = CsvExporter.Kind.FUEL
                exportCsv.launch("fuel-$stamp.csv")
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ActionRow(stringResource(R.string.export_csv_services), null, enabled) {
                csvKind = CsvExporter.Kind.SERVICES
                exportCsv.launch("services-$stamp.csv")
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                stringResource(if (viewModel.busy) R.string.backup_working else R.string.backup_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }

    viewModel.pendingImport?.let { loaded ->
        AlertDialog(
            onDismissRequest = viewModel::cancelImport,
            title = { Text(stringResource(R.string.backup_import_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.backup_import_summary, loaded.vehicles, loaded.records, loaded.documents))
                    Text(
                        stringResource(R.string.backup_option_line, stringResource(R.string.backup_merge), stringResource(R.string.backup_merge_body)),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        stringResource(R.string.backup_option_line, stringResource(R.string.backup_replace), stringResource(R.string.backup_replace_body)),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                Row {
                    TextButton(
                        onClick = { confirmReplace = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text(stringResource(R.string.backup_replace)) }
                    TextButton(onClick = { viewModel.importBackup(replace = false) }) { Text(stringResource(R.string.backup_merge)) }
                }
            },
            dismissButton = { TextButton(onClick = viewModel::cancelImport) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (confirmReplace) {
        AlertDialog(
            onDismissRequest = { confirmReplace = false },
            title = { Text(stringResource(R.string.backup_replace_confirm_title)) },
            text = { Text(stringResource(R.string.backup_replace_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmReplace = false
                        viewModel.importBackup(replace = true)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.backup_replace)) }
            },
            dismissButton = { TextButton(onClick = { confirmReplace = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** A link/action row: title and optional subtitle, at least 48dp tall, the whole row tappable. */
@Composable
private fun ActionRow(title: String, subtitle: String?, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
