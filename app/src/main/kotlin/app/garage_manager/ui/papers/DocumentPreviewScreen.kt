package app.garage_manager.ui.papers

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.garage_manager.R
import app.garage_manager.core.model.Document
import app.garage_manager.core.model.DocumentFile
import app.garage_manager.core.preview.PreviewMath
import app.garage_manager.core.repository.DocumentRepository
import app.garage_manager.ui.components.ScreenHeader
import app.garage_manager.ui.garage.VEHICLE_ID_ARG
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Which file (0-based) of the document the preview shows. */
const val FILE_INDEX_ARG = "fileIndex"

/** The file on the preview screen. */
sealed interface DocumentPreviewState {
    data object Loading : DocumentPreviewState
    /** The document or that file is gone (deleted here or elsewhere): the screen closes. */
    data object Missing : DocumentPreviewState
    data class Loaded(val document: Document, val position: Int, val file: DocumentFile) : DocumentPreviewState
}

@HiltViewModel
class DocumentPreviewViewModel @Inject constructor(
    savedState: SavedStateHandle,
    documents: DocumentRepository,
) : ViewModel() {
    private val vehicleId: String = checkNotNull(savedState[VEHICLE_ID_ARG])
    private val id: String = checkNotNull(savedState[DOCUMENT_ID_ARG])
    private val index: Int = savedState.get<Int>(FILE_INDEX_ARG) ?: 0

    val state: StateFlow<DocumentPreviewState> = documents.observeForVehicle(vehicleId)
        .map { list ->
            val document = list.firstOrNull { it.id == id }
            val file = document?.files?.getOrNull(index)
            if (document != null && file != null) DocumentPreviewState.Loaded(document, index, file) else DocumentPreviewState.Missing
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DocumentPreviewState.Loading)
}

/**
 * Previews one file of a document inside the app: an image you can pinch and double-tap to zoom, or a PDF as a scrolling
 * list of pages. Share and Open with (another app) are in the header, and they are also the way out when the file
 * cannot be previewed (a protected or damaged PDF, an unreadable image).
 */
@Composable
fun DocumentPreviewScreen(
    onClose: () -> Unit,
    viewModel: DocumentPreviewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state) { if (state == DocumentPreviewState.Missing) onClose() }
    val loaded = state as? DocumentPreviewState.Loaded
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = loaded?.document?.name.orEmpty(),
            navigationIcon = {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
            },
            actions = {
                if (loaded != null) {
                    TextButton(onClick = { openDocument(context, loaded.file.fileName, loaded.file.fileType) }) {
                        Text(stringResource(R.string.document_open_with))
                    }
                    IconButton(onClick = {
                        scope.launch { shareDocument(context, loaded.file.fileName, loaded.file.fileType, loaded.document.name, loaded.position) }
                    }) {
                        Icon(Icons.Default.Share, contentDescription = stringResource(R.string.document_share_file))
                    }
                }
            },
        )
        if (loaded == null) return@Column
        val file = documentFile(context, loaded.file.fileName)
        val openWith = { openDocument(context, loaded.file.fileName, loaded.file.fileType) }
        when {
            !file.isFile -> PreviewError(stringResource(R.string.document_file_missing), onOpenWith = null)
            loaded.file.fileType.isImage -> ImagePreview(file, stringResource(R.string.document_preview_image), openWith)
            else -> PdfPreview(file, openWith)
        }
    }
}

/** A file being read for the preview. */
private sealed interface Load<out T> {
    data object Pending : Load<Nothing>
    data class Failed(val passwordProtected: Boolean = false) : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
}

@Composable
private fun PreviewError(message: String, onOpenWith: (() -> Unit)?) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (onOpenWith != null) {
            Button(onClick = onOpenWith) { Text(stringResource(R.string.document_open_with)) }
        }
    }
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

// ---- Images ----

@Composable
private fun ImagePreview(file: File, description: String, onOpenWith: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val shorterSide = with(LocalDensity.current) { minOf(maxWidth, maxHeight).roundToPx() }
        val load by produceState<Load<ImageBitmap>>(Load.Pending, file, shorterSide) {
            val bitmap = decodeThumbnail(file, PreviewMath.imageDecodeSize(shorterSide))
            value = if (bitmap != null) Load.Ready(bitmap.asImageBitmap()) else Load.Failed()
        }
        when (val current = load) {
            Load.Pending -> Loading()
            is Load.Failed -> PreviewError(stringResource(R.string.document_preview_error), onOpenWith)
            is Load.Ready -> ZoomableImage(current.value, description)
        }
    }
}

