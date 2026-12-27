package com.pdfmaster.pro.tools

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.pdfmaster.pro.pdf.PageEdit
import com.pdfmaster.pro.pdf.PageSize
import com.pdfmaster.pro.pdf.moved
import com.pdfmaster.pro.pdf.parseRanges

private enum class PdfTool(val title: String, val icon: ImageVector) {
    MERGE("Merge PDFs", Icons.Filled.AddCircle), SPLIT("Split PDF", Icons.Filled.ExitToApp),
    PAGES("Organize pages", Icons.Filled.Menu), IMAGES("Images to PDF", Icons.Filled.AccountBox),
    EXPORT("PDF to images", Icons.Filled.Share), MORE("More tools", Icons.Filled.Build)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(requested: String? = null, onRequestHandled: () -> Unit = {}, model: ToolsViewModel = hiltViewModel()) {
    val state by model.state.collectAsState()
    var tool by rememberSaveable { mutableStateOf<PdfTool?>(null) }
    var ranges by rememberSaveable { mutableStateOf("") }
    val pdf = arrayOf("application/pdf")
    val addMany = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        if (it.isNotEmpty()) model.addToMerge(it)
    }
    val pickOne = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) model.choose(it)
    }
    val saveMerge = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) {
        if (it != null) model.merge(it)
    }
    val savePages = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) {
        if (it != null) model.saveOrganized(it)
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder ->
        val parsed = parseRanges(ranges, state.pageCount)
        if (folder != null && parsed != null) model.split(folder, parsed)
    }
    var size by rememberSaveable { mutableStateOf(PageSize.A4) }
    var margin by rememberSaveable { mutableStateOf(18f) }
    var png by rememberSaveable { mutableStateOf(false) }
    var high by rememberSaveable { mutableStateOf(false) }
    val addImages = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        if (it.isNotEmpty()) model.addImages(it)
    }
    val saveImagesPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) {
        if (it != null) model.makePdf(it, size, margin)
    }
    // Blank means every page.
    fun exportRanges() = parseRanges(ranges.ifBlank { "1-${state.pageCount}" }, state.pageCount)
    val exportFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder ->
        val parsed = exportRanges()
        if (folder != null && parsed != null) model.exportImages(folder, parsed, png, if (high) 2160 else 1080)
    }
    LaunchedEffect(requested) {
        if (requested != null) {
            tool = PdfTool.entries.firstOrNull { it.name == requested }
            onRequestHandled()
        }
    }
    BackHandler(enabled = tool != null) { tool = null }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val current = tool
        if (current == null) {
            ScanButton()
            PdfTool.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { item ->
                        Card(onClick = { tool = item }, modifier = Modifier.weight(1f).height(112.dp)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(item.icon, null, tint = MaterialTheme.colorScheme.primary)
                                Text(item.title, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
            }
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(current.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { tool = null }) { Text("All tools") }
        }
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.message?.let { Text(it) }
        when (current) {
            PdfTool.IMAGES -> {
                Button(onClick = { addImages.launch(arrayOf("image/*")) }, enabled = !state.busy) { Text("Add images") }
                LazyColumn(Modifier.weight(1f)) {
                    itemsIndexed(state.images) { i, file ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}. ${file.name}", Modifier.weight(1f))
                            MoveButtons(i, state.images.size) { to -> model.setImages(state.images.moved(i, to)) }
                            IconButton(onClick = { model.setImages(state.images.filterIndexed { n, _ -> n != i }) }) {
                                Icon(Icons.Filled.Close, "Remove")
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PageSize.entries.forEach { s -> FilterChip(size == s, { size = s }, { Text(s.label) }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("No margin" to 0f, "Small" to 18f, "Large" to 36f).forEach { (label, value) ->
                        FilterChip(margin == value, { margin = value }, { Text(label) })
                    }
                }
                Button(onClick = { saveImagesPdf.launch("images.pdf") }, enabled = !state.busy && state.images.isNotEmpty()) {
                    Text("Create PDF")
                }
            }
            PdfTool.EXPORT -> {
                Button(onClick = { pickOne.launch(pdf) }, enabled = !state.busy) { Text("Choose PDF") }
                state.source?.let {
                    Text("${it.name} • ${state.pageCount} pages")
                    OutlinedTextField(ranges, { r -> ranges = r }, label = { Text("Pages, e.g. 1-3 (blank = all)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!png, { png = false }, { Text("JPEG") })
                        FilterChip(png, { png = true }, { Text("PNG") })
                        FilterChip(high, { high = !high }, { Text("High quality") })
                    }
                    Button(onClick = { exportFolder.launch(null) }, enabled = !state.busy && exportRanges() != null) {
                        Text("Choose folder and export")
                    }
                }
            }
            PdfTool.MORE -> MoreTools()
            PdfTool.MERGE -> {
                Button(onClick = { addMany.launch(pdf) }, enabled = !state.busy) { Text("Add PDFs") }
                LazyColumn(Modifier.weight(1f)) {
                    itemsIndexed(state.merge) { i, file ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}. ${file.name}", Modifier.weight(1f))
                            MoveButtons(i, state.merge.size) { to -> model.setMerge(state.merge.moved(i, to)) }
                            IconButton(onClick = { model.setMerge(state.merge.filterIndexed { n, _ -> n != i }) }) {
                                Icon(Icons.Filled.Close, "Remove")
                            }
                        }
                    }
                }
                Button(onClick = { saveMerge.launch("merged.pdf") }, enabled = !state.busy && state.merge.size > 1) {
                    Text("Merge and save")
                }
            }
            PdfTool.SPLIT -> {
                Button(onClick = { pickOne.launch(pdf) }, enabled = !state.busy) { Text("Choose PDF") }
                state.source?.let {
                    Text("${it.name} • ${state.pageCount} pages")
                    OutlinedTextField(ranges, { r -> ranges = r }, label = { Text("Ranges, e.g. 1-3, 4-6, 9") }, singleLine = true)
                    Text("Each range becomes a separate PDF.")
                    Button(
                        onClick = { pickFolder.launch(null) },
                        enabled = !state.busy && parseRanges(ranges, state.pageCount) != null
                    ) { Text("Choose folder and split") }
                }
            }
            PdfTool.PAGES -> {
                Button(onClick = { pickOne.launch(pdf) }, enabled = !state.busy) { Text("Choose PDF") }
                state.source?.let { Text(it.name) }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(state.pages, key = { _, p -> "${state.source?.uri}:${p.source}" }) { i, page ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Thumbnail(model, page)
                            Text("Page ${page.source + 1}", Modifier.weight(1f).padding(start = 8.dp))
                            MoveButtons(i, state.pages.size) { to -> model.setPages(state.pages.moved(i, to)) }
                            IconButton(onClick = {
                                model.setPages(state.pages.map { if (it == page) it.copy(turn = (it.turn + 90) % 360) else it })
                            }) { Icon(Icons.Filled.Refresh, "Rotate") }
                            IconButton(onClick = { model.setPages(state.pages - page) }, enabled = state.pages.size > 1) {
                                Icon(Icons.Filled.Delete, "Delete page")
                            }
                        }
                    }
                }
                if (state.source != null) Button(onClick = { savePages.launch("edited.pdf") }, enabled = !state.busy) {
                    Text("Save copy")
                }
            }
        }
    }
}

@Composable
private fun MoveButtons(index: Int, size: Int, onMove: (Int) -> Unit) {
    IconButton(onClick = { onMove(index - 1) }, enabled = index > 0) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
    IconButton(onClick = { onMove(index + 1) }, enabled = index < size - 1) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
}

@Composable
private fun Thumbnail(model: ToolsViewModel, page: PageEdit) {
    var bitmap by remember(page.source) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(page.source) { bitmap = model.thumbnail(page.source) }
    Box(Modifier.size(56.dp), Alignment.Center) {
        bitmap?.let {
            Image(it.asImageBitmap(), null, Modifier.fillMaxSize().rotate(page.turn.toFloat()))
        }
    }
}
