package com.pdfmaster.pro.tools

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pdfmaster.pro.pdf.*
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PickedPdf(val uri: Uri, val name: String)

data class ToolsState(
    val merge: List<PickedPdf> = emptyList(),
    val images: List<PickedPdf> = emptyList(),
    val source: PickedPdf? = null,
    val pages: List<PageEdit> = emptyList(),
    val pageCount: Int = 0,
    val busy: Boolean = false,
    val message: String? = null
)

@HiltViewModel
class ToolsViewModel @Inject constructor(@ApplicationContext private val context: Context) : ViewModel() {
    val state = MutableStateFlow(ToolsState())
    @Volatile private var preview: PdfDocument? = null

    private fun picked(uri: Uri) = PickedPdf(
        uri,
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Document.pdf"
    )

    private fun open(uri: Uri): InputStream = checkNotNull(context.contentResolver.openInputStream(uri))

    fun addToMerge(uris: List<Uri>) = work { state.update { s -> s.copy(merge = s.merge + uris.map(::picked)) }; null }
    fun setMerge(list: List<PickedPdf>) = state.update { it.copy(merge = list) }
    fun setPages(pages: List<PageEdit>) = state.update { it.copy(pages = pages) }

    fun choose(uri: Uri) = work {
        preview?.close()
        preview = null
        state.update { it.copy(source = null, pages = emptyList(), pageCount = 0) }
        val document = PdfDocument(checkNotNull(context.contentResolver.openFileDescriptor(uri, "r")))
        preview = document
        val source = picked(uri)
        state.update {
            it.copy(source = source, pageCount = document.pageCount, pages = List(document.pageCount) { i -> PageEdit(i) })
        }
        null
    }

    suspend fun thumbnail(page: Int): Bitmap? = withContext(Dispatchers.IO) {
        runCatching { preview?.render(page, 160) { true } }.getOrNull()
    }

    fun addImages(uris: List<Uri>) = work { state.update { s -> s.copy(images = s.images + uris.map(::picked)) }; null }
    fun setImages(list: List<PickedPdf>) = state.update { it.copy(images = list) }

    fun makePdf(target: Uri, size: PageSize, margin: Float) = work {
        val inputs = state.value.images.map { image -> { open(image.uri) } }
        write(target) { imagesToPdf(inputs, size, margin, it) }
        "PDF saved."
    }

    fun exportImages(folder: Uri, ranges: List<IntRange>, png: Boolean, width: Int) = work {
        val source = checkNotNull(state.value.source)
        val document = checkNotNull(preview)
        val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val base = source.name.removeSuffix(".pdf")
        val format = if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val pages = ranges.flatten().distinct()
        pages.forEach { page ->
            val bitmap = checkNotNull(document.render(page, width) { true })
            val target = checkNotNull(
                DocumentsContract.createDocument(
                    context.contentResolver, parent, if (png) "image/png" else "image/jpeg",
                    "$base-page-${page + 1}.${if (png) "png" else "jpg"}"
                )
            )
            checkNotNull(context.contentResolver.openOutputStream(target)).use {
                check(bitmap.compress(format, 90, it))
            }
            bitmap.recycle()
        }
        "${pages.size} images saved."
    }

    fun merge(target: Uri) = work {
        val inputs = state.value.merge
        check(inputs.none { it.uri == target })
        write(target) { temp ->
            val streams = inputs.map { open(it.uri) }
            try { mergePdfs(streams, temp) } finally { streams.forEach { it.close() } }
        }
        "Merged PDF saved."
    }

    fun saveOrganized(target: Uri) = work {
        val current = state.value
        val source = checkNotNull(current.source)
        check(source.uri != target)
        write(target) { temp -> open(source.uri).use { writePages(it, current.pages, temp) } }
        "Copy saved. The original is unchanged."
    }

    fun split(folder: Uri, ranges: List<IntRange>) = work {
        val source = checkNotNull(state.value.source)
        val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val base = source.name.removeSuffix(".pdf")
        ranges.forEach { range ->
            val name = "$base-pages-${range.first + 1}-${range.last + 1}.pdf"
            val target = checkNotNull(
                DocumentsContract.createDocument(context.contentResolver, parent, "application/pdf", name)
            )
            write(target) { temp -> open(source.uri).use { writePages(it, range.map { i -> PageEdit(i) }, temp) } }
        }
        "${ranges.size} files saved."
    }

    // Builds into a temporary file first, so a failure does not leave a half written PDF.
    private fun write(target: Uri, build: (File) -> Unit) {
        val temp = File.createTempFile("tool", ".pdf", context.cacheDir)
        try {
            build(temp)
            checkNotNull(context.contentResolver.openOutputStream(target, "wt")).use { out ->
                temp.inputStream().use { it.copyTo(out) }
            }
        } catch (e: Throwable) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, target) }
            throw e
        } finally {
            temp.delete()
        }
    }

    private fun work(action: () -> String?) {
        if (state.value.busy) return
        state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch(Dispatchers.IO) {
            val message = try {
                PDFBoxResourceLoader.init(context)
                action()
            } catch (e: RestrictedPdfException) {
                "This PDF has security restrictions and cannot be changed."
            } catch (e: SecurityException) {
                "A selected PDF is password protected or access was removed."
            } catch (e: Exception) {
                "That did not work. Check that the files open and there is free storage."
            } catch (e: OutOfMemoryError) {
                "These PDFs are too large for this device."
            }
            state.update { it.copy(busy = false, message = message) }
        }
    }

    override fun onCleared() { preview?.close() }
}
