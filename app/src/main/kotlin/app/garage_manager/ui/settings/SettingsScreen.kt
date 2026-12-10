package app.garage_manager.ui.settings

import androidx.compose.runtime.LaunchedEffect
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.garage_manager.BuildConfig
import app.garage_manager.R
import app.garage_manager.core.settings.AppLanguage

/** Settings, laid out as docs/APP_STANDARDS.md describes. Every change applies at once. */
@Composable
fun SettingsScreen(modifier: Modifier = Modifier, viewModel: SettingsViewModel = hiltViewModel()) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val unitSystem by viewModel.unitSystem.collectAsStateWithLifecycle()
    // Read once per composition: changing the language recreates the activity, which reads it again.
    var language by remember { mutableStateOf(AppLocales.current()) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    // A backup shared into the app (or opened with it) goes straight to the import dialog.
    val sharedBackup by viewModel.sharedBackup.collectAsStateWithLifecycle()
    LaunchedEffect(sharedBackup) {
        if (sharedBackup != null) viewModel.takeSharedBackup()?.let(viewModel::openBackup)
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Text(
            stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )

        SettingsSection(R.string.settings_section_language) {
            Column(Modifier.selectableGroup()) {
                AppLanguage.entries.forEachIndexed { index, option ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    RadioRow(
                        title = stringResource(option.label),
                        selected = option == language,
                        onClick = {
                            language = option
                            viewModel.setLanguage(option)
                        },
                    )
                }
            }
        }

        SettingsSection(R.string.settings_section_theme) {
            ThemeModeSelector(themeMode, viewModel::setThemeMode, Modifier.padding(12.dp))
        }

        SettingsSection(R.string.settings_section_units) {
            UnitSystemSelector(unitSystem, viewModel::setUnitSystem, Modifier.padding(12.dp))
        }

        RemindersSection(viewModel)

        BackupSection(viewModel)

        TextButton(onClick = { showAbout = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(
                stringResource(R.string.settings_version, stringResource(R.string.app_name), BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showAbout) AboutDialog(onDismiss = { showAbout = false })
}

/** A small uppercase label and, below it, a bordered panel holding the section's rows. */
@Composable
internal fun SettingsSection(@StringRes label: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(label).uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() },
        )
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) { content() }
    }
}

/** A whole-row radio option, at least 64dp tall. */
@Composable
private fun RadioRow(title: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        RadioButton(selected = selected, onClick = null)
    }
}

private val AppLanguage.label: Int
    get() = when (this) {
        AppLanguage.SYSTEM -> R.string.language_system
        AppLanguage.ENGLISH -> R.string.language_en
        AppLanguage.SPANISH -> R.string.language_es
    }
