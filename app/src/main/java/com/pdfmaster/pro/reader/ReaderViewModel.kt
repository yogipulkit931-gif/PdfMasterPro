package com.pdfmaster.pro.reader

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pdfmaster.pro.annotations.AnnotationStore
import com.pdfmaster.pro.annotations.History
import com.pdfmaster.pro.annotations.Point
import com.pdfmaster.pro.annotations.Stroke
import com.pdfmaster.pro.annotations.touches
import com.pdfmaster.pro.library.RecentDoc
import com.pdfmaster.pro.library.RecentStore
import com.pdfmaster.pro.library.toggle
import com.pdfmaster.pro.pdf.PdfDocument
import com.pdfmaster.pro.pdf.RestrictedPdfException
import com.pdfmaster.pro.pdf.exportAnnotated
import com.pdfmaster.pro.pdf.SearchHit
import com.pdfmaster.pro.pdf.searchPdf
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SearchState(
    val hits: List<SearchHit> = emptyList(),
    val running: Boolean = false,
    val message: String? = null
)

sealed interface ReaderState {
    data object Loading : ReaderState
    data class Ready(val name: String, val pageCount: Int, val startPage: Int) : ReaderState
    data class Failed(val message: String) : ReaderState
}

@HiltViewModel
class ReaderViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: RecentStore,
    private val annotations: AnnotationStore,
    handle: SavedStateHandle
) : ViewModel() {
    private val uri: String = checkNotNull(handle["uri"])
    @Volatile private var document: PdfDocument? = null
    @Volatile private var cleared = false
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 6).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val mutableState = MutableStateFlow<ReaderState>(ReaderState.Loading)
    val state = mutableState.asStateFlow()

    private val mutableDrawing = MutableStateFlow(History())
    val drawing = mutableDrawing.asStateFlow()

    private fun edit(next: History) {
        mutableDrawing.value = next
        annotations.save(uri, next.strokes)
    }

    fun addStroke(stroke: Stroke) = edit(drawing.value.change(drawing.value.strokes + stroke))
    fun erase(page: Int, path: List<Point>, aspect: Float) = edit(
        drawing.value.change(drawing.value.strokes.filterNot { it.page == page && it.touches(path, 0.015f, aspect) })
    )
    /** A null replacement deletes the item. */
    fun replace(old: Stroke, new: Stroke?) = edit(
        drawing.value.change(drawing.value.strokes.mapNotNull { if (it === old) new else it })
    )

    fun addStrokes(strokes: List<Stroke>) = edit(drawing.value.change(drawing.value.strokes + strokes))

    var signature: String
        get() = store.signature
        set(value) { store.signature = value }

    private val mutableExport = MutableStateFlow<String?>(null)
    val exportStatus = mutableExport.asStateFlow()
    fun dismissExport() { mutableExport.value = null }

    fun export(target: Uri) {
        // The original must never be overwritten.
        if (target.toString() == uri) {
            mutableExport.value = "Choose a new file name. The original is kept unchanged."
            return
        }
        val items = drawing.value.strokes
        mutableExport.value = "Saving…"
        viewModelScope.launch(Dispatchers.IO) {
            val temp = java.io.File.createTempFile("export", ".pdf", context.cacheDir)
            mutableExport.value = try {
                PDFBoxResourceLoader.init(context)
                checkNotNull(context.contentResolver.openInputStream(Uri.parse(uri))).use { exportAnnotated(it, items, temp) }
                checkNotNull(context.contentResolver.openOutputStream(target, "wt")).use { out ->
                    temp.inputStream().use { it.copyTo(out) }
                }
                "Saved. The original PDF is unchanged."
            } catch (e: RestrictedPdfException) {
                discard(target)
                "This PDF has security restrictions, so a copy with annotations cannot be made."
            } catch (e: Exception) {
                discard(target)
                "Could not save the PDF. Check free storage and try again."
            } catch (e: OutOfMemoryError) {
                discard(target)
                "This PDF is too large to save on this device."
            } finally {
                temp.delete()
            }
        }
    }

    // Removes the empty file the picker created.
    private fun discard(target: Uri) {
        runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver, target) }
    }

    fun undo() = edit(drawing.value.undo())
    fun redo() = edit(drawing.value.redo())

    init { viewModelScope.launch { mutableState.value = withContext(Dispatchers.IO) { open() } } }

    private fun open(): ReaderState = try {
        val parsed = Uri.parse(uri)
        val descriptor = checkNotNull(context.contentResolver.openFileDescriptor(parsed, "r"))
        try {
            val pdf = PdfDocument(descriptor)
            if (pdf.pageCount == 0) {
                pdf.close()
                ReaderState.Failed("This PDF has no pages.")
            } else {
                document = pdf
                if (cleared) pdf.close()
                val name = context.contentResolver
                    .query(parsed, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Document"
                val page = (store.find(uri)?.page ?: 0).coerceIn(0, pdf.pageCount - 1)
                store.opened(RecentDoc(uri, name, page))
                mutableDrawing.value = History(annotations.load(uri))
                ReaderState.Ready(name, pdf.pageCount, page)
            }
        } catch (e: SecurityException) {
            ReaderState.Failed("This PDF is password protected or uses unsupported encryption.")
        }
    } catch (e: Exception) {
        ReaderState.Failed("Could not open this file. It may be damaged, moved, or access was removed.")
    }

    suspend fun page(index: Int, width: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = "$index:$width"
        cache.get(key) ?: try {
            document?.render(index, width) { isActive }?.also { cache.put(key, it) }
        } catch (e: Exception) { null } catch (e: OutOfMemoryError) { cache.evictAll(); null }
    }

    private val mutableBookmarks = MutableStateFlow(store.bookmarks(uri))
    val bookmarks = mutableBookmarks.asStateFlow()

    fun toggleBookmark(page: Int) {
        mutableBookmarks.value = toggle(mutableBookmarks.value, page)
        store.saveBookmarks(uri, mutableBookmarks.value)
    }

    private val mutableSearch = MutableStateFlow(SearchState())
    val searchState = mutableSearch.asStateFlow()
    private var searchJob: Job? = null

    fun clearSearch() {
        searchJob?.cancel()
        mutableSearch.value = SearchState()
    }

    fun search(query: String) {
        searchJob?.cancel()
        val wanted = query.trim()
        if (wanted.isEmpty()) return
        mutableSearch.value = SearchState(running = true)
        searchJob = viewModelScope.launch(Dispatchers.IO) {
            val message = try {
                PDFBoxResourceLoader.init(context)
                val input = checkNotNull(context.contentResolver.openInputStream(Uri.parse(uri)))
                val hasText = input.use { stream ->
                    searchPdf(stream, wanted, { ensureActive() }) { hit ->
                        ensureActive()
                        mutableSearch.update { it.copy(hits = it.hits + hit) }
                    }
                }
                if (hasText) null else "No searchable text. This may be a scanned PDF."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Search is not possible for this PDF."
            } catch (e: OutOfMemoryError) {
                "This PDF is too large to search on this device."
            }
            ensureActive()
            mutableSearch.update {
                it.copy(running = false, message = message ?: if (it.hits.isEmpty()) "No matches" else null)
            }
        }
    }

    val documentUri: String get() = uri

    var singlePage: Boolean
        get() = store.singlePage
        set(value) { store.singlePage = value }

    fun savePage(page: Int) = store.setPage(uri, page)

    override fun onCleared() {
        cleared = true
        thread { document?.close() }
    }
}
