package com.pdfmaster.pro.pdf

/** Position on a page as fractions (0..1) from the top left. */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun rotated(degrees: Int): Box = when (degrees) {
        90 -> Box(1 - bottom, left, 1 - top, right)
        180 -> Box(1 - right, 1 - bottom, 1 - left, 1 - top)
        270 -> Box(top, 1 - right, bottom, 1 - left)
        else -> this
    }
}

/** boxes[i] belongs to text[i]. Returns one box per matched line part. */
fun matchBoxes(text: String, boxes: List<Box?>, query: String): List<Box> {
    if (query.isEmpty()) return emptyList()
    val result = mutableListOf<Box>()
    var at = text.indexOf(query, ignoreCase = true)
    while (at >= 0) {
        var current: Box? = null
        for (i in at until at + query.length) {
            val next = boxes.getOrNull(i) ?: continue
            val last = current
            current = if (last == null) next
            else if (next.top < last.bottom && next.bottom > last.top) Box(
                minOf(last.left, next.left), minOf(last.top, next.top),
                maxOf(last.right, next.right), maxOf(last.bottom, next.bottom)
            ) else next.also { result.add(last) }
        }
        current?.let { result.add(it) }
        at = text.indexOf(query, at + query.length, ignoreCase = true)
    }
    return result
}
