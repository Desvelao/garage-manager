package app.garage_manager.data.repository

import app.garage_manager.core.dashboard.GarageData
import app.garage_manager.core.repository.DocumentRepository
import app.garage_manager.core.repository.ExpenseRepository
import app.garage_manager.core.repository.FuelRepository
import app.garage_manager.core.repository.InsuranceRepository
import app.garage_manager.core.repository.MaintenanceRepository
import app.garage_manager.core.repository.OdometerRepository
import app.garage_manager.core.repository.ReminderRepository
import app.garage_manager.core.repository.VehicleRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Every vehicle with all its records, as one value that updates whenever any table changes. */
@Singleton
class GarageDataSource @Inject constructor(
    private val vehicles: VehicleRepository,
    private val fuel: FuelRepository,
    private val maintenance: MaintenanceRepository,
    private val expenses: ExpenseRepository,
    private val insurance: InsuranceRepository,
    private val documents: DocumentRepository,
    private val reminders: ReminderRepository,
    private val odometer: OdometerRepository,
) {
    fun observe(): Flow<GarageData> {
        val core = combine(
            vehicles.observeVehicles(),
            fuel.observeAll(),
            maintenance.observeAllRecords(),
            maintenance.observeAllRules(),
            expenses.observeAll(),
        ) { v, f, records, rules, e -> GarageData(vehicles = v, fuel = f, maintenance = records, rules = rules, expenses = e) }
        val papers = combine(
            insurance.observeAllPolicies(),
            insurance.observeAllInspections(),
            documents.observeAll(),
            reminders.observeAll(),
            odometer.observeAllReadings(),
        ) { p, i, d, r, readings -> Papers(p, i, d, r, readings) }
        return combine(core, papers) { data, p ->
            data.copy(
                policies = p.policies,
                inspections = p.inspections,
                documents = p.documents,
                reminders = p.reminders,
                readings = p.readings,
            )
        }
    }

    private data class Papers(
        val policies: List<app.garage_manager.core.model.InsurancePolicy>,
        val inspections: List<app.garage_manager.core.model.Inspection>,
        val documents: List<app.garage_manager.core.model.Document>,
        val reminders: List<app.garage_manager.core.model.Reminder>,
        val readings: List<app.garage_manager.core.model.OdometerReading>,
    )
}
