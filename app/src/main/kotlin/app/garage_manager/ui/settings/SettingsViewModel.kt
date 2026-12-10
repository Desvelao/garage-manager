package app.garage_manager.ui.settings

import app.garage_manager.share.IncomingShareHolder
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.garage_manager.core.maintenance.DueThresholds
import app.garage_manager.core.settings.AppLanguage
import app.garage_manager.core.settings.ThemeMode
import app.garage_manager.core.settings.UnitSystem
import app.garage_manager.data.backup.BackupException
import app.garage_manager.data.backup.BackupRepository
import app.garage_manager.data.backup.CsvExporter
import app.garage_manager.data.backup.LoadedBackup
import app.garage_manager.data.settings.SettingsRepository
import app.garage_manager.notify.Notifications
import app.garage_manager.notify.ReminderWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A one-off result to show as a short message. */
enum class SettingsMessage {
    BACKUP_SAVED, BACKUP_SAVE_FAILED, BACKUP_IMPORTED, NOT_BACKUP, TOO_NEW, TOO_LARGE, READ_FAILED, CSV_SAVED, CSV_FAILED,
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val backup: BackupRepository,
    private val csv: CsvExporter,
    private val incoming: IncomingShareHolder,
    @ApplicationContext private val context: Context,
    private val clock: Clock,
) : ViewModel() {

    /** A backup shared into the app or opened with it: Settings shows its import dialog. */
    val sharedBackup = incoming.backup

    fun takeSharedBackup(): Uri? = incoming.takeBackup()

    /** Today's date for exported file names, from the injected clock. */
    fun fileStamp(): String = LocalDate.now(clock).toString()

    val themeMode: StateFlow<ThemeMode> =
        settings.themeMode.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.DEFAULT)

    val unitSystem: StateFlow<UnitSystem> =
        settings.unitSystem.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UnitSystem.METRIC)

    fun setUnitSystem(units: UnitSystem) {
        viewModelScope.launch { settings.setUnitSystem(units) }
    }

    val thresholds: StateFlow<DueThresholds> =
        settings.thresholds.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DueThresholds())

    val notificationsEnabled: StateFlow<Boolean> =
        settings.notificationsEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** True while a backup or export is being written or read. */
    var busy by mutableStateOf(false)
        private set

    /** A backup opened and checked, waiting for the user to choose Merge or Replace. */
    var pendingImport by mutableStateOf<LoadedBackup?>(null)
        private set

    var message by mutableStateOf<SettingsMessage?>(null)
        private set

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settings.setThemeMode(mode) }
    }

    /** Applies the app language (the activity is recreated) and keeps it for notifications, renaming their channel. */
    fun setLanguage(language: AppLanguage) {
        AppLocales.apply(language)
        viewModelScope.launch {
            settings.setLanguageTag(language.tag)
            Notifications.createChannel(Notifications.localized(context, language.tag))
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settings.setNotificationsEnabled(enabled)
            ReminderWorker.runNow(context)
        }
    }

    fun setThresholds(value: DueThresholds) {
        viewModelScope.launch {
            settings.setThresholds(value)
            ReminderWorker.runNow(context)
        }
    }

    fun messageShown() {
        message = null
    }

    fun exportBackup(uri: Uri) = work {
        message = try {
            context.contentResolver.openOutputStream(uri, "wt")?.use { backup.export(it) }
                ?.let { SettingsMessage.BACKUP_SAVED } ?: SettingsMessage.BACKUP_SAVE_FAILED
        } catch (e: Exception) {
            SettingsMessage.BACKUP_SAVE_FAILED
        }
    }

    /** Copies the picked file to the cache (the picker's permission may not last) and checks it. */
    fun openBackup(uri: Uri) = work {
        val file = File(context.cacheDir, IMPORT_FILE)
        try {
            val copied = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } } != null
            }
            if (!copied) {
                message = SettingsMessage.READ_FAILED
                return@work
            }
            pendingImport = backup.open(file)
        } catch (e: BackupException) {
            file.delete()
            message = when (e.reason) {
                BackupException.Reason.NOT_BACKUP -> SettingsMessage.NOT_BACKUP
                BackupException.Reason.TOO_NEW -> SettingsMessage.TOO_NEW
                BackupException.Reason.TOO_LARGE -> SettingsMessage.TOO_LARGE
            }
        } catch (e: Exception) {
            file.delete()
            message = SettingsMessage.READ_FAILED
        }
    }

    fun importBackup(replace: Boolean) {
        val loaded = pendingImport ?: return
        pendingImport = null
        work {
            message = try {
                if (replace) backup.importReplace(loaded) else backup.importMerge(loaded)
                ReminderWorker.runNow(context)
                SettingsMessage.BACKUP_IMPORTED
            } catch (e: Exception) {
                SettingsMessage.READ_FAILED
            } finally {
                loaded.archive.delete()
            }
        }
    }

    fun cancelImport() {
        pendingImport?.archive?.delete()
        pendingImport = null
    }

    fun exportCsv(kind: CsvExporter.Kind, uri: Uri) = work {
        message = try {
            context.contentResolver.openOutputStream(uri, "wt")?.use { csv.write(kind, it) }
                ?.let { SettingsMessage.CSV_SAVED } ?: SettingsMessage.CSV_FAILED
        } catch (e: Exception) {
            SettingsMessage.CSV_FAILED
        }
    }

    private fun work(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                block()
            } finally {
                busy = false
            }
        }
    }

    private companion object {
        const val IMPORT_FILE = "import-backup.zip"
    }
}
