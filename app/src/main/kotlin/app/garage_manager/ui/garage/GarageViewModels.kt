package app.garage_manager.ui.garage

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.garage_manager.core.analytics.Analytics
import app.garage_manager.core.common.FieldError
import app.garage_manager.core.fuel.FuelStats
import app.garage_manager.core.fuel.FuelSummary
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.FuelRecord
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.VehicleSummary
import app.garage_manager.core.odometer.MileageCheck
import app.garage_manager.core.maintenance.MaintenanceSchedule
import app.garage_manager.core.expense.CostEntry
import app.garage_manager.core.expense.CostLedger
import app.garage_manager.core.expense.CostSource
import app.garage_manager.ui.detail.RecordDeleter
import app.garage_manager.ui.detail.RecordKind
import app.garage_manager.core.expense.ExpenseStats
import app.garage_manager.core.deadline.Deadlines
import app.garage_manager.core.model.Document
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.repository.DocumentRepository
import app.garage_manager.core.repository.ExpenseRepository
import app.garage_manager.core.repository.InsuranceRepository
import app.garage_manager.core.repository.ReminderRepository
import app.garage_manager.core.timeline.TimelineBuilder
import app.garage_manager.core.timeline.TimelineEvent
import app.garage_manager.core.usecase.CompleteReminder
import app.garage_manager.core.settings.UnitSystem
import app.garage_manager.data.backup.CsvExporter
import app.garage_manager.data.settings.SettingsRepository
import app.garage_manager.ui.components.FORM_KEY
import app.garage_manager.ui.components.SavedState
import app.garage_manager.ui.papers.DocumentRemover
import app.garage_manager.ui.papers.DocumentSearch
import app.garage_manager.ui.papers.PapersOverview
import app.garage_manager.ui.timeline.TimelineSelection
import app.garage_manager.core.repository.FuelRepository
import app.garage_manager.core.repository.MaintenanceRepository
import app.garage_manager.core.repository.OdometerRepository
import app.garage_manager.core.repository.VehicleRepository
import app.garage_manager.core.usecase.AddOdometerReading
import app.garage_manager.core.usecase.DeleteOdometerReading
import app.garage_manager.core.usecase.SaveVehicle
import app.garage_manager.core.vehicle.VehicleField
import app.garage_manager.core.vehicle.VehicleForm
import app.garage_manager.ui.expense.ExpenseOverview
import app.garage_manager.ui.maintenance.ServiceOverview
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.Serializable
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Navigation argument name shared by the routes and the view models. */
const val VEHICLE_ID_ARG = "vehicleId"

