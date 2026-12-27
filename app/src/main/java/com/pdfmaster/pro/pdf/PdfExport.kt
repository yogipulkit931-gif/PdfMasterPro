package com.pdfmaster.pro.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.pdfmaster.pro.annotations.Stroke
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.InputStream

class RestrictedPdfException : Exception()

/** Writes a copy of the PDF with the annotations drawn on it. The input is only read. */
fun exportAnnotated(input: InputStream, strokes: List<Stroke>, output: File) {
    PDDocument.load(input, MemoryUsageSetting.setupTempFileOnly()).use { document ->
        if (document.isEncrypted) throw RestrictedPdfException()
        strokes.groupBy { it.page }.forEach { (index, items) ->
            if (index < document.numberOfPages) drawPage(document, document.getPage(index), items)
        }
        document.save(output)
    }
}

private fun drawPage(document: PDDocument, page: PDPage, items: List<Stroke>) {
    val crop = page.cropBox
    val m = displayMatrix(page.rotation, crop.lowerLeftX, crop.lowerLeftY, crop.width, crop.height)
    val sideways = page.rotation % 180 != 0
    val width = if (sideways) crop.height else crop.width
    val height = if (sideways) crop.width else crop.height
    val notes = mutableListOf<PDAnnotationText>()

    PDPageContentStream(document, page, PDPageContentStream.AppendMode.APPEND, true, true).use { out ->
        out.transform(Matrix(m[0], m[1], m[2], m[3], m[4], m[5]))
        items.forEach { item ->
            val r = item.color shr 16 and 255
            val g = item.color shr 8 and 255
            val b = item.color and 255
            val alpha = (item.color ushr 24) / 255f
            val size = item.width * width
            val x = item.points[0].x * width
            val y = (1 - item.points[0].y) * height
            out.saveGraphicsState()
            val state = PDExtendedGraphicsState()
            state.setStrokingAlphaConstant(alpha)
            state.setNonStrokingAlphaConstant(alpha)
            out.setGraphicsStateParameters(state)
            if (item.note) {
                out.setNonStrokingColor(r, g, b)
                out.addRect(x - size / 2, y - size / 2, size, size)
                out.fill()
                out.setStrokingColor(255, 255, 255)
                out.setLineWidth(size * 0.08f)
                for (line in 1..3) {
                    val lineY = y + size / 2 - size * 0.25f * line
                    out.moveTo(x - size * 0.3f, lineY)
                    out.lineTo(x + size * 0.3f, lineY)
                    out.stroke()
                }
                // A real PDF note, so other readers can open the text.
                val cx = m[0] * x + m[2] * y + m[4]
                val cy = m[1] * x + m[3] * y + m[5]
                notes += PDAnnotationText().apply {
                    contents = item.text
                    rectangle = PDRectangle(cx - size / 2, cy - size / 2, size, size)
                }
            } else if (item.text.isNotEmpty()) {
                // Drawn as a picture by Android, so Hindi and other scripts come out correctly.
                val picture = textBitmap(item.text, size, item.color)
                val heightPoints = picture.widthPoints * picture.bitmap.height / picture.bitmap.width
                out.drawImage(
                    LosslessFactory.createFromImage(document, picture.bitmap),
                    x, y - heightPoints, picture.widthPoints, heightPoints
                )
            } else {
                out.setStrokingColor(r, g, b)
                out.setLineWidth(size)
                out.setLineCapStyle(1)
                out.setLineJoinStyle(1)
                out.moveTo(x, y)
                // A single point becomes a dot because of the round cap.
                item.points.drop(if (item.points.size == 1) 0 else 1).forEach {
                    out.lineTo(it.x * width, (1 - it.y) * height)
                }
                out.stroke()
            }
            out.restoreGraphicsState()
        }
    }
    if (notes.isNotEmpty()) {
        val all = page.annotations
        all.addAll(notes)
        page.annotations = all
    }
}

private class TextPicture(val bitmap: Bitmap, val widthPoints: Float)

/** Returns the bitmap and its width in points. */
private fun textBitmap(text: String, fontPoints: Float, color: Int): TextPicture {
    val lines = text.lines()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; textSize = fontPoints * 4 }
    val longest = lines.maxOf { paint.measureText(it) }.coerceAtLeast(1f)
    val tall = paint.textSize * (lines.size * 1.2f + 0.3f)
    // Very large boxes use fewer pixels per point.
    val shrink = minOf(1f, 2048f / maxOf(longest, tall))
    paint.textSize *= shrink
    val bitmap = Bitmap.createBitmap(
        (longest * shrink).toInt() + 2, (tall * shrink).toInt() + 1, Bitmap.Config.ARGB_8888
    )
    val canvas = Canvas(bitmap)
    lines.forEachIndexed { i, line -> canvas.drawText(line, 0f, paint.textSize * (1f + i * 1.2f), paint) }
    return TextPicture(bitmap, bitmap.width / (4 * shrink))
}
