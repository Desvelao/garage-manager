package app.garage_manager.ui.papers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.garage_manager.R
import app.garage_manager.core.model.Document
import app.garage_manager.core.model.DocumentFile
import app.garage_manager.core.repository.DocumentRepository
import app.garage_manager.labels.label
import app.garage_manager.ui.components.ConfirmDeleteDialog
import app.garage_manager.ui.components.Panel
import app.garage_manager.ui.components.ScreenHeader
import app.garage_manager.ui.format.dateText
import app.garage_manager.ui.garage.VEHICLE_ID_ARG
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The document on its detail screen. */
sealed interface DocumentDetailState {
    data object Loading : DocumentDetailState
    /** Never existed or deleted (here or elsewhere): the screen closes. */
    data object Missing : DocumentDetailState
    data class Loaded(val document: Document) : DocumentDetailState
}

@HiltViewModel
class DocumentDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    documents: DocumentRepository,
    private val remover: DocumentRemover,
) : ViewModel() {
    val vehicleId: String = checkNotNull(savedState[VEHICLE_ID_ARG])
    val id: String = checkNotNull(savedState[DOCUMENT_ID_ARG])

    val state: StateFlow<DocumentDetailState> = documents.observeForVehicle(vehicleId)
        .map { list -> list.firstOrNull { it.id == id }?.let { DocumentDetailState.Loaded(it) } ?: DocumentDetailState.Missing }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DocumentDetailState.Loading)

    fun delete(document: Document) {
        viewModelScope.launch { remover.delete(document) }
    }
}

/**
 * A read-only view of one document: its files (tap to preview, share each) and its details, with Edit and Delete in the
 * header. Closes when the document is gone.
 */
@Composable
fun DocumentDetailScreen(
    onClose: () -> Unit,
    onEdit: (vehicleId: String, documentId: String) -> Unit,
    onPreview: (vehicleId: String, documentId: String, fileIndex: Int) -> Unit,
    viewModel: DocumentDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state) { if (state == DocumentDetailState.Missing) onClose() }
    val document = (state as? DocumentDetailState.Loaded)?.document
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = document?.name.orEmpty(),
            navigationIcon = {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
            },
            actions = {
                if (document != null) {
                    IconButton(onClick = { onEdit(viewModel.vehicleId, viewModel.id) }) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_edit))
                    }
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                    }
                }
            },
        )
        if (document == null) return@Column
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            document.files.forEachIndexed { position, file ->
                FileCard(
                    file,
                    onOpen = { onPreview(viewModel.vehicleId, viewModel.id, position) },
                    onShare = { scope.launch { shareDocument(context, file.fileName, file.fileType, document.name, position) } },
                )
            }
            Panel {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Field(stringResource(R.string.field_category), stringResource(document.category.label))
                    Field(stringResource(R.string.field_issue_date), document.issueDate?.let { dateText(it) })
                    Field(stringResource(R.string.field_expiry_date), document.expiryDate?.let { dateText(it) })
                    Field(stringResource(R.string.field_issuer), document.issuer)
                    Field(stringResource(R.string.field_tags), document.tags.takeIf { it.isNotEmpty() }?.joinToString(", "))
                    Field(stringResource(R.string.field_notes), document.notes)
                }
            }
        }
    }
    if (confirmDelete && document != null) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.document_delete_title),
            body = stringResource(R.string.document_delete_body),
            onConfirm = { confirmDelete = false; viewModel.delete(document) },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun Field(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

/** One attached file: thumbnail, type and size; previews on tap, with a share button. */
@Composable
private fun FileCard(file: DocumentFile, onOpen: () -> Unit, onShare: () -> Unit) {
    Panel(onClick = onOpen) {
        Row(Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            DocumentThumbnail(file.fileName, file.fileType, 64.dp)
            Column(Modifier.weight(1f)) {
                Text(file.fileType.extension.uppercase(), style = MaterialTheme.typography.titleSmall)
                Text(fileSizeText(file.sizeBytes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onShare, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Share, contentDescription = stringResource(R.string.document_share_file))
            }
        }
    }
}
