package com.pdfmaster.pro.annotations

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class Shape { RECTANGLE, OVAL, LINE, ARROW }

/** Shapes are stored as ordinary ink, so erase, undo, zoom and rotate work unchanged. aspect = page height / width. */
fun shapePoints(shape: Shape, a: Point, b: Point, aspect: Float): List<Point> = when (shape) {
    Shape.RECTANGLE -> listOf(a, Point(b.x, a.y), b, Point(a.x, b.y), a)
    Shape.OVAL -> (0..48).map {
        val angle = it * 2 * Math.PI.toFloat() / 48
        Point((a.x + b.x) / 2 + (b.x - a.x) / 2 * cos(angle), (a.y + b.y) / 2 + (b.y - a.y) / 2 * sin(angle))
    }
    Shape.LINE -> listOf(a, b)
    Shape.ARROW -> {
        val dx = b.x - a.x
        val dy = (b.y - a.y) * aspect
        val angle = atan2(dy, dx)
        val head = minOf(0.04f, hypot(dx, dy) * 0.4f)
        fun side(turn: Float) = Point(b.x - head * cos(angle + turn), b.y - head * sin(angle + turn) / aspect)
        listOf(a, b, side(0.5f), b, side(-0.5f))
    }
}

/** A signature is a list of lines with x in 0..1 and y in the same unit. */
fun normalizeSignature(lines: List<List<Point>>): List<List<Point>> {
    val all = lines.flatten()
    if (all.isEmpty()) return emptyList()
    val left = all.minOf { it.x }
    val top = all.minOf { it.y }
    // The height limit keeps a tall scribble from becoming huge.
    val size = maxOf(all.maxOf { it.x } - left, (all.maxOf { it.y } - top) * 2, 1f)
    return lines.map { line -> line.map { Point((it.x - left) / size, (it.y - top) / size) } }
}

fun placeSignature(lines: List<List<Point>>, at: Point, aspect: Float, width: Float = 0.3f): List<List<Point>> {
    val height = (lines.flatten().maxOfOrNull { it.y } ?: 0f) * width / aspect
    val x = at.x.coerceIn(0f, 1f - width)
    val y = at.y.coerceIn(0f, (1f - height).coerceAtLeast(0f))
    return lines.map { line -> line.map { Point(x + it.x * width, y + it.y * width / aspect) } }
}

fun encodeSignature(lines: List<List<Point>>): String =
    lines.joinToString(";") { line -> line.joinToString(" ") { "${it.x},${it.y}" } }

fun decodeSignature(text: String): List<List<Point>> = runCatching {
    text.split(";").filter { it.isNotBlank() }.map { line ->
        line.split(" ").map { val (x, y) = it.split(","); Point(x.toFloat(), y.toFloat()) }
    }
}.getOrDefault(emptyList())
