package app.garage_manager.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.garage_manager.R

/** Opens the system share sheet with plain [text]. */
fun shareText(context: Context, text: String, subject: String? = null) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        if (subject != null) putExtra(Intent.EXTRA_SUBJECT, subject)
    }
    try {
        context.startActivity(Intent.createChooser(send, null))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.share_no_app, Toast.LENGTH_SHORT).show()
    }
}

/** Opens the share sheet with one file, granting the chosen app read access to it. */
fun shareFile(context: Context, uri: Uri, mimeType: String, subject: String? = null) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        if (subject != null) putExtra(Intent.EXTRA_SUBJECT, subject)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(send, null).apply { addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) })
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.share_no_app, Toast.LENGTH_SHORT).show()
    }
}

/** Copies [text] to the clipboard. Android 13+ confirms by itself; older versions get a toast. */
fun copyText(context: Context, label: String, text: String) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, text))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, R.string.share_copied, Toast.LENGTH_SHORT).show()
    }
}

/** A share icon that opens a small Share / Copy menu for [text]. */
@Composable
fun ShareMenuButton(
    subject: String,
    text: String,
    extraItems: List<Pair<String, () -> Unit>> = emptyList(),
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                Icons.Default.Share,
                contentDescription = stringResource(R.string.action_share),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_share)) },
                onClick = { open = false; shareText(context, text, subject) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_copy)) },
                onClick = { open = false; copyText(context, subject, text) },
            )
            extraItems.forEach { (label, action) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = { open = false; action() },
                )
            }
        }
    }
}
