package com.pdfmaster.pro.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(home: Boolean, emptyText: String, onOpen: (String) -> Unit, model: LibraryViewModel = hiltViewModel()) {
    val docs by model.docs.collectAsState()
    val message by model.message.collectAsState()
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var byName by rememberSaveable { mutableStateOf(false) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var starredOnly by rememberSaveable { mutableStateOf(false) }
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
    val filtered = arrange(docs, query, byName).filter { !starredOnly || it.starred }
    val visible = if (home) {
        val base = if (starredOnly) starred else docs
        (if (byName) base.sortedBy { it.name.lowercase() } else base).let { if (starredOnly) it else it.take(6) }
    } else filtered

    @Composable
    fun QuickAction(
        title: String,
        subtitle: String,
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        onClick: () -> Unit,
        accent: Boolean = false
    ) {
        Card(
            modifier = Modifier.width(150.dp).height(116.dp).clickable(onClick = onClick),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (accent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
            ),
            border = androidx.compose.foundation.BorderStroke(
                1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )
        ) {
            Column(
                Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Icon(
                    icon, contentDescription = null,
                    tint = if (accent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(27.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        title, style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (accent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        subtitle, style = MaterialTheme.typography.labelSmall,
                        color = if (accent) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .75f) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    @Composable
    fun DocumentCard(doc: RecentDoc) {
        var menu by remember { mutableStateOf(false) }
        val documentSize = remember(doc.uri) { formatSize(fileSize(context, doc.uri)) }
        Card(
            modifier = Modifier.fillMaxWidth().clickable { onOpen(doc.uri) },
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .35f))
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 13.dp, top = 12.dp, bottom = 12.dp, end = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(52.dp, 60.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("PDF", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Column(Modifier.weight(1f).padding(horizontal = 13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(doc.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Page ${doc.page + 1}  ·  $documentSize", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (doc.starred) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(Icons.Filled.Star, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                            Text("FAVORITE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More options") }
                    DropdownMenu(menu, { menu = false }) {
                        @Composable
                        fun item(label: String, action: () -> Unit) =
                            DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; action() })
                        item(if (doc.starred) "Remove favorite" else "Add favorite") { model.star(doc) }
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
        if (!home && grid) GridCells.Adaptive(155.dp) else GridCells.Fixed(1),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(17.dp)) {
                if (home) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("YOUR DOCUMENT SPACE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                            Text("All your PDFs.", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
                            Text("Pick up right where you left off.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(48.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Star, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(27.dp))
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickAction("Import PDF", "Open a document", Icons.Filled.Add, { picker.launch(arrayOf("application/pdf")) }, true)
                        QuickAction("Favorites", "${starred.size} saved files", Icons.Filled.Star, { starredOnly = !starredOnly; if (starredOnly) query = "" })
                        QuickAction("Sort files", "Name A–Z", Icons.Filled.MoreVert, { byName = !byName })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Recent documents", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("${docs.size} documents in your library", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${if (starredOnly) "FAVORITES" else "LATEST"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("YOUR LIBRARY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                            Text("Browse files", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
                            Text("${docs.size} documents available", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        FilledTonalIconButton(onClick = { picker.launch(arrayOf("application/pdf")) }) {
                            Icon(Icons.Filled.Add, contentDescription = "Import PDF")
                        }
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search documents") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(17.dp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(starredOnly, { starredOnly = !starredOnly }, label = { Icon(Icons.Filled.Star, null, Modifier.size(16.dp)); Spacer(Modifier.width(5.dp)); Text("Favorites") })
                        FilterChip(byName, { byName = !byName }, label = { Text("Name A–Z") })
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { grid = !grid }) {
                            Icon(if (grid) Icons.AutoMirrored.Filled.List else Icons.AutoMirrored.Filled.List, contentDescription = "Change layout")
                        }
                    }
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (visible.isEmpty()) {
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(25.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Icon(Icons.Filled.Add, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                            Text(if (query.isBlank()) emptyText else "No matching documents", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Import a PDF and it will appear here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(onClick = { picker.launch(arrayOf("application/pdf")) }) { Text("Import PDF") }
                        }
                    }
                }
            }
        }
        items(visible, key = { it.uri }) { DocumentCard(it) }
    }

    details?.let { doc ->
        val size = remember(doc.uri) { formatSize(fileSize(context, doc.uri)) }
        AlertDialog(onDismissRequest = { details = null }, title = { Text("Document details") },
            text = { Text("Name: ${doc.name}\nSize: $size\nLast page: ${doc.page + 1}") },
            confirmButton = { TextButton(onClick = { details = null }) { Text("Close") } })
    }
    renaming?.let { doc ->
        var name by remember(doc.uri) { mutableStateOf(doc.name) }
        AlertDialog(onDismissRequest = { renaming = null }, title = { Text("Rename document") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { model.rename(doc, name.trim()); renaming = null }) { Text("Rename") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } })
    }
    deleting?.let { doc ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Delete file?") },
            text = { Text("${doc.name} will be permanently deleted from your device or cloud storage.") },
            confirmButton = { TextButton(onClick = { model.delete(doc); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } })
    }
}