@HiltViewModel
class GarageViewModel @Inject constructor(vehicles: VehicleRepository, documents: DocumentRepository) : ViewModel() {
    /** Null while loading. */
    val vehicles: StateFlow<List<VehicleSummary>?> =
        vehicles.observeVehicles().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Each vehicle's newest photo, by vehicle id. */
    val photos: StateFlow<Map<String, Document>> = documents.observeAll()
        .map { list ->
            list.filter { it.category == DocumentCategory.PHOTO }.groupBy { it.vehicleId }.mapValues { (_, l) -> l.maxBy { it.createdAt } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
}

@HiltViewModel
class VehicleEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    vehicles: VehicleRepository,
    private val saveVehicle: SaveVehicle,
    settings: SettingsRepository,
) : ViewModel() {
    private val vehicleId: String? = savedState[VEHICLE_ID_ARG]
    val isNew = vehicleId == null

    private val formState = SavedState(savedState, FORM_KEY, VehicleForm())
    var form by formState
        private set
    var errors by mutableStateOf<Map<VehicleField, FieldError>>(emptyMap())
        private set
    var loaded by mutableStateOf(formState.restored)
        private set
    var saving by mutableStateOf(false)
        private set

    /** Set once saved: the vehicle's id. The screen then navigates away. */
    var savedId by mutableStateOf<String?>(null)
        private set

    init {
        if (!formState.restored) {
            viewModelScope.launch {
                // The starting mileage is typed in the user's units.
                val units = settings.unitSystem.first()
                if (vehicleId == null) {
                    form = form.copy(units = units)
                } else {
                    vehicles.getVehicle(vehicleId)?.let { form = VehicleForm.from(it, units) }
                }
                loaded = true
            }
        }
    }

    fun update(change: (VehicleForm) -> VehicleForm) {
        form = change(form)
        // Once errors are shown, re-check as the user types so they clear when fixed.
        if (errors.isNotEmpty()) errors = form.validate()
    }

    fun save() {
        if (saving) return
        saving = true
        viewModelScope.launch {
            when (val result = saveVehicle(form, vehicleId)) {
                is SaveVehicle.Result.Saved -> savedId = result.id
                is SaveVehicle.Result.Invalid -> errors = result.errors
                SaveVehicle.Result.NotFound -> savedId = vehicleId
            }
            saving = false
        }
    }
}

/** The add-reading dialog's state. [warning] set means the next save is the confirmed one. */
data class ReadingDraft(
    val date: LocalDate,
    /** The reading being changed; null for a new one. */
    val editingId: String? = null,
    val km: String = "",
    val notes: String = "",
    /** Not kept across process death: the value is checked again on the next save. */
    @Transient val warning: MileageCheck? = null,
    val error: FieldError? = null,
) : Serializable

/** Fill-ups (newest first) with their consumption analysis and spending. */
data class FuelOverview(
    val records: List<FuelRecord>,
    val summary: FuelSummary,
    val thisMonth: Money,
    val thisYear: Money,
)

sealed interface VehicleDetailState {
    data object Loading : VehicleDetailState
    data object Missing : VehicleDetailState
    data class Loaded(val summary: VehicleSummary) : VehicleDetailState
}

@HiltViewModel
class VehicleDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val vehicles: VehicleRepository,
    odometer: OdometerRepository,
    fuel: FuelRepository,
    maintenance: MaintenanceRepository,
    expenseRepository: ExpenseRepository,
    insurance: InsuranceRepository,
    documents: DocumentRepository,
    reminders: ReminderRepository,
    settings: SettingsRepository,
    private val documentRemover: DocumentRemover,
    private val addReading: AddOdometerReading,
    private val deleteReadingUseCase: DeleteOdometerReading,
    private val complete: CompleteReminder,
    private val csv: CsvExporter,
    private val deleter: RecordDeleter,
    private val clock: Clock,
) : ViewModel() {
    val vehicleId: String = checkNotNull(savedState[VEHICLE_ID_ARG])

    /** Writes this vehicle's CSV to the cache and hands back a URI to share; null when it could not be written. */
    fun shareCsv(kind: CsvExporter.Kind, onReady: (Uri?) -> Unit) {
        viewModelScope.launch {
            val uri = try {
                csv.writeForSharing(kind, LocalDateTime.now(clock).format(CSV_STAMP), vehicleId)
            } catch (e: Exception) {
                null
            }
            onReady(uri)
        }
    }

    /** Readings are typed and shown in these units. */
    private val unitSystem: StateFlow<UnitSystem> = settings.unitSystem.stateIn(viewModelScope, SharingStarted.Eagerly, UnitSystem.METRIC)

    /** The newest vehicle photo, shown at the top of the page. */
    val photo: StateFlow<Document?> = documents.observeForVehicle(vehicleId)
        .map { list -> list.filter { it.category == DocumentCategory.PHOTO }.maxByOrNull { it.createdAt } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Insurance, ITV, documents and reminders with their deadlines. Null while loading. */
    val papers: StateFlow<PapersOverview?> = combine(
        combine(insurance.observePolicies(vehicleId), insurance.observeInspections(vehicleId), ::Pair),
        documents.observeForVehicle(vehicleId),
        reminders.observeForVehicle(vehicleId),
        vehicles.observeVehicle(vehicleId),
        settings.thresholds,
    ) { (policies, inspections), docs, list, summary, thresholds ->
        val today = LocalDate.now(clock)
        PapersOverview(
            policies = policies,
            inspections = inspections,
            documents = docs,
            reminders = list,
            deadlines = Deadlines.forVehicle(
                vehicleId, summary?.currentOdometerM, today, thresholds,
                policies = policies, inspections = inspections, documents = docs, reminders = list,
            ),
            today = today,
            zone = clock.zone,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Everything that happened to the vehicle, newest first. Null while loading. */
    val timeline: StateFlow<List<TimelineEvent>?> = combine(
        combine(vehicles.observeVehicle(vehicleId), fuel.observeForVehicle(vehicleId), maintenance.observeRecords(vehicleId), ::Triple),
        expenseRepository.observeForVehicle(vehicleId),
        combine(insurance.observePolicies(vehicleId), insurance.observeInspections(vehicleId), ::Pair),
        documents.observeForVehicle(vehicleId),
        odometer.observeReadings(vehicleId),
    ) { (summary, fills, services), manual, (policies, inspections), docs, readings ->
        TimelineBuilder.build(
            listOfNotNull(summary?.vehicle), fills, services, manual, policies, inspections, docs, readings, clock.zone,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    var timelineSelection by SavedState(savedState, "timelineSelection", TimelineSelection())

    /** The Papers tab's document search. */
    val documentSearch = DocumentSearch(savedState)

    /** Row-menu deletes: the same as the detail screen's Delete. */
    fun deleteRecord(kind: RecordKind, id: String) {
        viewModelScope.launch { deleter.delete(kind, id) }
    }

    /** Row-menu delete of a document: the record, then its files from storage (as the editor's Delete does). */
    fun deleteDocument(document: Document) {
        viewModelScope.launch { documentRemover.delete(document) }
    }

    /** Deletes the record behind a cost row, whichever kind it is. */
    fun deleteCost(entry: CostEntry) = deleteRecord(
        when (entry.source) {
            CostSource.MANUAL -> RecordKind.EXPENSE
            CostSource.FUEL -> RecordKind.FUEL
            CostSource.MAINTENANCE -> RecordKind.SERVICE
            CostSource.INSURANCE -> RecordKind.POLICY
            CostSource.INSPECTION -> RecordKind.INSPECTION
        },
        entry.sourceId,
    )

    fun completeReminder(id: String) {
        viewModelScope.launch {
            val metres = vehicles.observeVehicle(vehicleId).first()?.currentOdometerM
            complete(id, metres)
        }
    }

    val state: StateFlow<VehicleDetailState> = vehicles.observeVehicle(vehicleId)
        .map { if (it == null) VehicleDetailState.Missing else VehicleDetailState.Loaded(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VehicleDetailState.Loading)

    val readings = odometer.observeReadings(vehicleId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Null while loading. */
    val fuel: StateFlow<FuelOverview?> = fuel.observeForVehicle(vehicleId)
        .map { records ->
            val today = LocalDate.now(clock)
            val month = YearMonth.from(today)
            FuelOverview(
                records = records,
                summary = FuelStats.summarize(records),
                thisMonth = FuelStats.spent(records, month.atDay(1), month.atEndOfMonth()),
                thisYear = FuelStats.spent(records, today.withDayOfYear(1), today.withDayOfYear(today.lengthOfYear())),
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** What is due, schedules and history. Null while loading. */
    val service: StateFlow<ServiceOverview?> = combine(
        maintenance.observeRecords(vehicleId),
        maintenance.observeRules(vehicleId),
        vehicles.observeVehicle(vehicleId),
    ) { records, rules, summary ->
        ServiceOverview(
            due = MaintenanceSchedule.dueItems(vehicleId, rules, records, LocalDate.now(clock), summary?.currentOdometerM),
            rules = rules,
            records = records,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Every cost of the vehicle (manual, fill-ups, services, insurance, ITV) with its summaries. Null while loading. */
    val expenses: StateFlow<ExpenseOverview?> = combine(
        expenseRepository.observeForVehicle(vehicleId),
        fuel.observeForVehicle(vehicleId),
        maintenance.observeRecords(vehicleId),
        odometer.observeReadings(vehicleId),
        combine(insurance.observePolicies(vehicleId), insurance.observeInspections(vehicleId), ::Pair),
    ) { manual, fills, services, readings, (policies, inspections) ->
        val entries = CostLedger.entries(manual, fills, services, policies, inspections)
        val today = LocalDate.now(clock)
        val (monthStart, monthEnd) = ExpenseStats.monthBounds(YearMonth.from(today))
        val (yearStart, yearEnd) = ExpenseStats.yearBounds(today.year)
        val distance = Analytics.trackedDistance(readings)
        val thisYear = ExpenseStats.totals(entries, yearStart, yearEnd)
        // Breakdowns use one currency, the one spent most this year (or ever); others are listed apart, never converted.
        val currency = thisYear.firstOrNull()?.currency
            ?: entries.groupBy { it.amount.currency }.maxByOrNull { (_, list) -> list.sumOf { it.amount.minorUnits } }?.key
            ?: Money.DEFAULT_CURRENCY
        ExpenseOverview(
            entries = entries,
            thisMonth = ExpenseStats.totals(entries, monthStart, monthEnd),
            thisYear = thisYear,
            byCategory = ExpenseStats.byCategory(entries, yearStart, yearEnd, currency),
            byMonth = ExpenseStats.byMonth(entries, today.year, currency).filterValues { it.minorUnits > 0 }.toList(),
            costPerKm = ExpenseStats.costPerKm(entries, distance, currency),
            distanceM = distance,
            currency = currency,
            mixedCurrencies = entries.any { it.amount.currency != currency },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    var readingDraft by SavedState<ReadingDraft?>(savedState, "readingDraft", null)
        private set

    /** True while a reading is being saved or deleted: a second tap is ignored. */
    var readingBusy by mutableStateOf(false)
        private set

    fun openAddReading() {
        readingDraft = ReadingDraft(date = LocalDate.now(clock))
    }

    /** Opens a reading typed by hand for changing or deleting. */
    fun openEditReading(reading: OdometerReading) {
        if (!reading.isEditable) return
        readingDraft = ReadingDraft(
            date = reading.date,
            editingId = reading.id,
            km = unitSystem.value.metresToDisplay(reading.odometerM).toString(),
            notes = reading.notes.orEmpty(),
        )
    }

    fun deleteReading() {
        val id = readingDraft?.editingId ?: return
        if (readingBusy) return
        readingBusy = true
        viewModelScope.launch {
            deleteReadingUseCase(vehicleId, id)
            readingDraft = null
            readingBusy = false
        }
    }

    /** Any edit clears a pending warning, so the changed value is checked again. */
    fun updateReading(change: (ReadingDraft) -> ReadingDraft) {
        readingDraft = readingDraft?.let(change)?.copy(warning = null, error = null)
    }

    fun dismissReading() {
        readingDraft = null
    }

    fun saveReading() {
        val draft = readingDraft ?: return
        if (readingBusy) return
        readingBusy = true
        viewModelScope.launch {
            val result = addReading(
                vehicleId, draft.date, draft.km, draft.notes, confirmed = draft.warning != null, existingId = draft.editingId,
                units = unitSystem.value,
            )
            readingDraft = when (result) {
                AddOdometerReading.Result.Saved, AddOdometerReading.Result.NotEditable -> null
                is AddOdometerReading.Result.NeedsConfirmation -> draft.copy(warning = result.check)
                is AddOdometerReading.Result.Invalid -> draft.copy(error = result.error)
            }
            readingBusy = false
        }
    }

    fun delete() {
        viewModelScope.launch { vehicles.delete(vehicleId, clock.instant()) }
    }
}

private val CSV_STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")
