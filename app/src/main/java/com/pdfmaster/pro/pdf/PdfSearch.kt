package com.pdfmaster.pro.pdf

import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.InputStream

data class SearchHit(val page: Int, val snippet: String, val boxes: List<Box> = emptyList())

/** Collects each character of a page together with where it is drawn. */
private class PositionStripper : PDFTextStripper() {
    val text = StringBuilder()
    val boxes = ArrayList<Box?>()
    var pageWidth = 1f
    var pageHeight = 1f
    var upright = true

    fun reset() { text.setLength(0); boxes.clear() }

    private fun add(c: Char, box: Box?) {
        val value = if (c.isWhitespace()) ' ' else c
        if (value == ' ' && text.endsWith(' ')) return
        text.append(value)
        boxes.add(box)
    }

    override fun writeString(string: String, positions: MutableList<TextPosition>) {
        for (p in positions) {
            val size = p.fontSizeInPt
            // Rotated pages or rotated text are still found, but not highlighted.
            val box = if (upright && p.dir == 0f) Box(
                p.xDirAdj / pageWidth, (p.yDirAdj - size * 0.8f) / pageHeight,
                (p.xDirAdj + p.widthDirAdj) / pageWidth, (p.yDirAdj + size * 0.2f) / pageHeight
            ) else null
            p.unicode.forEach { add(it, box) }
        }
    }

    override fun writeWordSeparator() = add(' ', null)
    override fun writeLineSeparator() = add(' ', null)
}

fun snippetFor(text: String, query: String): String? {
    val flat = text.replace(Regex("\\s+"), " ")
    val at = flat.indexOf(query, ignoreCase = true)
    if (at < 0) return null
    return flat.substring((at - 40).coerceAtLeast(0), (at + query.length + 40).coerceAtMost(flat.length)).trim()
}

/** Reads one page at a time. Returns false if no page has any text (for example a scan). */
fun searchPdf(input: InputStream, query: String, checkActive: () -> Unit, onHit: (SearchHit) -> Unit): Boolean =
    PDDocument.load(input, MemoryUsageSetting.setupTempFileOnly()).use { document ->
        val stripper = PositionStripper()
        val wanted = query.replace(Regex("\\s+"), " ")
        var hasText = false
        for (page in 0 until document.numberOfPages) {
            checkActive()
            stripper.startPage = page + 1
            stripper.endPage = page + 1
            val info = document.getPage(page)
            stripper.pageWidth = info.cropBox.width
            stripper.pageHeight = info.cropBox.height
            stripper.upright = info.rotation % 360 == 0
            stripper.reset()
            stripper.getText(document)
            val text = stripper.text.toString()
            if (text.isNotBlank()) hasText = true
            snippetFor(text, wanted)?.let {
                onHit(SearchHit(page, it, matchBoxes(text, stripper.boxes, wanted)))
            }
        }
        hasText
    }
