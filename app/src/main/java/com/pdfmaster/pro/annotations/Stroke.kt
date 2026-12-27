package com.pdfmaster.pro.annotations

import kotlin.math.hypot

/** Fractions (0..1) of the unrotated page, so strokes stay put at any zoom. */
data class Point(val x: Float, val y: Float) {
    fun rotated(degrees: Int): Point = when ((degrees + 360) % 360) {
        90 -> Point(1 - y, x)
        180 -> Point(1 - x, 1 - y)
        270 -> Point(y, 1 - x)
        else -> this
    }
}

/** width is a fraction of the page width. */
data class Stroke(val page: Int, val color: Int, val width: Float, val points: List<Point>)

/** aspect is page height / width. */
fun Stroke.touches(path: List<Point>, radius: Float, aspect: Float): Boolean =
    path.any { p ->
        points.indices.any { i ->
            val a = points[i]
            val b = points.getOrElse(i + 1) { a }
            val dx = b.x - a.x
            val dy = (b.y - a.y) * aspect
            val px = p.x - a.x
            val py = (p.y - a.y) * aspect
            val length = dx * dx + dy * dy
            val t = if (length == 0f) 0f else ((px * dx + py * dy) / length).coerceIn(0f, 1f)
            hypot(px - t * dx, py - t * dy) <= radius + width / 2
        }
    }

data class History(
    val strokes: List<Stroke> = emptyList(),
    private val past: List<List<Stroke>> = emptyList(),
    private val future: List<List<Stroke>> = emptyList()
) {
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    fun change(next: List<Stroke>) =
        if (next == strokes) this else History(next, (past + listOf(strokes)).takeLast(50))

    fun undo() = if (canUndo) History(past.last(), past.dropLast(1), future + listOf(strokes)) else this
    fun redo() = if (canRedo) History(future.last(), past + listOf(strokes), future.dropLast(1)) else this
}
