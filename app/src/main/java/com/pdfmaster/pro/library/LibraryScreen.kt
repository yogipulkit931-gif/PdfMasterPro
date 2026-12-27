package com.pdfmaster.pro.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import com.pdfmaster.pro.pdf.PdfDocument
import com.pdfmaster.pro.tools.ScanButton
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pdfmaster.pro.annotations.AnnotationStore
import com.pdfmaster.pro.reader.fileSize
import com.pdfmaster.pro.reader.formatSize
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class LibraryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: RecentStore,
    private val annotations: AnnotationStore
) : ViewModel() {
    val docs = store.docs
    val message = MutableStateFlow<String?>(null)

    private val thumbs = LruCache<String, Bitmap>(40)

    suspend fun thumbnail(uri: String): Bitmap? = withContext(Dispatchers.IO) {
        thumbs.get(uri) ?: runCatching {
            val document = PdfDocument(checkNotNull(context.contentResolver.openFileDescriptor(Uri.parse(uri), "r")))
            try { document.render(0, 180) { true } } finally { document.close() }
        }.getOrNull()?.also { thumbs.put(uri, it) }
    }

    fun star(doc: RecentDoc) = store.toggleStar(doc.uri)

    fun remove(doc: RecentDoc) {
        store.remove(doc.uri)
        runCatching {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(doc.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun rename(doc: RecentDoc, newName: String) = change("This file cannot be renamed here.") {
        val name = if (newName.endsWith(".pdf", ignoreCase = true)) newName else "$newName.pdf"
        val renamed = DocumentsContract.renameDocument(context.contentResolver, Uri.parse(doc.uri), name)
        annotations.move(doc.uri, renamed?.toString() ?: doc.uri)
        store.renamed(doc.uri, renamed?.toString() ?: doc.uri, name)
    }

    fun delete(doc: RecentDoc) = change("This file cannot be deleted here.") {
        check(DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(doc.uri)))
        annotations.delete(doc.uri)
        store.remove(doc.uri)
    }

    // Some providers, and files opened by older versions, do not allow changes.
    private fun change(failure: String, action: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            message.value = if (runCatching(action).isSuccess) null else "$failure Open it again with Open PDF and retry."
        }
    }
}

@Composable
fun LibraryScreen(home: Boolean, emptyText: String, onOpen: (String) -> Unit, onTool: (String) -> Unit = {}, model: LibraryViewModel = hiltViewModel()) {
    val docs by model.docs.collectAsState()
    val message by model.message.collectAsState()
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var byName by rememberSaveable { mutableStateOf(false) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var details by remember { mutableStateOf<RecentDoc?>(null) }
    var renaming by remember { mutableStateOf<RecentDoc?>(null) }
    var deleting by remember { mutableStateOf<RecentDoc?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val read = Intent.FLAG_GRANT_READ_URI_PERMISSION
            val resolver = context.contentResolver
            runCatching { resolver.takePersistableUriPermission(uri, read or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
                .onFailure { runCatching { resolver.takePersistableUriPermission(uri, read) } }
            onOpen(uri.toString())
        }
    }
    val starred = if (home && !searching) docs.filter { it.starred } else emptyList()
    val searching = query.isNotBlank()
    val latest = if (home && !searching) docs.firstOrNull() else null
    val main = if (home && !searching) docs.drop(1).take(5) else arrange(docs, query, byName)

    @Composable
    fun Entry(doc: RecentDoc) {
        var menu by remember { mutableStateOf(false) }
        Card(Modifier.fillMaxWidth().clickable { onOpen(doc.uri) }) {
            Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(model, doc.uri, Modifier.padding(end = 12.dp).size(48.dp, 62.dp))
                if (doc.starred) Icon(Icons.Filled.Star, "Starred", Modifier.padding(end = 8.dp), MaterialTheme.colorScheme.secondary)
                Column(Modifier.weight(1f)) {
                    Text(doc.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("Page ${doc.page + 1}", style = MaterialTheme.typography.bodySmall)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                    DropdownMenu(menu, { menu = false }) {
                        @Composable
                        fun item(label: String, action: () -> Unit) =
                            DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; action() })
                        item(if (doc.starred) "Unstar" else "Star") { model.star(doc) }
                        item("Details") { details = doc }
                        item("Rename") { renaming = doc }
                        item("Remove from list") { model.remove(doc) }
                        item("Delete file") { deleting = doc }
                    }
                }
            }
        }
    }

    LazyVerticalGrid(
        if (grid && !home) GridCells.Adaptive(150.dp) else GridCells.Fixed(1),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("Search your PDFs") }, shape = MaterialTheme.shapes.large
                )
                Button(onClick = { picker.launch(arrayOf("application/pdf")) }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Open PDF") }
                message?.let { Text(it) }
                if (home && !searching) {
                    ScanButton()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Merge" to "MERGE", "Split" to "SPLIT", "Images" to "IMAGES", "All tools" to "").forEach { (label, key) ->
                            AssistChip(onClick = { onTool(key) }, label = { Text(label) })
                        }
                    }
                    latest?.let { doc ->
                        Card(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp).clickable { onOpen(doc.uri) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Cover(model, doc.uri, Modifier.size(72.dp, 96.dp))
                                Column(Modifier.padding(start = 16.dp)) {
                                    Text("Continue reading", style = MaterialTheme.typography.labelLarge)
                                    Text(doc.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text("Page ${doc.page + 1}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
                if (!home) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(byName, { byName = !byName }, { Text("Sort by name") })
                        FilterChip(grid, { grid = !grid }, { Text("Grid") })
                    }
                }
                Text("${docs.size} documents")
                if (main.isEmpty() && latest == null) Text(if (searching) "No matching files" else emptyText)
            }
        }
        if (starred.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Text("Starred", style = MaterialTheme.typography.titleMedium) }
            items(starred, key = { "star:" + it.uri }) { Entry(it) }
            item(span = { GridItemSpan(maxLineSpan) }) { Text("Recent", style = MaterialTheme.typography.titleMedium) }
        }
        items(main, key = { it.uri }) { Entry(it) }
    }

    details?.let { doc ->
        val size = remember(doc.uri) { formatSize(fileSize(context, doc.uri)) }
        AlertDialog(
            onDismissRequest = { details = null },
            title = { Text("Details") },
            text = { Text("Name: ${doc.name}\nSize: $size\nLast page: ${doc.page + 1}") },
            confirmButton = { TextButton(onClick = { details = null }) { Text("Close") } }
        )
    }
    renaming?.let { doc ->
        var name by remember(doc.uri) { mutableStateOf(doc.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { model.rename(doc, name.trim()); renaming = null }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } }
        )
    }
    deleting?.let { doc ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete file?") },
            text = { Text("${doc.name} will be permanently deleted from your device or cloud storage.") },
            confirmButton = { TextButton(onClick = { model.delete(doc); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun Cover(model: LibraryViewModel, uri: String, modifier: Modifier) {
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(uri) { bitmap = model.thumbnail(uri) }
    Box(modifier.background(Color.White), Alignment.Center) {
        val image = bitmap
        if (image != null) Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        else Text("PDF", color = Color.Gray)
    }
}
