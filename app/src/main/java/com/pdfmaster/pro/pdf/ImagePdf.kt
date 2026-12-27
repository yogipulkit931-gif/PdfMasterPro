package com.pdfmaster.pro.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import java.io.File
import java.io.InputStream

/** Sizes in points. FIT makes the page match the picture. */
enum class PageSize(val label: String, val width: Float, val height: Float) {
    A4("A4", 595f, 842f), LETTER("Letter", 612f, 792f), FIT("Image size", 0f, 0f)
}

/** x, y, width, height of the picture, centred inside the margins. */
fun fitRect(pageW: Float, pageH: Float, imageW: Float, imageH: Float, margin: Float): FloatArray {
    val scale = minOf((pageW - 2 * margin) / imageW, (pageH - 2 * margin) / imageH)
    val w = imageW * scale
    val h = imageH * scale
    return floatArrayOf((pageW - w) / 2, (pageH - h) / 2, w, h)
}

// Downsamples large photos, applies the camera rotation and puts transparency on white.
private fun loadImage(open: () -> InputStream): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open().use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2400) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val raw = checkNotNull(open().use { BitmapFactory.decodeStream(it, null, options) })
    val orientation = runCatching {
        open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }
    }.getOrDefault(1)
    val turn = Matrix().apply {
        when (orientation) {
            2 -> postScale(-1f, 1f)
            3 -> postRotate(180f)
            4 -> postScale(1f, -1f)
            5 -> { postRotate(90f); postScale(-1f, 1f) }
            6 -> postRotate(90f)
            7 -> { postRotate(270f); postScale(-1f, 1f) }
            8 -> postRotate(270f)
        }
    }
    val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, turn, true)
    val result = Bitmap.createBitmap(upright.width, upright.height, Bitmap.Config.ARGB_8888)
    Canvas(result).apply { drawColor(Color.WHITE); drawBitmap(upright, 0f, 0f, null) }
    return result
}

fun imagesToPdf(images: List<() -> InputStream>, size: PageSize, margin: Float, output: File) {
    PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { document ->
        images.forEach { open ->
            val bitmap = loadImage(open)
            var pageW = size.width
            var pageH = size.height
            if (size == PageSize.FIT) {
                pageW = bitmap.width * 72f / 150 + 2 * margin
                pageH = bitmap.height * 72f / 150 + 2 * margin
            } else if (bitmap.width > bitmap.height) {
                pageW = size.height
                pageH = size.width
            }
            val page = PDPage(PDRectangle(pageW, pageH))
            document.addPage(page)
            val picture = JPEGFactory.createFromImage(document, bitmap, 0.9f)
            val r = fitRect(pageW, pageH, bitmap.width.toFloat(), bitmap.height.toFloat(), margin)
            PDPageContentStream(document, page).use { it.drawImage(picture, r[0], r[1], r[2], r[3]) }
        }
        document.save(output)
    }
}
