package app.garage_manager.ui.papers

import app.garage_manager.share.IncomingShareHolder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.garage_manager.R
import app.garage_manager.core.common.FieldError
import app.garage_manager.core.model.Document
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.model.DocumentFile
import app.garage_manager.core.model.DocumentFileType
import app.garage_manager.core.model.DocumentOwnerType
import app.garage_manager.core.model.StoredFile
import app.garage_manager.core.papers.DocumentField
import app.garage_manager.core.papers.DocumentForm
import app.garage_manager.core.repository.DocumentRepository
import app.garage_manager.core.usecase.SaveDocument
import app.garage_manager.data.files.DocumentStore
import app.garage_manager.ui.components.ChoiceChips
import app.garage_manager.ui.components.ConfirmDeleteDialog
import app.garage_manager.ui.components.DateField
import app.garage_manager.ui.components.EditScaffold
import app.garage_manager.ui.components.FORM_KEY
import app.garage_manager.ui.components.FieldLabel
import app.garage_manager.ui.components.Panel
import app.garage_manager.ui.components.SavedState
import app.garage_manager.ui.components.TextInput
import app.garage_manager.ui.components.errorText
import app.garage_manager.ui.garage.VEHICLE_ID_ARG
import app.garage_manager.labels.label
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.launch

const val DOCUMENT_ID_ARG = "documentId"
const val DOCUMENT_CATEGORY_ARG = "category"
const val OWNER_TYPE_ARG = "ownerType"
const val OWNER_ID_ARG = "ownerId"

/** Why a picked file was not taken. */
enum class FileProblem { UNSUPPORTED, TOO_LARGE, FAILED }

