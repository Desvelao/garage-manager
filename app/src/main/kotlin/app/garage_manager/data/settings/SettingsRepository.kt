package app.garage_manager.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import app.garage_manager.core.maintenance.DueThresholds
import app.garage_manager.core.settings.ThemeMode
import app.garage_manager.core.settings.UnitSystem
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** App preferences, stored on the device with DataStore. */
@Singleton
class SettingsRepository @Inject constructor(private val dataStore: DataStore<Preferences>) {

    val themeMode: Flow<ThemeMode> =
        dataStore.data.map { ThemeMode.fromStorage(it[THEME_MODE]) }.distinctUntilChanged()

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[THEME_MODE] = mode.name }
    }

    /**
     * Metric or US units for typing and showing distances and volumes. Until the user picks, it is metric.
     */
    val unitSystem: Flow<UnitSystem> =
        dataStore.data.map { UnitSystem.fromStorage(it[UNIT_SYSTEM]) }.distinctUntilChanged()

    suspend fun setUnitSystem(units: UnitSystem) {
        dataStore.edit { it[UNIT_SYSTEM] = units.name }
    }

    /** How close a limit must be to count as "due soon" (and to be notified). */
    val thresholds: Flow<DueThresholds> = dataStore.data.map {
        DueThresholds(
            soonDays = (it[SOON_DAYS] ?: DueThresholds.DEFAULT_SOON_DAYS).coerceIn(SOON_DAYS_RANGE),
            soonM = (it[SOON_M] ?: DueThresholds.DEFAULT_SOON_M).coerceIn(SOON_M_RANGE),
        )
    }.distinctUntilChanged()

    suspend fun setThresholds(thresholds: DueThresholds) {
        dataStore.edit {
            it[SOON_DAYS] = thresholds.soonDays.coerceIn(SOON_DAYS_RANGE)
            it[SOON_M] = thresholds.soonM.coerceIn(SOON_M_RANGE)
        }
    }

    /** Whether the app posts notifications for what is due. On by default; Android may still need the permission. */
    val notificationsEnabled: Flow<Boolean> = dataStore.data.map { it[NOTIFICATIONS] ?: true }.distinctUntilChanged()

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[NOTIFICATIONS] = enabled }
    }

    /**
     * The per-app language tag (null: follow the system), kept for work that runs without an activity: on Android 12
     * and older AppCompat only applies the language to activities, so notifications need it from here.
     */
    suspend fun languageTag(): String? = dataStore.data.first()[LANGUAGE]?.takeIf { it.isNotEmpty() }

    suspend fun setLanguageTag(tag: String?) {
        dataStore.edit { it[LANGUAGE] = tag.orEmpty() }
    }

    /** Keys of the deadlines already notified (see NotificationPlanner). */
    suspend fun notifiedKeys(): Set<String> = dataStore.data.first()[NOTIFIED].orEmpty()

    suspend fun setNotifiedKeys(keys: Set<String>) {
        dataStore.edit { it[NOTIFIED] = keys }
    }

    companion object {
        val SOON_DAYS_RANGE = 1L..365L
        /** In metres: 50 km to 50,000 km. */
        val SOON_M_RANGE = 50_000L..50_000_000L
        private val THEME_MODE = stringPreferencesKey("theme_mode")
        private val SOON_DAYS = longPreferencesKey("due_soon_days")
        private val SOON_M = longPreferencesKey("due_soon_m")
        private val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        private val NOTIFIED = stringSetPreferencesKey("notified_deadlines")
        private val LANGUAGE = stringPreferencesKey("language_tag")
        private val UNIT_SYSTEM = stringPreferencesKey("unit_system")
    }
}
