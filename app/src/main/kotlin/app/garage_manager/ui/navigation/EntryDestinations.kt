package app.garage_manager.ui.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import app.garage_manager.core.deadline.Deadline
import app.garage_manager.core.deadline.DeadlineKind
import app.garage_manager.core.expense.CostEntry
import app.garage_manager.core.expense.CostSource
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.model.DocumentOwnerType
import app.garage_manager.core.timeline.TimelineEvent
import app.garage_manager.core.timeline.TimelineKind
import app.garage_manager.ui.detail.DETAIL_ID_ARG
import app.garage_manager.ui.detail.DETAIL_KIND_ARG
import app.garage_manager.ui.detail.RecordDetailScreen
import app.garage_manager.ui.detail.RecordKind
import app.garage_manager.ui.expense.EXPENSE_ID_ARG
import app.garage_manager.ui.expense.ExpenseEditScreen
import app.garage_manager.ui.fuel.FUEL_ID_ARG
import app.garage_manager.ui.fuel.FuelEditScreen
import app.garage_manager.ui.garage.VEHICLE_ID_ARG
import app.garage_manager.ui.papers.DOCUMENT_CATEGORY_ARG
import app.garage_manager.ui.papers.DOCUMENT_ID_ARG
import app.garage_manager.ui.papers.DocumentDetailScreen
import app.garage_manager.ui.papers.DocumentEditScreen
import app.garage_manager.ui.papers.DocumentPreviewScreen
import app.garage_manager.ui.papers.FILE_INDEX_ARG
import app.garage_manager.ui.papers.INSPECTION_ID_ARG
import app.garage_manager.ui.papers.InspectionEditScreen
import app.garage_manager.ui.papers.OWNER_ID_ARG
import app.garage_manager.ui.papers.OWNER_TYPE_ARG
import app.garage_manager.ui.papers.POLICY_ID_ARG
import app.garage_manager.ui.papers.PolicyEditScreen
import app.garage_manager.ui.papers.REMINDER_ID_ARG
import app.garage_manager.ui.papers.RENEW_FROM_ARG
import app.garage_manager.ui.papers.ReminderEditScreen

/**
 * The per-vehicle entry screens (fill-ups, expenses, services, schedules, documents, insurance, ITV, reminders),
 * registered under a tab's [prefix] so each tab that opens them keeps its own back stack.
 */
class EntryRoutes(private val prefix: String) {
    val maintenance = MaintenanceRoutes(prefix)
    private val base = "$prefix/vehicle/{$VEHICLE_ID_ARG}"

    val fuelNewPattern = "$base/add-fuel"
    val fuelEditPattern = "$base/fuel/{$FUEL_ID_ARG}"
    val expenseNewPattern = "$base/add-expense"
    val expenseEditPattern = "$base/expense/{$EXPENSE_ID_ARG}"
    val documentNewPattern =
        "$base/add-document?$DOCUMENT_CATEGORY_ARG={$DOCUMENT_CATEGORY_ARG}&$OWNER_TYPE_ARG={$OWNER_TYPE_ARG}&$OWNER_ID_ARG={$OWNER_ID_ARG}"
    val documentEditPattern = "$base/document/{$DOCUMENT_ID_ARG}"
    val documentViewPattern = "$base/document-view/{$DOCUMENT_ID_ARG}"
    val documentPreviewPattern = "$base/document-preview/{$DOCUMENT_ID_ARG}/{$FILE_INDEX_ARG}"
    val policyNewPattern = "$base/add-policy?$RENEW_FROM_ARG={$RENEW_FROM_ARG}"
    val policyEditPattern = "$base/policy/{$POLICY_ID_ARG}"
    val inspectionNewPattern = "$base/add-inspection"
    val inspectionEditPattern = "$base/inspection/{$INSPECTION_ID_ARG}"
    val reminderNewPattern = "$base/add-reminder"
    val reminderEditPattern = "$base/reminder/{$REMINDER_ID_ARG}"
    val viewPattern = "$base/view/{$DETAIL_KIND_ARG}/{$DETAIL_ID_ARG}"

    private fun v(vehicleId: String) = "$prefix/vehicle/$vehicleId"

    fun fuelNew(vehicleId: String) = "${v(vehicleId)}/add-fuel"
    fun fuelEdit(vehicleId: String, fuelId: String) = "${v(vehicleId)}/fuel/$fuelId"
    fun expenseNew(vehicleId: String) = "${v(vehicleId)}/add-expense"
    fun expenseEdit(vehicleId: String, expenseId: String) = "${v(vehicleId)}/expense/$expenseId"