@HiltViewModel
class DocumentEditViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val documents: DocumentRepository,
    private val store: DocumentStore,
    private val saveDocument: SaveDocument,
    private val incoming: IncomingShareHolder,
    private val clock: Clock,
) : ViewModel() {
    private val vehicleId: String = checkNotNull(savedState[VEHICLE_ID_ARG])
    private val documentId: String? = savedState[DOCUMENT_ID_ARG]
    private val owner: Pair<DocumentOwnerType, String>? = run {
        val type = savedState.get<String>(OWNER_TYPE_ARG)?.let { name -> DocumentOwnerType.entries.firstOrNull { it.name == name } }
        val id = savedState.get<String>(OWNER_ID_ARG)
        if (type != null && id != null) type to id else null
    }
    val isNew = documentId == null

    private val formState = SavedState(
        savedState,
        FORM_KEY,
        DocumentForm(category = savedState.get<String>(DOCUMENT_CATEGORY_ARG)?.let { n -> DocumentCategory.entries.firstOrNull { it.name == n } }),
    )
    var form by formState
        private set
    var errors by mutableStateOf<Map<DocumentField, FieldError>>(emptyMap())
        private set
    var existing by mutableStateOf<Document?>(null)
        private set

    /**
     * Files chosen in this screen and copied to storage, not yet saved with the document. Kept in [savedState] like the
     * form, so they are neither lost nor orphaned when Android ends the app before Save.
     */
    var pending by SavedState<ArrayList<StoredFile>>(savedState, PENDING_FILES, ArrayList())
        private set

    /** Ids of the document's saved files the user removed; they go away when the document is saved. */
    var removedIds by mutableStateOf<Set<String>>(emptySet())
        private set

    /** The document's saved files that are still attached. */
    val keptFiles: List<DocumentFile> get() = existing?.files.orEmpty().filter { it.id !in removedIds }
    private val fileCount: Int get() = keptFiles.size + pending.size
    var problem by mutableStateOf<FileProblem?>(null)
        private set
    var duplicateOf by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var loaded by mutableStateOf(isNew)
        private set
    var finished by mutableStateOf(false)
        private set
    private var saved = false

    init {
        // Restored pending files whose copy is gone (storage cleared) are dropped.
        if (pending.isNotEmpty()) {
            viewModelScope.launch { pending = ArrayList(pending.filter { store.existsAsync(it.fileName) }) }
        }
        // Files shared into the app from another app, for a new document: attached like picked ones.
        if (documentId == null) {
            incoming.takeFiles()?.let { (uris, category) ->
                if (category != null && form.category == null) form = form.copy(category = category)
                onFilesPicked(uris)
            }
        }
        if (documentId != null) {
            viewModelScope.launch {
                val document = documents.get(documentId)
                if (document == null) {
                    finished = true
                } else {
                    existing = document
                    if (!formState.restored) form = DocumentForm.from(document)
                }
                loaded = true
            }
        }
    }

    fun update(change: (DocumentForm) -> DocumentForm) {
        form = change(form)
        if (errors.isNotEmpty()) errors = form.validate(fileCount = fileCount)
    }

    fun onFilesPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        take(
            uris.map { uri ->
                {
                    val name = store.displayName(uri)
                    if (name != null && form.name.isBlank()) form = form.copy(name = name)
                    store.import(uri)
                }
            },
        )
    }

    /** Takes a saved file off the document (it is deleted from storage on Save), or a pending one straight away. */
    fun removeSaved(id: String) {
        removedIds = removedIds + id
        if (errors.isNotEmpty()) errors = form.validate(fileCount = fileCount)
    }

    fun removePending(file: StoredFile) {
        pending = ArrayList(pending - file)
        store.deleteInBackground(file.fileName)
        if (errors.isNotEmpty()) errors = form.validate(fileCount = fileCount)
    }

    /** The camera target, kept across process death while the camera app is open. */
    fun newCameraTarget(): Uri {
        val (file, uri) = store.newCameraTarget()
        savedState[CAMERA_FILE] = file.path
        return uri
    }

    fun onPhotoTaken(success: Boolean) {
        val path = savedState.get<String>(CAMERA_FILE) ?: return
        savedState[CAMERA_FILE] = null
        val file = File(path)
        if (!success) {
            file.delete()
            return
        }
        // A photo has no file name to suggest: name it after the day it was taken, editable.
        if (form.name.isBlank()) form = form.copy(name = java.time.LocalDate.now(clock).toString())
        take(listOf({ store.importCameraPhoto(file) }))
    }

    private fun take(imports: List<suspend () -> DocumentStore.ImportResult>) {
        if (busy) return
        busy = true
        problem = null
        viewModelScope.launch {
            for (import in imports) {
                when (val result = import()) {
                    is DocumentStore.ImportResult.Stored -> {
                        pending = ArrayList(pending + result.file)
                        duplicateOf = documents.findByHash(vehicleId, result.file.sha256).firstOrNull { it.id != documentId }?.name
                        if (errors.isNotEmpty()) errors = form.validate(fileCount = fileCount)
                    }
                    // The files that could not be taken are reported; the others stay attached.
                    DocumentStore.ImportResult.Unsupported -> problem = FileProblem.UNSUPPORTED
                    DocumentStore.ImportResult.TooLarge -> problem = FileProblem.TOO_LARGE
                    DocumentStore.ImportResult.Failed -> problem = FileProblem.FAILED
                }
            }
            busy = false
        }
    }

    fun save() {
        if (busy) return
        busy = true
        viewModelScope.launch {
            when (val result = saveDocument(vehicleId, form, pending.toList(), documentId, owner, removedIds)) {
                is SaveDocument.Result.Saved -> {
                    saved = true
                    result.removedFiles.forEach(store::deleteInBackground)
                    finished = true
                }
                is SaveDocument.Result.Invalid -> errors = result.errors
                SaveDocument.Result.NotFound -> finished = true
            }
            busy = false
        }
    }

    fun delete() {
        val document = existing ?: return
        viewModelScope.launch {
            documents.delete(document.id, clock.instant())
            document.files.forEach { store.deleteInBackground(it.fileName) }
            finished = true
        }
    }

    override fun onCleared() {
        // Files picked but never saved would be orphans.
        if (!saved) pending.forEach { store.deleteInBackground(it.fileName) }
    }

    private companion object {
        const val CAMERA_FILE = "cameraFile"
        const val PENDING_FILES = "pendingFiles"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentEditScreen(onClose: () -> Unit, viewModel: DocumentEditViewModel = hiltViewModel()) {
    LaunchedEffect(viewModel.finished) { if (viewModel.finished) onClose() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var fileToRemove by remember { mutableStateOf<(() -> Unit)?>(null) }
    val form = viewModel.form
    val errors = viewModel.errors
    val update = viewModel::update

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { viewModel.onFilesPicked(it) }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { viewModel.onFilesPicked(it) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { viewModel.onPhotoTaken(it) }

    EditScaffold(
        title = stringResource(if (viewModel.isNew) R.string.document_new_title else R.string.document_edit_title),
        canDelete = !viewModel.isNew,
        saveLabel = stringResource(R.string.action_save),
        saveEnabled = viewModel.loaded && !viewModel.busy,
        onClose = onClose,
        onSave = viewModel::save,
        onDelete = { confirmDelete = true },
        loaded = viewModel.loaded,
    ) {
        FieldLabel(stringResource(R.string.document_files))
        val allFiles = viewModel.keptFiles.map { it.fileName to it.fileType } + viewModel.pending.map { it.fileName to it.fileType }
        val share = { fileName: String, type: DocumentFileType ->
            val position = allFiles.indexOfFirst { it.first == fileName }.coerceAtLeast(0)
            scope.launch { shareDocument(context, fileName, type, form.name, position) }
            Unit
        }
        viewModel.keptFiles.forEach { file ->
            FileRow(file.fileName, file.fileType, file.sizeBytes, onOpen = { openDocument(context, file.fileName, file.fileType) }, onShare = { share(file.fileName, file.fileType) }) {
                fileToRemove = { viewModel.removeSaved(file.id) }
            }
        }
        viewModel.pending.forEach { file ->
            FileRow(file.fileName, file.fileType, file.sizeBytes, onOpen = { openDocument(context, file.fileName, file.fileType) }, onShare = { share(file.fileName, file.fileType) }) {
                fileToRemove = { viewModel.removePending(file) }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { pickFile.launch(SUPPORTED_MIME_TYPES) }, enabled = !viewModel.busy) {
                Text(stringResource(R.string.document_add_file))
            }
            OutlinedButton(onClick = { takePhoto.launch(viewModel.newCameraTarget()) }, enabled = !viewModel.busy) {
                Text(stringResource(R.string.document_take_photo))
            }
            OutlinedButton(
                onClick = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !viewModel.busy,
            ) { Text(stringResource(R.string.document_pick_image)) }
        }
        Text(stringResource(R.string.document_file_types), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val problemText = when (viewModel.problem) {
            FileProblem.UNSUPPORTED -> stringResource(R.string.document_unsupported)
            FileProblem.TOO_LARGE -> stringResource(R.string.document_too_large)
            FileProblem.FAILED -> stringResource(R.string.document_read_failed)
            null -> errors[DocumentField.FILE]?.let { errorText(it) }
        }
        problemText?.let { Warning(it, error = true) }
        viewModel.duplicateOf?.let { Warning(stringResource(R.string.document_duplicate, it), error = false) }

        FieldLabel(stringResource(R.string.field_category))
        ChoiceChips(DocumentCategory.entries, form.category, { stringResource(it.label) }, { c -> c?.let { update { f -> f.copy(category = c) } } })
        errors[DocumentField.CATEGORY]?.let { Text(errorText(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        TextInput(stringResource(R.string.field_document_name), form.name, { v -> update { it.copy(name = v) } }, error = errors[DocumentField.NAME])
        DateField(stringResource(R.string.field_issue_date), form.issueDate, { d -> update { it.copy(issueDate = d) } })
        DateField(
            stringResource(R.string.field_expiry_date),
            form.expiryDate,
            { d -> update { it.copy(expiryDate = d) } },
            error = errors[DocumentField.EXPIRY_DATE],
        )
        TextInput(stringResource(R.string.field_issuer), form.issuer, { v -> update { it.copy(issuer = v) } })
        TextInput(
            stringResource(R.string.field_tags),
            form.tags,
            { v -> update { it.copy(tags = v) } },
            hint = stringResource(R.string.field_tags_hint),
        )
        TextInput(stringResource(R.string.field_notes), form.notes, { v -> update { it.copy(notes = v) } }, singleLine = false)
    }

    fileToRemove?.let { remove ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.document_file_delete_title),
            body = stringResource(R.string.document_file_delete_body),
            onConfirm = {
                fileToRemove = null
                remove()
            },
            onDismiss = { fileToRemove = null },
        )
    }

    if (confirmDelete) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.document_delete_title),
            body = stringResource(R.string.document_delete_body),
            onConfirm = {
                confirmDelete = false
                viewModel.delete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** One attached file: thumbnail, type and size, opens on tap, with a remove button. */
@Composable
private fun FileRow(fileName: String, type: DocumentFileType, sizeBytes: Long, onOpen: () -> Unit, onShare: () -> Unit, onRemove: () -> Unit) {
    Panel(onClick = onOpen) {
        Row(Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            DocumentThumbnail(fileName, type, 64.dp)
            Column(Modifier.weight(1f)) {
                Text(type.extension.uppercase(), style = MaterialTheme.typography.titleSmall)
                Text(fileSizeText(sizeBytes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onShare, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Share, contentDescription = stringResource(R.string.document_share_file))
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.document_remove_file))
            }
        }
    }
}

/** What the file picker offers: the types the app stores. */
private val SUPPORTED_MIME_TYPES = arrayOf("application/pdf", "image/jpeg", "image/png", "image/heic", "image/heif")

@Composable
internal fun Warning(text: String, error: Boolean) {
    val color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.Warning, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}
