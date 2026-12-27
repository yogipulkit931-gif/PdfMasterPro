package com.pdfmaster.pro.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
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
fun LibraryScreen(home: Boolean, emptyText: String, onOpen: (String) -> Unit, model: LibraryViewModel = hiltViewModel()) {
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
    val starred = if (home) docs.filter { it.starred } else emptyList()
    val main = if (home) docs.take(5) else arrange(docs, query, byName)

    @Composable
    fun Entry(doc: RecentDoc) {
        var menu by remember { mutableStateOf(false) }
        Card(
            modifier = Modifier.fillMaxWidth().clickable { onOpen(doc.uri) },
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Row(Modifier.padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("PDF", color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    }
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(doc.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Page ${doc.page + 1}  •  PDF document", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (doc.starred) Icon(Icons.Filled.Star, "Starred", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 2.dp))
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
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (home) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)) {
                        Text("Your documents", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("Everything you need to read and manage PDFs.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("Open a document", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text("Choose a PDF from your device", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Spacer(Modifier.height(5.dp))
                                Button(onClick = { picker.launch(arrayOf("application/pdf")) }) { Text("Open PDF") }
                            }
                            Text("PDF", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Recent documents", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("${docs.size} ${if (docs.size == 1) "file" else "files"}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    Text("Your PDF library", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Button(onClick = { picker.launch(arrayOf("application/pdf")) }) { Text("Open PDF") }
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Search files") }, singleLine = true, shape = RoundedCornerShape(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(byName, { byName = !byName }, { Text("Sort by name") })
                        FilterChip(grid, { grid = !grid }, { Text("Grid") })
                    }
                    Text("${docs.size} ${if (docs.size == 1) "document" else "documents"}", style = MaterialTheme.typography.titleMedium)
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (main.isEmpty()) Text(emptyText, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 18.dp))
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