    fun documentNew(vehicleId: String, category: DocumentCategory? = null, owner: Pair<DocumentOwnerType, String>? = null): String {
        val query = listOfNotNull(
            category?.let { "$DOCUMENT_CATEGORY_ARG=${it.name}" },
            owner?.let { "$OWNER_TYPE_ARG=${it.first.name}" },
            owner?.let { "$OWNER_ID_ARG=${it.second}" },
        )
        return "${v(vehicleId)}/add-document" + if (query.isEmpty()) "" else query.joinToString("&", prefix = "?")
    }

    fun documentEdit(vehicleId: String, documentId: String) = "${v(vehicleId)}/document/$documentId"

    /** The read-only detail screen of a document. */
    fun documentView(vehicleId: String, documentId: String) = "${v(vehicleId)}/document-view/$documentId"

    /** The in-app preview of one file ([fileIndex], 0-based) of a document. */
    fun documentPreview(vehicleId: String, documentId: String, fileIndex: Int) =
        "${v(vehicleId)}/document-preview/$documentId/$fileIndex"

    fun policyNew(vehicleId: String, renewFrom: String? = null) = "${v(vehicleId)}/add-policy" + (renewFrom?.let { "?$RENEW_FROM_ARG=$it" } ?: "")
    fun policyEdit(vehicleId: String, policyId: String) = "${v(vehicleId)}/policy/$policyId"
    fun inspectionNew(vehicleId: String) = "${v(vehicleId)}/add-inspection"
    fun inspectionEdit(vehicleId: String, inspectionId: String) = "${v(vehicleId)}/inspection/$inspectionId"
    fun reminderNew(vehicleId: String) = "${v(vehicleId)}/add-reminder"
    fun reminderEdit(vehicleId: String, reminderId: String) = "${v(vehicleId)}/reminder/$reminderId"

    /** The read-only detail screen of a record. */
    fun view(vehicleId: String, kind: RecordKind, id: String) = "${v(vehicleId)}/view/${kind.name}/$id"

    /** The editor of a record, by kind. */
    fun edit(vehicleId: String, kind: RecordKind, id: String): String = when (kind) {
        RecordKind.FUEL -> fuelEdit(vehicleId, id)
        RecordKind.EXPENSE -> expenseEdit(vehicleId, id)
        RecordKind.SERVICE -> maintenance.editService(vehicleId, id)
        RecordKind.POLICY -> policyEdit(vehicleId, id)
        RecordKind.INSPECTION -> inspectionEdit(vehicleId, id)
        RecordKind.REMINDER -> reminderEdit(vehicleId, id)
    }

    /** The detail screen of the record behind a cost: the expense, the fill-up, the service, the policy or the inspection. */
    fun viewCost(entry: CostEntry): String = view(entry.vehicleId, costKind(entry), entry.sourceId)

    /** The editor that owns a cost. */
    fun editCost(entry: CostEntry): String = edit(entry.vehicleId, costKind(entry), entry.sourceId)

    private fun costKind(entry: CostEntry) = when (entry.source) {
        CostSource.MANUAL -> RecordKind.EXPENSE
        CostSource.FUEL -> RecordKind.FUEL
        CostSource.MAINTENANCE -> RecordKind.SERVICE
        CostSource.INSURANCE -> RecordKind.POLICY
        CostSource.INSPECTION -> RecordKind.INSPECTION
    }

    /** What to do about a deadline: log the service, renew the policy, add the inspection, open the document or reminder. */
    fun openDeadline(deadline: Deadline): String {
        val id = deadline.vehicleId
        return when (deadline.kind) {
            DeadlineKind.MAINTENANCE -> maintenance.logService(id, deadline.maintenance?.category)
            DeadlineKind.INSURANCE -> policyNew(id, renewFrom = deadline.sourceId)
            DeadlineKind.ITV -> inspectionNew(id)
            DeadlineKind.DOCUMENT -> documentView(id, deadline.sourceId)
            DeadlineKind.REMINDER -> reminderEdit(id, deadline.sourceId)
        }
    }

