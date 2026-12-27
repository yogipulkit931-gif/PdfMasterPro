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
import androidx.compose.material.icons.filled.Search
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
    val starred = docs.filter { it.starred }
    val main = if (home) docs.filterNot { it.starred }.take(5) else arrange(docs, query, byName)

    @Composable
    fun Entry(doc: RecentDoc) {
        var menu by remember { mutableStateOf(false) }
        Card(
            modifier = Modifier.fillMaxWidth().clickable { onOpen(doc.uri) },
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, top = 13.dp, bottom = 13.dp, end = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(width = 48.dp, height = 56.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("PDF", color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge)
                    }
                }
                Column(Modifier.weight(1f).padding(start = 13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(doc.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Page ${doc.page + 1}  ·  PDF document", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (doc.starred) Text("STARRED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More options") }
                    DropdownMenu(menu, { menu = false }) {
                        @Composable
                        fun item(label: String, action: () -> Unit) =
                            DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; action() })
                        item(if (doc.starred) "Remove star" else "Add star") { model.star(doc) }
                        item("Document details") { details = doc }
                        item("Rename") { renaming = doc }
                        item("Remove from list") { model.remove(doc) }
                        item("Delete file") { deleting = doc }
                    }
                }
            }
        }
    }

    LazyVerticalGrid(
        if (grid && !home) GridCells.Adaptive(155.dp) else GridCells.Fixed(1),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (home) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 4.dp)) {
                        Text("Good to see you", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Text("Your documents.", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
                        Text("A simple space for all your PDF files.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(26.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text("Your next document\nstarts here.", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Text("Open a PDF from your device and pick up where you left off.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f))
                                }
                                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.10f)) {
                                    Text("PDF", Modifier.padding(horizontal = 13.dp, vertical = 18.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                            }
                            Button(
                                onClick = { picker.launch(arrayOf("application/pdf")) },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onPrimaryContainer, contentColor = MaterialTheme.colorScheme.primaryContainer)
                            ) { Text("＋  Open PDF", fontWeight = FontWeight.Bold) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Card(Modifier.weight(1f), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("DOCUMENTS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                                Text("${docs.size}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                        Card(Modifier.weight(1f), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("STARRED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                                Text("${starred.size}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Recent documents", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("${docs.size} ${if (docs.size == 1) "FILE" else "FILES"}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Your library", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
                        Text("${docs.size} ${if (docs.size == 1) "document" else "documents"} saved recently", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search your PDFs") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(17.dp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = byName, onClick = { byName = !byName }, label = { Text("Name A–Z") })
                        FilterChip(selected = grid, onClick = { grid = !grid }, label = { Text(if (grid) "Grid view" else "List view") })
                        Spacer(Modifier.weight(1f))
                        FilledTonalButton(onClick = { picker.launch(arrayOf("application/pdf")) }) { Text("＋ Add PDF") }
                    }
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (main.isEmpty() && (!home || docs.isEmpty())) {
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("PDF", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black)
                            Text(if (query.isBlank()) emptyText else "No PDFs match “$query”", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Open a PDF to see it appear in your library.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (home || docs.isEmpty()) {
                                OutlinedButton(onClick = { picker.launch(arrayOf("application/pdf")) }) { Text("Choose a PDF") }
                            }
                        }
                    }
                }
            }
        }
        if (home && starred.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Pinned documents", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(starred, key = { "star:" + it.uri }) { Entry(it) }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Recently opened", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
        items(main, key = { it.uri }) { Entry(it) }
    }

    details?.let { doc ->
        val size = remember(doc.uri) { formatSize(fileSize(context, doc.uri)) }
        AlertDialog(
            onDismissRequest = { details = null },
            title = { Text("Document details") },
            text = { Text("Name: ${doc.name}\nSize: $size\nLast page: ${doc.page + 1}") },
            confirmButton = { TextButton(onClick = { details = null }) { Text("Close") } }
        )
    }
    renaming?.let { doc ->
        var name by remember(doc.uri) { mutableStateOf(doc.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename document") },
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
