package com.pdfmaster.pro.reader

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
    var restored by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ready) {
        if (ready != null) {
            if (!restored) { list.scrollToItem(ready.startPage); restored = true }
            snapshotFlow { list.firstVisibleItemIndex }.collect(model::savePage)
        }
    }
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        TopAppBar(
            title = { Text(ready?.name ?: "Reader", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = { if (ready != null) Text("${list.firstVisibleItemIndex + 1} / ${ready.pageCount}", Modifier.padding(end = 16.dp)) }
        )
        when (val s = state) {
            ReaderState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            is ReaderState.Failed -> Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) { Text(s.message) }
            is ReaderState.Ready -> {
                var zoom by remember { mutableFloatStateOf(1f) }
                BoxWithConstraints(
                    Modifier.fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { zoom = if (zoom > 1f) 1f else 2f }) }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.changes.size > 1) {
                                        zoom = (zoom * event.calculateZoom()).coerceIn(1f, 4f)
                                        event.changes.forEach { it.consume() }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                ) {
                    val viewportWidth = maxWidth
                    // Sharper bitmap when zoomed, in steps, capped to limit memory.
                    val pixels = (constraints.maxWidth * if (zoom > 1.25f) 2 else 1).coerceAtMost(2048)
                    Box(Modifier.horizontalScroll(rememberScrollState())) {
                        LazyColumn(
                            Modifier.width(viewportWidth * zoom).fillMaxHeight(),
                            state = list,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(s.pageCount) { PdfPage(model, it, pixels) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPage(model: ReaderViewModel, index: Int, width: Int) {
    var bitmap by remember(index) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(index) { mutableStateOf(false) }
    LaunchedEffect(index, width) {
        val result = model.page(index, width)
        if (result != null) bitmap = result
        failed = bitmap == null
    }
    val image = bitmap
    if (image != null) {
        Image(image.asImageBitmap(), "Page ${index + 1}", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
    } else {
        Box(Modifier.fillMaxWidth().aspectRatio(0.707f).background(Color.White), Alignment.Center) {
            if (failed) Text("Could not render page ${index + 1}", color = Color.Black) else CircularProgressIndicator()
        }
    }
}
