package com.pdfmaster.pro.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pdfmaster.pro.annotations.Shape

enum class Tool(val shape: Shape? = null) {
    PEN, HIGHLIGHTER, ERASER, NOTE, TEXT,
    RECTANGLE(Shape.RECTANGLE), OVAL(Shape.OVAL), LINE(Shape.LINE), ARROW(Shape.ARROW), SIGN
}

data class Pen(val tool: Tool = Tool.PEN, val rgb: Color = Color.Red, val width: Float = 0.005f) {
    val color get() = if (tool == Tool.HIGHLIGHTER) rgb.copy(alpha = 0.35f) else rgb
    val strokeWidth get() = when (tool) {
        Tool.HIGHLIGHTER -> width * 5
        Tool.TEXT -> width * 6
        Tool.NOTE -> 0.045f
        else -> width
    }
}

@Composable
fun DrawToolbar(
    pen: Pen, onPen: (Pen) -> Unit, canUndo: Boolean, canRedo: Boolean,
    onUndo: () -> Unit, onRedo: () -> Unit, onNewSignature: () -> Unit, onDone: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 5.dp
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ANNOTATE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold)
                    Text("Drawing tools", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onDone) { Text("Done") }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Tool.entries.forEach { tool ->
                    FilterChip(
                        selected = pen.tool == tool,
                        onClick = { onPen(pen.copy(tool = tool)) },
                        label = { Text(tool.name.lowercase().replaceFirstChar { it.uppercase() }) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(Color.Black, Color.Red, Color.Blue, Color(0xFF16834A), Color(0xFFFFC928)).forEach { color ->
                    Box(
                        Modifier.size(25.dp).background(color, CircleShape)
                            .border(if (pen.rgb == color) 3.dp else 1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable { onPen(pen.copy(rgb = color)) }
                    )
                }
                Slider(pen.width, { onPen(pen.copy(width = it)) }, Modifier.weight(1f), valueRange = 0.002f..0.015f)
            }
            if (pen.tool == Tool.NOTE || pen.tool == Tool.TEXT) {
                Text("Tap the page to add, or tap an item to edit it", style = MaterialTheme.typography.bodySmall)
            }
            if (pen.tool == Tool.SIGN) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tap the page to place", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onNewSignature) { Text("New signature") }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onUndo, enabled = canUndo) { Text("Undo") }
                TextButton(onClick = onRedo, enabled = canRedo) { Text("Redo") }
                Spacer(Modifier.weight(1f))
                Text("Use Save PDF copy to share", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