    /** The editor of a timeline event's record, or null when it has none here (purchase: the vehicle's own editor). */
    fun openEvent(event: TimelineEvent): String? {
        val id = event.vehicleId
        return when (event.kind) {
            TimelineKind.FUEL -> view(id, RecordKind.FUEL, event.sourceId)
            TimelineKind.MAINTENANCE, TimelineKind.REPAIR -> view(id, RecordKind.SERVICE, event.sourceId)
            TimelineKind.EXPENSE -> view(id, RecordKind.EXPENSE, event.sourceId)
            TimelineKind.INSURANCE -> view(id, RecordKind.POLICY, event.sourceId)
            TimelineKind.ITV -> view(id, RecordKind.INSPECTION, event.sourceId)
            TimelineKind.DOCUMENT -> documentView(id, event.sourceId)
            TimelineKind.PURCHASE, TimelineKind.MILEAGE -> null
        }
    }
}

private fun stringArg(name: String) = navArgument(name) { type = NavType.StringType }

private fun optionalArg(name: String) = navArgument(name) {
    type = NavType.StringType
    nullable = true
    defaultValue = null
}

fun NavGraphBuilder.entryDestinations(routes: EntryRoutes, navController: NavHostController) {
    val close: () -> Unit = { navController.popBackStack() }
    val vehicle = stringArg(VEHICLE_ID_ARG)
    composable(routes.fuelNewPattern, arguments = listOf(vehicle)) { FuelEditScreen(onClose = close) }
    composable(routes.fuelEditPattern, arguments = listOf(vehicle, stringArg(FUEL_ID_ARG))) { FuelEditScreen(onClose = close) }
    composable(routes.expenseNewPattern, arguments = listOf(vehicle)) { ExpenseEditScreen(onClose = close) }
    composable(routes.expenseEditPattern, arguments = listOf(vehicle, stringArg(EXPENSE_ID_ARG))) { ExpenseEditScreen(onClose = close) }
    composable(
        routes.documentNewPattern,
        arguments = listOf(vehicle, optionalArg(DOCUMENT_CATEGORY_ARG), optionalArg(OWNER_TYPE_ARG), optionalArg(OWNER_ID_ARG)),
    ) { DocumentEditScreen(onClose = close) }
    composable(routes.documentEditPattern, arguments = listOf(vehicle, stringArg(DOCUMENT_ID_ARG))) { DocumentEditScreen(onClose = close) }
    composable(routes.documentViewPattern, arguments = listOf(vehicle, stringArg(DOCUMENT_ID_ARG))) {
        DocumentDetailScreen(
            onClose = close,
            onEdit = { vehicleId, id -> navController.navigateOnce(routes.documentEdit(vehicleId, id)) },
            onPreview = { vehicleId, id, index -> navController.navigateOnce(routes.documentPreview(vehicleId, id, index)) },
        )
    }
    composable(
        routes.documentPreviewPattern,
        arguments = listOf(vehicle, stringArg(DOCUMENT_ID_ARG), navArgument(FILE_INDEX_ARG) { type = NavType.IntType }),
    ) { DocumentPreviewScreen(onClose = close) }
    composable(routes.policyNewPattern, arguments = listOf(vehicle, optionalArg(RENEW_FROM_ARG))) { PolicyEditScreen(onClose = close) }
    composable(routes.policyEditPattern, arguments = listOf(vehicle, stringArg(POLICY_ID_ARG))) { PolicyEditScreen(onClose = close) }
    composable(routes.inspectionNewPattern, arguments = listOf(vehicle)) { InspectionEditScreen(onClose = close) }
    composable(routes.inspectionEditPattern, arguments = listOf(vehicle, stringArg(INSPECTION_ID_ARG))) { InspectionEditScreen(onClose = close) }
    composable(routes.reminderNewPattern, arguments = listOf(vehicle)) { ReminderEditScreen(onClose = close) }
    composable(routes.reminderEditPattern, arguments = listOf(vehicle, stringArg(REMINDER_ID_ARG))) { ReminderEditScreen(onClose = close) }
    composable(
        routes.viewPattern,
        arguments = listOf(vehicle, stringArg(DETAIL_KIND_ARG), stringArg(DETAIL_ID_ARG)),
    ) {
        RecordDetailScreen(
            onClose = close,
            onEdit = { kind, vehicleId, id -> navController.navigateOnce(routes.edit(vehicleId, kind, id)) },
        )
    }
    maintenanceDestinations(routes.maintenance, routes, navController)
}
