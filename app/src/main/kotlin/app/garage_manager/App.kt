package app.garage_manager

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import app.garage_manager.data.repository.GarageDataSource
import app.garage_manager.data.settings.SettingsRepository
import app.garage_manager.notify.Notifications
import app.garage_manager.notify.ReminderWorker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

@HiltAndroidApp
class App : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var garageData: GarageDataSource

    @Inject lateinit var settings: SettingsRepository

    /** Lives as long as the process. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        Notifications.createChannel(this)
        // Again in the app's own language, which may differ from the system's (Android 12 and older).
        appScope.launch { Notifications.createChannel(Notifications.localized(this@App, settings.languageTag())) }
        ReminderWorker.schedule(this)
        ReminderWorker.runNow(this)
        // Check again whenever the data changes (a record saved or deleted, a backup imported), once edits settle.
        // The first value is the data as it is now, already covered by the check above.
        garageData.observe()
            .drop(1)
            .debounce(DATA_CHANGE_DEBOUNCE_MS)
            .onEach { ReminderWorker.runNow(this) }
            .launchIn(appScope)
    }

    private companion object {
        const val DATA_CHANGE_DEBOUNCE_MS = 2_000L
    }
}
