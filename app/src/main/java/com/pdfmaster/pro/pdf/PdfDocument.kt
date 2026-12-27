package com.pdfmaster.pro.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor

/** PdfRenderer is not thread safe, so every access is locked. */
class PdfDocument(descriptor: ParcelFileDescriptor) {
    private val renderer = try { PdfRenderer(descriptor) } catch (e: Exception) { descriptor.close(); throw e }
    private var closed = false
    val pageCount = renderer.pageCount

    @Synchronized
    fun render(index: Int, width: Int, stillNeeded: () -> Boolean): Bitmap? {
        if (closed || !stillNeeded()) return null
        return renderer.openPage(index).use { page ->
            var w = width
            var h = (width.toLong() * page.height / page.width).toInt().coerceAtLeast(1)
            if (h > 4096) { w = (w.toLong() * 4096 / h).toInt().coerceAtLeast(1); h = 4096 }
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                it.eraseColor(Color.WHITE)
                page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
        }
    }

    @Synchronized
    fun close() { if (!closed) { closed = true; renderer.close() } }
}
