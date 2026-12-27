package com.pdfmaster.pro.pdf

import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.InputStream

data class SearchHit(val page: Int, val snippet: String)

fun snippetFor(text: String, query: String): String? {
    val flat = text.replace(Regex("\\s+"), " ")
    val at = flat.indexOf(query, ignoreCase = true)
    if (at < 0) return null
    return flat.substring((at - 40).coerceAtLeast(0), (at + query.length + 40).coerceAtMost(flat.length)).trim()
}

/** Reads one page at a time. Returns false if no page has any text (for example a scan). */
fun searchPdf(input: InputStream, query: String, checkActive: () -> Unit, onHit: (SearchHit) -> Unit): Boolean =
    PDDocument.load(input, MemoryUsageSetting.setupTempFileOnly()).use { document ->
        val stripper = PDFTextStripper()
        var hasText = false
        for (page in 0 until document.numberOfPages) {
            checkActive()
            stripper.startPage = page + 1
            stripper.endPage = page + 1
            val text = stripper.getText(document)
            if (text.isNotBlank()) hasText = true
            snippetFor(text, query)?.let { onHit(SearchHit(page, it)) }
        }
        hasText
    }
