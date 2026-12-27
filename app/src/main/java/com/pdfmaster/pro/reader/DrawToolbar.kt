package com.pdfmaster.pro.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class Tool { PEN, HIGHLIGHTER, ERASER }

data class Pen(val tool: Tool = Tool.PEN, val rgb: Color = Color.Red, val width: Float = 0.005f) {
    val color get() = if (tool == Tool.HIGHLIGHTER) rgb.copy(alpha = 0.35f) else rgb
    val strokeWidth get() = if (tool == Tool.HIGHLIGHTER) width * 5 else width
}

@Composable
fun DrawToolbar(
    pen: Pen, onPen: (Pen) -> Unit, canUndo: Boolean, canRedo: Boolean,
    onUndo: () -> Unit, onRedo: () -> Unit, onDone: () -> Unit
) {
    Column(Modifier.padding(horizontal = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tool.entries.forEach { tool ->
                FilterChip(pen.tool == tool, { onPen(pen.copy(tool = tool)) }, { Text(tool.name.lowercase().replaceFirstChar { it.uppercase() }) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(Color.Black, Color.Red, Color.Blue, Color.Green, Color.Yellow).forEach { color ->
                Box(
                    Modifier.size(28.dp).background(color, CircleShape)
                        .border(if (pen.rgb == color) 3.dp else 1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { onPen(pen.copy(rgb = color)) }
                )
            }
            Slider(pen.width, { onPen(pen.copy(width = it)) }, Modifier.weight(1f), valueRange = 0.002f..0.015f)
        }
        Row {
            TextButton(onClick = onUndo, enabled = canUndo) { Text("Undo") }
            TextButton(onClick = onRedo, enabled = canRedo) { Text("Redo") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDone) { Text("Done") }
        }
    }
}
