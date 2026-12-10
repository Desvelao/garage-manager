package app.garage_manager.share

import android.net.Uri
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.share.IncomingShareRules
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Hands content shared into the app from the activity to the screens. [incoming] waits for the user to choose a vehicle
 * and an action; once chosen, the content is "claimed" for the one editor that takes it and consumed there exactly once,
 * so it can never leak into an unrelated screen. Held in memory only: if Android ends the app first, the share is dropped.
 */
@Singleton
class IncomingShareHolder @Inject constructor() {
    private val _incoming = MutableStateFlow<IncomingShare?>(null)
    val incoming: StateFlow<IncomingShare?> = _incoming.asStateFlow()

    private var files: Pair<List<Uri>, DocumentCategory?>? = null
    private var text: IncomingShareRules.TextParts? = null
    private val _backup = MutableStateFlow<Uri?>(null)
    val backup: StateFlow<Uri?> = _backup.asStateFlow()

    fun offer(share: IncomingShare) {
        clearClaims()
        _incoming.value = share
    }

    /** The user cancelled the dialog. */
    fun dismiss() {
        _incoming.value = null
    }

    fun claimFiles(uris: List<Uri>, category: DocumentCategory?) {
        clearClaims()
        files = uris to category
        _incoming.value = null
    }

    fun claimText(parts: IncomingShareRules.TextParts) {
        clearClaims()
        text = parts
        _incoming.value = null
    }

    fun claimBackup(uri: Uri) {
        clearClaims()
        _backup.value = uri
        _incoming.value = null
    }

    /** Taken once by the new-document editor. */
    fun takeFiles(): Pair<List<Uri>, DocumentCategory?>? = files.also { files = null }

    /** Taken once by the new-expense or new-reminder editor. */
    fun takeText(): IncomingShareRules.TextParts? = text.also { text = null }

    /** Taken once by Settings, which opens its import dialog. */
    fun takeBackup(): Uri? = _backup.value.also { _backup.value = null }

    private fun clearClaims() {
        files = null
        text = null
        _backup.value = null
    }
}
