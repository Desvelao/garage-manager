package app.garage_manager.ui.share

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import app.garage_manager.R
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.share.IncomingShareRules
import app.garage_manager.share.IncomingShare

/** Where a chosen share goes next. The navigation itself stays in [app.garage_manager.ui.navigation.GarageApp]. */
class ShareTargets(
    val onDocument: (vehicleId: String) -> Unit,
    val onPhoto: (vehicleId: String) -> Unit,
    val onExpense: (vehicleId: String) -> Unit,
    val onReminder: (vehicleId: String) -> Unit,
    val onBackup: () -> Unit,
    val onGoToGarage: () -> Unit,
)

/**
 * Asks what to do with content another app shared into this one: which vehicle (skipped with one), then which editor.
 * Nothing is saved here: the editors open prefilled and the user confirms there.
 */
@Composable
fun ShareTargetDialog(targets: ShareTargets, viewModel: ShareTargetViewModel = hiltViewModel()) {
    val share by viewModel.incoming.collectAsStateWithLifecycle()
    val vehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val current = share ?: return

    if (current is IncomingShare.Backup) {
        AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text(stringResource(R.string.share_target_backup_title)) },
            text = { Text(stringResource(R.string.share_target_backup_body)) },
            confirmButton = {
                TextButton(onClick = { viewModel.claimBackup(current.uri); targets.onBackup() }) {
                    Text(stringResource(R.string.share_target_continue))
                }
            },
            dismissButton = { TextButton(onClick = viewModel::dismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
        return
    }

    val list = vehicles ?: return
    if (list.isEmpty()) {
        AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text(stringResource(R.string.garage_empty_title)) },
            text = { Text(stringResource(R.string.share_target_no_vehicle_body)) },
            confirmButton = {
                TextButton(onClick = { viewModel.dismiss(); targets.onGoToGarage() }) { Text(stringResource(R.string.home_go_to_garage)) }
            },
            dismissButton = { TextButton(onClick = viewModel::dismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
        return
    }

    var chosen by rememberSaveable(current) { mutableStateOf<String?>(null) }
    val vehicleId = chosen ?: list.singleOrNull()?.vehicle?.id
    if (vehicleId == null) {
        Choices(
            title = stringResource(R.string.share_target_vehicle),
            choices = list.map { it.vehicle.nickname to { chosen = it.vehicle.id } },
            onDismiss = viewModel::dismiss,
        )
        return
    }

    val context = LocalContext.current
    val choices: List<Pair<String, () -> Unit>> = when (current) {
        is IncomingShare.Files -> buildList {
            add(stringResource(R.string.share_target_document) to {
                viewModel.claimFiles(current.uris, null)
                targets.onDocument(vehicleId)
            })
            val singleImage = current.uris.size == 1 && context.contentResolver.getType(current.uris.first())?.startsWith("image/") == true
            if (singleImage) {
                add(stringResource(R.string.share_target_photo) to {
                    viewModel.claimFiles(current.uris, DocumentCategory.PHOTO)
                    targets.onPhoto(vehicleId)
                })
            }
        }
        is IncomingShare.Text -> {
            val parts = IncomingShareRules.splitText(current.text)
            if (parts == null) {
                viewModel.dismiss()
                return
            }
            listOf(
                stringResource(R.string.share_target_expense) to { viewModel.claimText(parts); targets.onExpense(vehicleId) },
                stringResource(R.string.share_target_reminder) to { viewModel.claimText(parts); targets.onReminder(vehicleId) },
            )
        }
        is IncomingShare.Backup -> return
    }
    Choices(title = stringResource(R.string.share_target_what), choices = choices, onDismiss = viewModel::dismiss)
}

@Composable
private fun Choices(title: String, choices: List<Pair<String, () -> Unit>>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                choices.forEach { (label, action) ->
                    TextButton(onClick = action, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(label, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
