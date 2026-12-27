package com.pdfmaster.pro.pdf

import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import java.io.InputStream

data class PageEdit(val source: Int, val turn: Int = 0)

/** "1-3, 5" becomes zero based ranges. Null if anything is invalid. */
fun parseRanges(text: String, pageCount: Int): List<IntRange>? {
    val parts = text.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.isEmpty()) return null
    return parts.map { part ->
        val ends = part.split("-").map { it.trim().toIntOrNull() ?: return null }
        val first = ends.first()
        val last = ends.last()
        if (ends.size > 2 || first < 1 || last > pageCount || first > last) return null
        first - 1..last - 1
    }
}

fun <T> List<T>.moved(from: Int, to: Int): List<T> =
    if (from !in indices || to !in indices) this else toMutableList().apply { add(to, removeAt(from)) }

fun mergePdfs(inputs: List<InputStream>, output: File) {
    val merger = PDFMergerUtility()
    inputs.forEach { merger.addSource(it) }
    merger.destinationFileName = output.absolutePath
    merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
}

/** Writes the chosen pages, in order, to a new file. The input is only read. */
fun writePages(input: InputStream, pages: List<PageEdit>, output: File) {
    PDDocument.load(input, MemoryUsageSetting.setupTempFileOnly()).use { document ->
        if (document.isEncrypted) throw RestrictedPdfException()
        val all = (0 until document.numberOfPages).map { document.getPage(it) }
        // Pages may inherit these from the page tree, so copy them before detaching.
        all.forEach {
            it.resources = it.resources
            it.mediaBox = it.mediaBox
            it.cropBox = it.cropBox
            it.rotation = it.rotation
        }
        for (i in all.indices.reversed()) document.removePage(i)
        pages.forEach { edit ->
            val page = all[edit.source]
            page.rotation = (page.rotation + edit.turn) % 360
            document.addPage(page)
        }
        document.save(output)
    }
}
