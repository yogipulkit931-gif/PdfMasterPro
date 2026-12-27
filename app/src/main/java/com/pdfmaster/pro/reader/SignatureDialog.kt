package com.pdfmaster.pro.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.pdfmaster.pro.annotations.Point
import com.pdfmaster.pro.annotations.normalizeSignature

@Composable
fun SignatureDialog(onSave: (List<List<Point>>) -> Unit, onDismiss: () -> Unit) {
    var lines by remember { mutableStateOf(emptyList<List<Point>>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Draw your signature") },
        text = {
            Canvas(
                Modifier.fillMaxWidth().height(180.dp).background(Color.White).clipToBounds().pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        lines = lines + listOf(listOf(Point(down.position.x, down.position.y)))
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            val point = Point(change.position.x, change.position.y)
                            lines = lines.dropLast(1) + listOf(lines.last() + point)
                        }
                    }
                }
            ) {
                lines.forEach { line ->
                    line.indices.forEach { i ->
                        val a = line[i]
                        val b = line.getOrElse(i + 1) { a }
                        drawLine(Color.Black, Offset(a.x, a.y), Offset(b.x, b.y), 6f, StrokeCap.Round)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = lines.isNotEmpty(), onClick = { onSave(normalizeSignature(lines)) }) { Text("Save") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { lines = emptyList() }) { Text("Clear") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
