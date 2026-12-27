package com.pdfmaster.pro.reader

import android.app.Activity
import android.graphics.Bitmap
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.onGloballyPositioned
import kotlin.math.roundToInt
import android.graphics.Matrix
import androidx.compose.material.icons.filled.Edit
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.pdfmaster.pro.annotations.decodeSignature
import com.pdfmaster.pro.annotations.encodeSignature
import com.pdfmaster.pro.annotations.placeSignature
import com.pdfmaster.pro.annotations.shapePoints
import android.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.pdfmaster.pro.annotations.touches
import com.pdfmaster.pro.annotations.Point
import com.pdfmaster.pro.annotations.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke as LineStyle
import androidx.compose.ui.graphics.toArgb
import com.pdfmaster.pro.pdf.Box as MatchBox
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(onBack: () -> Unit, model: ReaderViewModel = hiltViewModel()) {
    val state by model.state.collectAsState()
    val ready = state as? ReaderState.Ready
    val list = rememberLazyListState()
    val bookmarks by model.bookmarks.collectAsState()
    val scope = rememberCoroutineScope()
    var showPages by remember { mutableStateOf(false) }
    var showJump by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var fullScreen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = fullScreen) { fullScreen = false }
    DisposableEffect(fullScreen) {
        val window = (context as? Activity)?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (fullScreen) {
            bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    val pager = rememberPagerState(pageCount = { ready?.pageCount ?: 0 })
    var single by remember { mutableStateOf(model.singlePage) }
    var fitPage by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    var rotation by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val search by model.searchState.collectAsState()
    val marks = remember(search.hits) { search.hits.associate { it.page to it.boxes } }
    val history by model.drawing.collectAsState()
    var drawMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var pen by remember { mutableStateOf(Pen()) }
    val strokes = remember(history.strokes) { history.strokes.groupBy { it.page } }
    BackHandler(enabled = drawMode) { drawMode = false }
    var editing by remember { mutableStateOf<Draft?>(null) }
    var signing by remember { mutableStateOf(false) }
    fun handlePath(page: Int, path: List<Point>, aspect: Float) {
        when (pen.tool) {
            Tool.RECTANGLE, Tool.OVAL, Tool.LINE, Tool.ARROW -> {
                val shape = pen.tool.shape
                if (shape != null && path.first() != path.last()) model.addStroke(
                    Stroke(page, pen.color.toArgb(), pen.strokeWidth, shapePoints(shape, path.first(), path.last(), aspect))
                )
            }
            Tool.SIGN -> {
                val saved = decodeSignature(model.signature)
                if (saved.isEmpty()) signing = true
                else model.addStrokes(placeSignature(saved, path.first(), aspect).map { Stroke(page, pen.color.toArgb(), 0.003f, it) })
            }
            Tool.ERASER -> model.erase(page, path, aspect)
            Tool.PEN, Tool.HIGHLIGHTER -> model.addStroke(Stroke(page, pen.color.toArgb(), pen.strokeWidth, path))
            Tool.NOTE, Tool.TEXT -> {
                val note = pen.tool == Tool.NOTE
                val existing = model.drawing.value.strokes.lastOrNull {
                    it.page == page && it.text.isNotEmpty() && it.note == note && it.touches(path.take(1), 0.01f, aspect)
                }
                editing = Draft(existing, existing ?: Stroke(page, pen.color.toArgb(), pen.strokeWidth, path.take(1), note = note))
            }
        }
    }
    if (signing) SignatureDialog(
        onSave = { model.signature = encodeSignature(it); signing = false },
        onDismiss = { signing = false }
    )
    var reading by remember { mutableStateOf<Stroke?>(null) }
    editing?.let { draft ->
        TextDialog(
            draft,
            onSave = { text ->
                val item = draft.item.copy(text = text)
                if (draft.existing == null) model.addStroke(item) else model.replace(draft.existing, item)
                editing = null
            },
            onDelete = { draft.existing?.let { model.replace(it, null) }; editing = null },
            onDismiss = { editing = null }
        )
    }
    reading?.let {
        AlertDialog(
            onDismissRequest = { reading = null },
            title = { Text("Note") },
            text = { Text(it.text) },
            confirmButton = { TextButton(onClick = { reading = null }) { Text("Close") } }
        )
    }
    val exportStatus by model.exportStatus.collectAsState()
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) {
        if (it != null) model.export(it)
    }
    exportStatus?.let {
        AlertDialog(
            onDismissRequest = model::dismissExport,
            title = { Text("Save PDF copy") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = model::dismissExport) { Text("OK") } }
        )
    }
    var restored by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ready) {
        if (ready != null) {
            if (!restored) {
                if (single) pager.scrollToPage(ready.startPage) else list.scrollToItem(ready.startPage)
                restored = true
            }
            snapshotFlow { if (single) pager.currentPage else list.firstVisibleItemIndex }.collect(model::savePage)
        }
    }
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        if (!fullScreen) TopAppBar(
            title = { Text(ready?.name ?: "Reader", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = {
                if (ready != null) {
                    val current = if (single) pager.currentPage else list.firstVisibleItemIndex
                    FilledTonalButton(onClick = { showJump = true }, Modifier.padding(end = 8.dp)) { Text("${current + 1} / ${ready.pageCount}") }
                }
            }
        )
        val jump: (Int) -> Unit = { page ->
            showJump = false
            showPages = false
            showSearch = false
            scope.launch { if (single) pager.scrollToPage(page) else list.scrollToItem(page) }
        }
        if (showInfo && ready != null) {
            val size = remember { formatSize(fileSize(context, model.documentUri)) }
            AlertDialog(
                onDismissRequest = { showInfo = false },
                title = { Text("Document info") },
                text = { Text("Name: ${ready.name}\nPages: ${ready.pageCount}\nSize: $size") },
                confirmButton = { TextButton(onClick = { showInfo = false }) { Text("Close") } }
            )
        }
        if (showSearch) ModalBottomSheet(onDismissRequest = { showSearch = false }) { SearchPanel(model, jump) }
        if (showJump && ready != null) JumpDialog(ready.pageCount, jump) { showJump = false }
        if (showPages && ready != null) ModalBottomSheet(onDismissRequest = { showPages = false }) {
            var onlyMarked by remember { mutableStateOf(false) }
            FilterChip(onlyMarked, { onlyMarked = !onlyMarked }, { Text("Bookmarked only") }, Modifier.padding(horizontal = 16.dp))
            val pages = if (onlyMarked) bookmarks.sorted() else (0 until ready.pageCount).toList()
            if (pages.isEmpty()) Text("No bookmarks yet", Modifier.padding(16.dp))
            LazyVerticalGrid(
                GridCells.Adaptive(96.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(pages, key = { it }) { page ->
                    Column(Modifier.clickable { jump(page) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        PdfPage(model, page, 240)
                        Text("${page + 1}")
                    }
                }
            }
        }
        if (drawMode) DrawToolbar(pen, { pen = it }, history.canUndo, history.canRedo, model::undo, model::redo, { signing = true }) { drawMode = false }
        Box(Modifier.weight(1f)) {
        when (val s = state) {
            ReaderState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            is ReaderState.Failed -> Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) { Text(s.message) }
            is ReaderState.Ready -> {
                var zoom by remember { mutableFloatStateOf(1f) }
                val wideX = rememberScrollState()
                val pageX = remember { mutableMapOf<Int, ScrollState>() }
                val pageY = remember { mutableMapOf<Int, ScrollState>() }
                // Scroll targets waiting for the resized content to be laid out; -1 means none.
                val pending = remember { floatArrayOf(-1f, -1f) }
                // While pinching only this GPU transform changes; layout is updated once at the end.
                var preview by remember { mutableFloatStateOf(1f) }
                var shift by remember { mutableStateOf(Offset.Zero) }
                val committing = remember { booleanArrayOf(false) }
                val previewLayer = Modifier.graphicsLayer {
                    scaleX = preview
                    scaleY = preview
                    translationX = shift.x
                    translationY = shift.y
                    transformOrigin = TransformOrigin(0f, 0f)
                }
                fun scrollX() = if (single) pageX[pager.currentPage] else wideX
                fun applyPending() {
                    val x = scrollX()
                    if (x != null && pending[0] >= 0) { x.dispatchRawDelta(pending[0] - x.value); pending[0] = -1f }
                    val y = if (single) pageY[pager.currentPage] else null
                    if (y != null && pending[1] >= 0) { y.dispatchRawDelta(pending[1] - y.value); pending[1] = -1f }
                    if (committing[0]) {
                        committing[0] = false
                        preview = 1f
                        shift = Offset.Zero
                    }
                }
                // Keeps the content under `from` below the fingers, now at `to`.
                fun zoomTo(target: Float, from: Offset, to: Offset) {
                    var next = target.coerceIn(1f, 4f)
                    // A tiny change would not trigger a new layout, so treat it as a pure pan.
                    if (kotlin.math.abs(next / zoom - 1f) < 0.01f) next = zoom
                    val factor = next / zoom
                    zoom = next
                    scrollX()?.let {
                        val base = if (pending[0] >= 0) pending[0] else it.value.toFloat()
                        pending[0] = ((base + from.x) * factor - to.x).coerceAtLeast(0f)
                    }
                    if (single) pageY[pager.currentPage]?.let {
                        val base = if (pending[1] >= 0) pending[1] else it.value.toFloat()
                        pending[1] = ((base + from.y) * factor - to.y).coerceAtLeast(0f)
                    } else list.requestScrollToItem(
                        list.firstVisibleItemIndex,
                        ((list.firstVisibleItemScrollOffset + from.y) * factor - to.y).roundToInt()
                    )
                    if (factor == 1f) applyPending() // no new layout will happen
                }
                BoxWithConstraints(
                    Modifier.fillMaxSize().clipToBounds()
                        .pointerInput(Unit) { detectTapGestures(onTap = { fullScreen = false }, onDoubleTap = { if (!drawMode) zoomTo(if (zoom > 1f) 1f else 2f, it, it) }) }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var pinching = false
                                var scale = 1f
                                var anchor = Offset.Zero
                                var focus = Offset.Zero
                                do {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.changes.count { it.pressed } > 1) {
                                        val from = event.calculateCentroid(useCurrent = false)
                                        val to = event.calculateCentroid(useCurrent = true)
                                        if (from.isSpecified && to.isSpecified) {
                                            if (!pinching) {
                                                pinching = true
                                                anchor = from
                                                focus = from
                                            }
                                            scale = (scale * event.calculateZoom()).coerceIn(1f / zoom, 4f / zoom)
                                            focus += to - from
                                            preview = scale
                                            shift = focus - anchor * scale
                                        }
                                    }
                                    // Also swallow the finger left down, so it cannot scroll and cause a jump.
                                    if (pinching) event.changes.forEach { it.consume() }
                                } while (event.changes.any { it.pressed })
                                if (pinching) {
                                    committing[0] = true
                                    zoomTo(zoom * scale, anchor, focus)
                                }
                            }
                        }
                ) {
                    val viewportWidth = maxWidth
                    // Sharper bitmap when zoomed, in steps, capped to limit memory.
                    val pixels = (constraints.maxWidth * if (zoom > 1.25f) 2 else 1).coerceAtMost(2048)
                    val viewportHeight = maxHeight
                    if (single) HorizontalPager(pager, Modifier.fillMaxSize().then(previewLayer), pageSpacing = 8.dp, userScrollEnabled = !drawMode) { page ->
                        val x = pageX.getOrPut(page) { ScrollState(0) }
                        val y = pageY.getOrPut(page) { ScrollState(0) }
                        Box(Modifier.fillMaxSize().horizontalScroll(x, !drawMode).verticalScroll(y, !drawMode)) {
                            Box(
                                Modifier.width(viewportWidth * zoom)
                                    .onGloballyPositioned { applyPending() }
                                    .then(if (fitPage) Modifier.height(viewportHeight * zoom) else Modifier.heightIn(min = viewportHeight)),
                                Alignment.Center
                            ) { PdfPage(model, page, pixels, rotation, fitPage, marks[page].orEmpty(), strokes[page].orEmpty(), if (drawMode) pen else null, { reading = it }) { path, aspect -> handlePath(page, path, aspect) } }
                        }
                    } else Box(previewLayer.horizontalScroll(wideX, !drawMode)) {
                        LazyColumn(
                            Modifier.width(viewportWidth * zoom).fillMaxHeight().onGloballyPositioned { applyPending() },
                            state = list,
                            userScrollEnabled = !drawMode,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(s.pageCount) {
                                PdfPage(model, it, pixels, rotation, false, marks[it].orEmpty(), strokes[it].orEmpty(), if (drawMode) pen else null, { reading = it }) { path, aspect -> handlePath(it, path, aspect) }
                            }
                        }
                    }
                }
            }
        }
        }
        if (ready != null && !fullScreen && !drawMode) Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            val current = if (single) pager.currentPage else list.firstVisibleItemIndex
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                BarAction(Icons.Filled.Search, "Search") { showSearch = true }
                BarAction(Icons.AutoMirrored.Filled.List, "Pages") { showPages = true }
                BarAction(
                    if (current in bookmarks) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Bookmark"
                ) { model.toggleBookmark(current) }
                BarAction(Icons.Filled.Edit, "Draw") { drawMode = true }
                    Box {
                        BarAction(Icons.Filled.MoreVert, "More") { menu = true }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            val item: @Composable (String, () -> Unit) -> Unit = { label, action ->
                                DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; action() })
                            }
                            if (history.strokes.isNotEmpty()) item("Save PDF copy") {
                                val base = ready.name.removeSuffix(".pdf").removeSuffix(".PDF")
                                runCatching { saver.launch("$base-annotated.pdf") }
                            }
                            item("Share") { runCatching { sharePdf(context, model.documentUri, ready.name) } }
                            item("Print") { runCatching { printPdf(context, model.documentUri, ready.name, ready.pageCount) } }
                            item(if (single) "Continuous scroll" else "Single page") {
                                single = !single
                                model.singlePage = single
                                scope.launch { if (single) pager.scrollToPage(current) else list.scrollToItem(current) }
                            }
                            if (single) item(if (fitPage) "Fit width" else "Fit page") { fitPage = !fitPage }
                            item("Rotate view") { rotation = (rotation + 90) % 360 }
                            item("Full screen") { fullScreen = true }
                            item("Document info") { showInfo = true }
                        }
                    }
            }
        }
    }
}

