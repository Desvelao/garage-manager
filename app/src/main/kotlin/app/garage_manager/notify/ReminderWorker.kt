package app.garage_manager.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.garage_manager.MainActivity
import app.garage_manager.R
import app.garage_manager.core.deadline.Deadline
import app.garage_manager.core.deadline.DeadlineKind
import app.garage_manager.core.deadline.NotificationPlanner
import app.garage_manager.core.maintenance.DueStatus
import app.garage_manager.core.maintenance.MaintenanceSchedule
import app.garage_manager.core.model.VehicleStatus
import app.garage_manager.core.settings.UnitSystem
import app.garage_manager.data.repository.GarageDataSource
import app.garage_manager.data.settings.SettingsRepository
import app.garage_manager.labels.label
import app.garage_manager.ui.format.formatDistance
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Clock
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Checks what is due and posts a notification for each deadline that has just become due soon or overdue. Runs once a
 * day (when Android allows), when the app starts, and shortly after the data changes (see App); it never needs the
 * network.
 */
@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val data: GarageDataSource,
    private val settings: SettingsRepository,
    private val clock: Clock,
) : CoroutineWorker(context, params) {

    // The daily and the immediate checks are separate works and may start together: one at a time, so both never read
    // the notified keys before the other has written them (which would post the same alert twice).
    override suspend fun doWork(): Result = RUNNING.withLock { check() }

    private suspend fun check(): Result {
        val garage = data.observe().first()
        val active = garage.forVehicles(
            garage.vehicles.filter { it.vehicle.status == VehicleStatus.ACTIVE }.map { it.vehicle.id }.toSet(),
        )
        val deadlines = active.deadlines(LocalDate.now(clock), settings.thresholds.first())
        val sent = settings.notifiedKeys()
        val plan = NotificationPlanner.plan(deadlines, sent)

        val posted = mutableSetOf<String>()
        if (settings.notificationsEnabled.first() && Notifications.canPost(applicationContext)) {
            val names = garage.vehicles.associate { it.vehicle.id to it.vehicle.nickname }
            val localized = Notifications.localized(applicationContext, settings.languageTag())
            val units = settings.unitSystem.first()
            plan.toNotify.forEach { (deadline, key) ->
                if (Notifications.post(localized, deadline, names[deadline.vehicleId].orEmpty(), units)) posted += key
            }
        }
        // Remember what was shown and is still pressing; forget the rest so a later deadline notifies again.
        settings.setNotifiedKeys(plan.keep.filter { it in sent || it in posted }.toSet())
        return Result.success()
    }

    companion object {
        private const val PERIODIC = "reminders-daily"
        private const val NOW = "reminders-now"
        private val RUNNING = Mutex()

        /** Daily check; kept if already scheduled. The first one waits a day: [runNow] covers the app start. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS).setInitialDelay(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** A check right away (app start, a change in the settings). */
        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<ReminderWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, request)
        }
    }
}

object Notifications {
    const val CHANNEL_DUE = "due"
    const val EXTRA_OPEN_SERVICE = "open_service"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_DUE,
            context.getString(R.string.notification_channel_due),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = context.getString(R.string.notification_channel_due_description) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /**
     * [context] in the app's own language. Android 13+ applies the per-app language to every context itself; on older
     * versions AppCompat only does it for activities, so it is applied here from AppCompat or [storedTag].
     */
    fun localized(context: Context, storedTag: String?): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return context
        val tag = AppCompatDelegate.getApplicationLocales().toLanguageTags().takeIf { it.isNotEmpty() } ?: storedTag
            ?: return context
        val config = Configuration(context.resources.configuration).apply { setLocales(LocaleList.forLanguageTags(tag)) }
        return context.createConfigurationContext(config)
    }

    /** Android 13+ needs the runtime permission; the user may also have turned notifications off for the app. */
    fun canPost(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun post(context: Context, deadline: Deadline, vehicleName: String, units: UnitSystem = UnitSystem.METRIC): Boolean {
        if (!canPost(context)) return false
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_OPEN_SERVICE, true)
        val pending = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, CHANNEL_DUE)
            .setSmallIcon(R.drawable.ic_nav_service)
            .setContentTitle(context.getString(R.string.notification_title, vehicleName, title(context, deadline)))
            .setContentText(statusText(context, deadline, units))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(deadline.key.hashCode(), notification)
            true
        } catch (e: SecurityException) {
            false
        }
    }

    /** What is due, in words: the service, "Insurance", "ITV", the document's or the reminder's name. */
    fun title(context: Context, deadline: Deadline): String = when (deadline.kind) {
        DeadlineKind.MAINTENANCE -> deadline.maintenance?.rule?.name
            ?: deadline.maintenance?.category?.let { context.getString(it.label) }.orEmpty()
        DeadlineKind.INSURANCE -> context.getString(R.string.deadline_insurance)
        DeadlineKind.ITV -> context.getString(R.string.deadline_itv)
        DeadlineKind.DOCUMENT -> deadline.document?.name.orEmpty()
        DeadlineKind.REMINDER -> deadline.reminder?.title.orEmpty()
    }

    /** How long is left, in words; distances in the user's [units]. */
    fun statusText(context: Context, deadline: Deadline, units: UnitSystem = UnitSystem.METRIC): String {
        val res = context.resources
        val km = deadline.metresLeft
        val days = deadline.daysLeft
        val locale = res.configuration.locales[0]
        return when {
            km != null && MaintenanceSchedule.distanceIsNearer(km, days) -> {
                val distance = formatDistance(abs(km), locale, units, res)
                context.getString(if (km > 0) R.string.due_km_left else R.string.due_km_over, distance)
            }
            days != null && days >= 0 -> res.getQuantityString(R.plurals.due_days_left, days.toInt(), days)
            days != null -> res.getQuantityString(R.plurals.due_days_over, abs(days).toInt(), abs(days))
            deadline.status == DueStatus.OVERDUE -> context.getString(R.string.due_overdue)
            else -> context.getString(R.string.due_soon)
        }
    }
}
