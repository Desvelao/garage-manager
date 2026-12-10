package app.garage_manager.ui.papers

import app.garage_manager.core.model.Document
import app.garage_manager.core.repository.DocumentRepository
import app.garage_manager.data.files.DocumentStore
import java.time.Clock
import javax.inject.Inject

/** Deletes a document: the record, then its files from storage. Shared by the row menu and the detail screen. */
class DocumentRemover @Inject constructor(
    private val documents: DocumentRepository,
    private val store: DocumentStore,
    private val clock: Clock,
) {
    suspend fun delete(document: Document) {
        documents.delete(document.id, clock.instant())
        document.files.forEach { store.deleteInBackground(it.fileName) }
    }
}