private data class Draft(val existing: Stroke?, val item: Stroke)

@Composable
private fun BarAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null)
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun TextDialog(draft: Draft, onSave: (String) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var text by remember(draft) { mutableStateOf(draft.item.text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (draft.item.note) "Note" else "Text box") },
        text = { OutlinedTextField(text, { text = it }, minLines = 3, maxLines = 8) },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onSave(text.trimEnd()) }) { Text("Save") } },
        dismissButton = {
            Row {
                if (draft.existing != null) TextButton(onClick = onDelete) { Text("Delete") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
private fun SearchPanel(model: ReaderViewModel, onJump: (Int) -> Unit) {
    val result by model.searchState.collectAsState()
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search in PDF") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { model.search(query) })
        )
        TextButton(onClick = { query = ""; model.clearSearch() }) { Text("Clear search") }
        if (result.running) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
        result.message?.let { Text(it, Modifier.padding(vertical = 8.dp)) }
        LazyColumn(Modifier.fillMaxWidth()) {
            items(result.hits.size) { index ->
                val hit = result.hits[index]
                ListItem(
                    headlineContent = { Text("Page ${hit.page + 1}") },
                    supportingContent = { Text(hit.snippet) },
                    modifier = Modifier.clickable { onJump(hit.page) }
                )
            }
        }
    }
}

@Composable
private fun JumpDialog(pageCount: Int, onJump: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val page = text.toIntOrNull()?.takeIf { it in 1..pageCount }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Go to page") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("1 to $pageCount") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        },
        confirmButton = { TextButton(enabled = page != null, onClick = { page?.let { onJump(it - 1) } }) { Text("Go") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PdfPage(model: ReaderViewModel, index: Int, width: Int, rotation: Int = 0, fitPage: Boolean = false, marks: List<MatchBox> = emptyList(),
    ink: List<Stroke> = emptyList(), pen: Pen? = null, onNote: (Stroke) -> Unit = {}, onPath: (List<Point>, Float) -> Unit = { _, _ -> }) {
    var live by remember { mutableStateOf(emptyList<Point>()) }
    val finish by rememberUpdatedState(onPath)
    val openNote by rememberUpdatedState(onNote)
    var bitmap by remember(index) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(index) { mutableStateOf(false) }
    LaunchedEffect(index, width) {
        val result = model.page(index, width)
        if (result != null) bitmap = result
        failed = bitmap == null
    }
    val image = remember(bitmap, rotation) {
        bitmap?.let {
            if (rotation == 0) it
            else Bitmap.createBitmap(it, 0, 0, it.width, it.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
        }
    }
    if (image != null) {
        Image(
            image.asImageBitmap(), "Page ${index + 1}",
            (if (fitPage) Modifier.fillMaxSize() else Modifier.fillMaxWidth()).drawWithContent {
                drawContent()
                val scale = minOf(size.width / image.width, size.height / image.height)
                val width = image.width * scale
                val height = image.height * scale
                val x = (size.width - width) / 2
                val y = (size.height - height) / 2
                marks.forEach {
                    val box = it.rotated(rotation)
                    drawRect(
                        Color.Yellow.copy(alpha = 0.4f),
                        Offset(x + box.left * width, y + box.top * height),
                        Size((box.right - box.left) * width, (box.bottom - box.top) * height)
                    )
                }
                val pageWidth = if (rotation % 180 == 0) width else height
                val shape = pen?.tool?.shape
                val preview = if (pen != null && live.isNotEmpty() &&
                    (shape != null || pen.tool == Tool.PEN || pen.tool == Tool.HIGHLIGHTER)
                ) {
                    val aspect = if (rotation % 180 == 0) height / width else width / height
                    val points = if (shape == null) live else shapePoints(shape, live.first(), live.last(), aspect)
                    listOf(Stroke(index, pen.color.toArgb(), pen.strokeWidth, points))
                } else emptyList()
                (ink + preview).forEach { stroke ->
                    val points = stroke.points.map {
                        val p = it.rotated(rotation)
                        Offset(x + p.x * width, y + p.y * height)
                    }
                    val thickness = stroke.width * pageWidth
                    if (stroke.note) {
                        val side = thickness
                        val corner = points[0] - Offset(side / 2, side / 2)
                        drawRect(Color(stroke.color), corner, Size(side, side))
                        for (line in 1..3) drawLine(
                            Color.White, corner + Offset(side * 0.2f, side * 0.25f * line),
                            corner + Offset(side * 0.8f, side * 0.25f * line), side * 0.08f
                        )
                    } else if (stroke.text.isNotEmpty()) drawIntoCanvas { canvas ->
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = stroke.color; textSize = thickness }
                        val native = canvas.nativeCanvas
                        native.save()
                        native.rotate(rotation.toFloat(), points[0].x, points[0].y)
                        stroke.text.lines().forEachIndexed { i, line ->
                            native.drawText(line, points[0].x, points[0].y + thickness * (1f + i * 1.2f), paint)
                        }
                        native.restore()
                    } else if (points.size == 1) drawCircle(Color(stroke.color), thickness / 2, points[0])
                    else if (points.size > 1) {
                        val path = Path().apply {
                            moveTo(points[0].x, points[0].y)
                            points.drop(1).forEach { lineTo(it.x, it.y) }
                        }
                        drawPath(path, Color(stroke.color), style = LineStyle(thickness, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
            }.then(if (pen == null) Modifier.pointerInput(ink, rotation, image) {
                // While reading, only a tap on a note is taken; other touches pass through.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                    val scale = minOf(size.width.toFloat() / image.width, size.height.toFloat() / image.height)
                    val width = image.width * scale
                    val height = image.height * scale
                    val tap = Point(
                        (up.position.x - (size.width - width) / 2) / width,
                        (up.position.y - (size.height - height) / 2) / height
                    ).rotated(-rotation)
                    val aspect = if (rotation % 180 == 0) height / width else width / height
                    ink.lastOrNull { it.note && it.touches(listOf(tap), 0.015f, aspect) }?.let {
                        up.consume()
                        openNote(it)
                    }
                }
            } else Modifier.pointerInput(pen, rotation, image) {
                val scale = minOf(size.width.toFloat() / image.width, size.height.toFloat() / image.height)
                val width = image.width * scale
                val height = image.height * scale
                val aspect = if (rotation % 180 == 0) height / width else width / height
                fun toPage(position: Offset) = Point(
                    ((position.x - (size.width - width) / 2) / width).coerceIn(0f, 1f),
                    ((position.y - (size.height - height) / 2) / height).coerceIn(0f, 1f)
                ).rotated(-rotation)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var path = listOf(toPage(down.position))
                    live = path
                    var cancelled = false
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.size > 1) cancelled = true
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (!cancelled) {
                            path = path + toPage(change.position)
                            live = path
                            change.consume()
                        }
                    }
                    if (!cancelled) finish(path, aspect)
                    live = emptyList()
                }
            }),
            contentScale = if (fitPage) ContentScale.Fit else ContentScale.FillWidth
        )
    } else {
        Box(Modifier.fillMaxWidth().aspectRatio(0.707f).background(Color.White), Alignment.Center) {
            if (failed) Text("Could not render page ${index + 1}", color = Color.Black) else CircularProgressIndicator()
        }
    }
}
