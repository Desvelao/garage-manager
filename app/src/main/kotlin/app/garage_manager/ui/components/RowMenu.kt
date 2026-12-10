package app.garage_manager.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.garage_manager.R

/** What a row's Delete asks before it deletes: the dialog's title and body, and what to do on confirm. */
class RowDelete(@StringRes val title: Int, @StringRes val body: Int, val onConfirm: () -> Unit)

/** The 3-dot menu of a list row: Edit, Share, Copy and Delete (after a confirmation). */
@Composable
fun RowMenuButton(
    onEdit: () -> Unit,
    shareSubject: String,
    shareText: String,
    delete: RowDelete,
    /** For rows that are files: one "Share file" item replaces the text Share and Copy items. */
    onShareFile: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.action_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_edit)) },
                onClick = { open = false; onEdit() },
            )
            if (onShareFile != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.document_share_file)) },
                    onClick = { open = false; onShareFile() },
                )
            } else {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_share)) },
                    onClick = { open = false; shareText(context, shareText, shareSubject) },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_copy)) },
                    onClick = { open = false; copyText(context, shareSubject, shareText) },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
                onClick = { open = false; confirmDelete = true },
            )
        }
    }
    if (confirmDelete) {
        ConfirmDeleteDialog(
            title = stringResource(delete.title),
            body = stringResource(delete.body),
            onConfirm = { confirmDelete = false; delete.onConfirm() },
            onDismiss = { confirmDelete = false },
        )
    }
}
