package app.garage_manager.ui.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.navArgument
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.timeline.TimelineKind
import app.garage_manager.ui.detail.RecordKind
import app.garage_manager.ui.expense.ExpenseActions
import app.garage_manager.ui.papers.PapersActions
import app.garage_manager.ui.garage.GarageScreen
import app.garage_manager.ui.garage.VEHICLE_ID_ARG
import app.garage_manager.ui.garage.VehicleDetailScreen
import app.garage_manager.ui.garage.VehicleEditScreen
import app.garage_manager.ui.maintenance.ServiceActions

/** Routes inside the Garage tab. The tab's own route names this nested graph, so the tab stays selected. */
private object GarageRoutes {
    const val LIST = "garage/list"
    const val NEW = "garage/new"
    const val DETAIL = "garage/vehicle/{$VEHICLE_ID_ARG}"
    const val EDIT = "garage/vehicle/{$VEHICLE_ID_ARG}/edit"

    fun detail(id: String) = "garage/vehicle/$id"
    fun edit(id: String) = "garage/vehicle/$id/edit"
}

private val vehicleIdArgument = listOf(navArgument(VEHICLE_ID_ARG) { type = NavType.StringType })

fun NavGraphBuilder.garageGraph(navController: NavHostController) {
    val entries = EntryRoutes("garage")
    val maintenance = entries.maintenance
    navigation(startDestination = GarageRoutes.LIST, route = TopLevelDestination.GARAGE.route) {
        composable(GarageRoutes.LIST) {
            GarageScreen(
                onAddVehicle = { navController.navigateOnce(GarageRoutes.NEW) },
                onOpenVehicle = { id -> navController.navigateOnce(GarageRoutes.detail(id)) },
            )
        }
        composable(GarageRoutes.NEW) {
            VehicleEditScreen(
                onClose = { navController.popBackStack() },
                // Replace the form with the new vehicle's page, so Back returns to the list.
                onSaved = { id ->
                    navController.navigateOnce(GarageRoutes.detail(id)) {
                        popUpTo(GarageRoutes.NEW) { inclusive = true }
                    }
                },
            )
        }
        composable(GarageRoutes.DETAIL, arguments = vehicleIdArgument) {
            VehicleDetailScreen(
                onBack = { navController.popBackStack() },
                onEdit = { id -> navController.navigateOnce(GarageRoutes.edit(id)) },
                onAddFuel = { id -> navController.navigateOnce(entries.fuelNew(id)) },
                onViewFuel = { vehicleId, fuelId -> navController.navigateOnce(entries.view(vehicleId, RecordKind.FUEL, fuelId)) },
                onEditFuel = { vehicleId, fuelId -> navController.navigateOnce(entries.fuelEdit(vehicleId, fuelId)) },
                serviceNavigation = { vehicleId ->
                    ServiceActions(
                        logService = { category -> navController.navigateOnce(maintenance.logService(vehicleId, category)) },
                        viewRecord = { id -> navController.navigateOnce(entries.view(vehicleId, RecordKind.SERVICE, id)) },
                        editRecord = { id -> navController.navigateOnce(maintenance.editService(vehicleId, id)) },
                        addRule = { navController.navigateOnce(maintenance.addRule(vehicleId)) },
                        editRule = { id -> navController.navigateOnce(maintenance.editRule(vehicleId, id)) },
                    )
                },
                expenseNavigation = { vehicleId ->
                    ExpenseActions(
                        add = { navController.navigateOnce(entries.expenseNew(vehicleId)) },
                        view = { entry -> navController.navigateOnce(entries.viewCost(entry)) },
                        open = { entry -> navController.navigateOnce(entries.editCost(entry)) },
                    )
                },
                papersNavigation = { vehicleId, complete ->
                    PapersActions(
                        addPolicy = { navController.navigateOnce(entries.policyNew(vehicleId)) },
                        renewPolicy = { id -> navController.navigateOnce(entries.policyNew(vehicleId, renewFrom = id)) },
                        viewPolicy = { id -> navController.navigateOnce(entries.view(vehicleId, RecordKind.POLICY, id)) },
                        editPolicy = { id -> navController.navigateOnce(entries.policyEdit(vehicleId, id)) },
                        addInspection = { navController.navigateOnce(entries.inspectionNew(vehicleId)) },
                        viewInspection = { id -> navController.navigateOnce(entries.view(vehicleId, RecordKind.INSPECTION, id)) },
                        editInspection = { id -> navController.navigateOnce(entries.inspectionEdit(vehicleId, id)) },
                        addReminder = { navController.navigateOnce(entries.reminderNew(vehicleId)) },
                        viewReminder = { id -> navController.navigateOnce(entries.view(vehicleId, RecordKind.REMINDER, id)) },
                        editReminder = { id -> navController.navigateOnce(entries.reminderEdit(vehicleId, id)) },
                        completeReminder = complete,
                        addDocument = { navController.navigateOnce(entries.documentNew(vehicleId)) },
                        viewDocument = { id -> navController.navigateOnce(entries.documentView(vehicleId, id)) },
                        editDocument = { id -> navController.navigateOnce(entries.documentEdit(vehicleId, id)) },
                    )
                },
                onOpenEvent = { event ->
                    val route = entries.openEvent(event) ?: if (event.kind == TimelineKind.PURCHASE) GarageRoutes.edit(event.vehicleId) else null
                    route?.let { { navController.navigateOnce(it) } }
                },
                onAddPhoto = { vehicleId -> navController.navigateOnce(entries.documentNew(vehicleId, DocumentCategory.PHOTO)) },
                onOpenDocument = { vehicleId, id -> navController.navigateOnce(entries.documentView(vehicleId, id)) },
            )
        }
        composable(GarageRoutes.EDIT, arguments = vehicleIdArgument) {
            VehicleEditScreen(
                onClose = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
            )
        }
        entryDestinations(entries, navController)
    }
}
