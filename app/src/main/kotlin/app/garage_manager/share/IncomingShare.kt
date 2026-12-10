package app.garage_manager.share

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import app.garage_manager.core.share.IncomingShareRules
import app.garage_manager.core.share.IncomingShareRules.Kind

/** Something another app shared into this one. Nothing is stored until the user saves in an editor. */
sealed interface IncomingShare {
    data class Files(val uris: List<Uri>) : IncomingShare
    data class Text(val text: String) : IncomingShare
    data class Backup(val uri: Uri) : IncomingShare
}

object IncomingShareParser {
    /** Reads a share from [intent]; null when it is not one, is empty, or carries anything but content:// URIs. */
    fun parse(intent: Intent?): IncomingShare? {
        intent ?: return null
        val kind = IncomingShareRules.classify(intent.action, intent.type) ?: return null
        return when (kind) {
            Kind.TEXT -> {
                val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                IncomingShareRules.splitText(text)?.let { IncomingShare.Text(text.orEmpty().trim().take(IncomingShareRules.MAX_TEXT)) }
            }
            Kind.FILES -> {
                val uris = if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
                    IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                } else {
                    listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
                }
                uris.filter { IncomingShareRules.isAcceptedUriScheme(it.scheme) }
                    .take(IncomingShareRules.MAX_FILES)
                    .takeIf { it.isNotEmpty() }
                    ?.let { IncomingShare.Files(it) }
            }
            Kind.BACKUP -> {
                val uri = if (intent.action == Intent.ACTION_VIEW) {
                    intent.data
                } else {
                    IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                }
                uri?.takeIf { IncomingShareRules.isAcceptedUriScheme(it.scheme) }?.let { IncomingShare.Backup(it) }
            }
        }
    }
}
