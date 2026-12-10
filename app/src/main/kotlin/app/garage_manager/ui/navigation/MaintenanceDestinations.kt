package app.garage_manager.ui.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.navArgument
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.model.DocumentOwnerType
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.ui.garage.VEHICLE_ID_ARG
import app.garage_manager.ui.maintenance.CATEGORY_ARG
import app.garage_manager.ui.maintenance.MaintenanceEditScreen
import app.garage_manager.ui.maintenance.RECORD_ID_ARG
import app.garage_manager.ui.maintenance.RULE_ID_ARG
import app.garage_manager.ui.maintenance.RuleEditScreen
import app.garage_manager.ui.service.ServiceScreen

/**
 * The service-record and schedule screens, registered under a tab's [prefix] ("garage" or "service") so each tab
 * keeps its own back stack.
 */
class MaintenanceRoutes(private val prefix: String) {
    val logServicePattern = "$prefix/vehicle/{$VEHICLE_ID_ARG}/add-service?$CATEGORY_ARG={$CATEGORY_ARG}"
    val editServicePattern = "$prefix/vehicle/{$VEHICLE_ID_ARG}/service/{$RECORD_ID_ARG}"
    val addRulePattern = "$prefix/vehicle/{$VEHICLE_ID_ARG}/add-schedule"
    val editRulePattern = "$prefix/vehicle/{$VEHICLE_ID_ARG}/schedule/{$RULE_ID_ARG}"

    fun logService(vehicleId: String, category: MaintenanceCategory?) =
        "$prefix/vehicle/$vehicleId/add-service" + (category?.let { "?$CATEGORY_ARG=${it.name}" } ?: "")
    fun editService(vehicleId: String, recordId: String) = "$prefix/vehicle/$vehicleId/service/$recordId"
    fun addRule(vehicleId: String) = "$prefix/vehicle/$vehicleId/add-schedule"
    fun editRule(vehicleId: String, ruleId: String) = "$prefix/vehicle/$vehicleId/schedule/$ruleId"
}

private fun stringArg(name: String) = navArgument(name) { type = NavType.StringType }

fun NavGraphBuilder.maintenanceDestinations(routes: MaintenanceRoutes, entries: EntryRoutes, navController: NavHostController) {
    val close: () -> Unit = { navController.popBackStack() }
    val attach = { vehicleId: String, recordId: String ->
        navController.navigateOnce(
            entries.documentNew(vehicleId, DocumentCategory.MAINTENANCE_INVOICE, DocumentOwnerType.MAINTENANCE to recordId),
        )
    }
    val openDocument = { vehicleId: String, documentId: String -> navController.navigateOnce(entries.documentView(vehicleId, documentId)) }
    composable(
        routes.logServicePattern,
        arguments = listOf(
            stringArg(VEHICLE_ID_ARG),
            navArgument(CATEGORY_ARG) {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
        ),
    ) { MaintenanceEditScreen(onClose = close, onAttach = attach, onOpenDocument = openDocument) }
    composable(routes.editServicePattern, arguments = listOf(stringArg(VEHICLE_ID_ARG), stringArg(RECORD_ID_ARG))) {
        MaintenanceEditScreen(onClose = close, onAttach = attach, onOpenDocument = openDocument)
    }
    composable(routes.addRulePattern, arguments = listOf(stringArg(VEHICLE_ID_ARG))) { RuleEditScreen(onClose = close) }
    composable(routes.editRulePattern, arguments = listOf(stringArg(VEHICLE_ID_ARG), stringArg(RULE_ID_ARG))) {
        RuleEditScreen(onClose = close)
    }
}

/** The Service tab: what is due, and the editors it opens. */
fun NavGraphBuilder.serviceGraph(navController: NavHostController) {
    val entries = EntryRoutes("service")
    navigation(startDestination = "service/overview", route = TopLevelDestination.SERVICE.route) {
        composable("service/overview") {
            ServiceScreen(
                onOpenDeadline = { deadline -> navController.navigateOnce(entries.openDeadline(deadline)) },
                onAddReminder = { vehicleId -> navController.navigateOnce(entries.reminderNew(vehicleId)) },
            )
        }
        entryDestinations(entries, navController)
    }
}