/** An image fitted to the screen: pinch to zoom, drag to pan when zoomed, double-tap to zoom in and back out. */
@Composable
private fun ZoomableImage(image: ImageBitmap, description: String) {
    var scale by remember { mutableFloatStateOf(PreviewMath.MIN_SCALE) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = PreviewMath.clampScale(scale * zoom)
                    scale = newScale
                    offset = Offset(
                        PreviewMath.clampOffset(offset.x + pan.x, newScale, size.width.toFloat()),
                        PreviewMath.clampOffset(offset.y + pan.y, newScale, size.height.toFloat()),
                    )
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    scale = PreviewMath.doubleTapScale(scale)
                    offset = Offset.Zero
                })
            },
    ) {
        Image(
            image,
            contentDescription = description,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
        )
    }
}

// ---- PDFs ----

/** An open PDF. [PdfRenderer] allows one open page at a time and is not thread-safe, so rendering is serialised. */
private class PdfSource private constructor(
    private val descriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
) {
    val pageCount: Int = renderer.pageCount
    private val lock = Mutex()
    private var closed = false

    /** One page as a white-backed bitmap [targetWidth] pixels wide (within the page pixel budget), or null if closed or unreadable. */
    suspend fun render(index: Int, targetWidth: Int): Bitmap? = lock.withLock {
        if (closed) return@withLock null
        withContext(Dispatchers.IO) {
            try {
                val page = renderer.openPage(index)
                try {
                    val (width, height) = PreviewMath.pageBitmapSize(page.width, page.height, targetWidth)
                    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                        it.eraseColor(AndroidColor.WHITE)
                        page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                } finally {
                    page.close()
                }
            } catch (e: Exception) {
                null
            }
        }
    }

    /** Closes the file once any page being rendered is done. */
    fun closeLater() {
        CoroutineScope(Dispatchers.IO).launch {
            lock.withLock {
                if (!closed) {
                    closed = true
                    runCatching { renderer.close() }
                    runCatching { descriptor.close() }
                }
            }
        }
    }

    companion object {
        /** Opens [file]; a protected PDF fails as [Load.Failed] with `passwordProtected`, a damaged or empty one without. */
        fun open(file: File): Load<PdfSource> {
            val descriptor = try {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            } catch (e: Exception) {
                return Load.Failed()
            }
            return try {
                val source = PdfSource(descriptor, PdfRenderer(descriptor))
                if (source.pageCount > 0) {
                    Load.Ready(source)
                } else {
                    source.closeLater()
                    Load.Failed()
                }
            } catch (e: SecurityException) {
                runCatching { descriptor.close() }
                Load.Failed(passwordProtected = true)
            } catch (e: Exception) {
                runCatching { descriptor.close() }
                Load.Failed()
            }
        }
    }
}

/** A4's proportions, until a page is rendered and its real ones are known. */
private const val PAGE_PLACEHOLDER_RATIO = 0.707f

@Composable
private fun PdfPreview(file: File, onOpenWith: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = with(LocalDensity.current) { maxWidth.roundToPx() }
        val load by produceState<Load<PdfSource>>(Load.Pending, file) {
            value = withContext(Dispatchers.IO) { PdfSource.open(file) }
        }
        DisposableEffect(load) {
            onDispose { (load as? Load.Ready)?.value?.closeLater() }
        }
        when (val current = load) {
            Load.Pending -> Loading()
            is Load.Failed -> PreviewError(
                stringResource(if (current.passwordProtected) R.string.document_preview_password else R.string.document_preview_error),
                onOpenWith,
            )
            is Load.Ready -> PdfPages(current.value, widthPx)
        }
    }
}

@Composable
private fun PdfPages(source: PdfSource, widthPx: Int) {
    val listState = rememberLazyListState()
    val currentPage by remember { derivedStateOf { listState.firstVisibleItemIndex + 1 } }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Pages are rendered as they scroll into view and released when they leave it, which bounds memory.
            items(source.pageCount, key = { it }) { index ->
                PdfPage(source, index, widthPx, stringResource(R.string.document_preview_page_description, index + 1, source.pageCount))
            }
        }
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        ) {
            Text(
                stringResource(R.string.document_preview_page, currentPage.coerceAtMost(source.pageCount), source.pageCount),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun PdfPage(source: PdfSource, index: Int, widthPx: Int, description: String) {
    val page by produceState<ImageBitmap?>(null, source, index, widthPx) {
        value = source.render(index, widthPx)?.asImageBitmap()
    }
    val image = page
    Surface(
        shape = MaterialTheme.shapes.small,
        color = Color.White,
        modifier = Modifier.fillMaxWidth().aspectRatio(image?.let { it.width.toFloat() / it.height } ?: PAGE_PLACEHOLDER_RATIO),
    ) {
        if (image != null) {
            Image(image, contentDescription = description, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        } else {
            Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
    }
}
