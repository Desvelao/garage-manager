package app.garage_manager.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.garage_manager.BuildConfig
import app.garage_manager.R
import app.garage_manager.ui.components.copyText

/** About: app name, version and project link. A blank APP_URL hides the link and its buttons. */
@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val appName = stringResource(R.string.app_name)
    val url = BuildConfig.APP_URL
    val hasUrl = url.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.about_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(appName, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE))
                if (hasUrl) Text(url, color = MaterialTheme.colorScheme.primary)
            }
        },
        confirmButton = {
            if (hasUrl) {
                TextButton(onClick = { openLink(context, url) }) { Text(stringResource(R.string.about_open)) }
            }
        },
        dismissButton = {
            Row {
                if (hasUrl) {
                    TextButton(onClick = {
                        copyText(context, appName, url)
                        onDismiss()
                    }) { Text(stringResource(R.string.about_copy)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

private fun openLink(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.about_no_browser, Toast.LENGTH_SHORT).show()
    }
}
