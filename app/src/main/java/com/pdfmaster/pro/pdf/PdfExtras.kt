package com.pdfmaster.pro.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.InputStream

private fun <T> load(input: InputStream, password: String = "", use: (PDDocument) -> T): T =
    PDDocument.load(input, password, MemoryUsageSetting.setupTempFileOnly()).use(use)

private fun <T> editable(input: InputStream, use: (PDDocument) -> T): T = load(input) {
    if (it.isEncrypted) throw RestrictedPdfException()
    use(it)
}

/** Re-encodes page pictures. Text and vector drawings are untouched. */
fun compressPdf(input: InputStream, maxSide: Int, quality: Float, output: File) = editable(input) { document ->
    document.pages.forEach { page ->
        val resources = page.resources ?: return@forEach
        resources.xObjectNames.toList().forEach { name ->
            val image = resources.getXObject(name) as? PDImageXObject
            // Pictures with transparency or masks are left alone to avoid damaging them.
            if (image != null && !image.isStencil && image.softMask == null && image.mask == null) {
                val source = image.image
                val scale = minOf(1f, maxSide.toFloat() / maxOf(source.width, source.height))
                val small = Bitmap.createScaledBitmap(
                    source, (source.width * scale).toInt().coerceAtLeast(1),
                    (source.height * scale).toInt().coerceAtLeast(1), true
                )
                resources.put(name, JPEGFactory.createFromImage(document, small, quality))
            }
        }
    }
    document.save(output)
}

private fun overlay(document: PDDocument, page: PDPage, draw: (PDPageContentStream, Float, Float) -> Unit) {
    val crop = page.cropBox
    val m = displayMatrix(page.rotation, crop.lowerLeftX, crop.lowerLeftY, crop.width, crop.height)
    val sideways = page.rotation % 180 != 0
    PDPageContentStream(document, page, PDPageContentStream.AppendMode.APPEND, true, true).use {
        it.transform(Matrix(m[0], m[1], m[2], m[3], m[4], m[5]))
        draw(it, if (sideways) crop.height else crop.width, if (sideways) crop.width else crop.height)
    }
}

/** The text is drawn as a picture so any script works. */
fun watermarkPdf(input: InputStream, text: String, output: File) = editable(input) { document ->
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 120f; color = 0x50808080 }
    val bitmap = Bitmap.createBitmap(
        paint.measureText(text).toInt().coerceIn(1, 4000), 160, Bitmap.Config.ARGB_8888
    )
    Canvas(bitmap).drawText(text, 0f, 120f, paint)
    val picture = LosslessFactory.createFromImage(document, bitmap)
    document.pages.forEach { page ->
        overlay(document, page) { out, width, height ->
            val w = width * 0.8f
            val h = w * bitmap.height / bitmap.width
            out.transform(Matrix.getRotateInstance(Math.PI / 4, width / 2, height / 2))
            out.drawImage(picture, -w / 2, -h / 2, w, h)
        }
    }
    document.save(output)
}

fun numberPages(input: InputStream, output: File) = editable(input) { document ->
    val total = document.numberOfPages
    document.pages.forEachIndexed { index, page ->
        val label = "${index + 1} / $total"
        overlay(document, page) { out, width, _ ->
            out.beginText()
            out.setFont(PDType1Font.HELVETICA, 11f)
            out.newLineAtOffset((width - PDType1Font.HELVETICA.getStringWidth(label) * 0.011f) / 2, 20f)
            out.showText(label)
            out.endText()
        }
    }
    document.save(output)
}

fun protectPdf(input: InputStream, password: String, output: File) = editable(input) { document ->
    val policy = StandardProtectionPolicy(password, password, AccessPermission())
    policy.setEncryptionKeyLength(256)
    document.protect(policy)
    document.save(output)
}

/** Needs the correct password; it does not bypass protection. */
fun unlockPdf(input: InputStream, password: String, output: File) = load(input, password) { document ->
    if (!document.currentAccessPermission.isOwnerPermission) throw RestrictedPdfException()
    document.isAllSecurityToBeRemoved = true
    document.save(output)
}

fun extractText(input: InputStream, output: File) = editable(input) {
    output.writeText(PDFTextStripper().getText(it))
}

fun blankPdf(output: File) = PDDocument().use {
    it.addPage(PDPage(PDRectangle.A4))
    it.save(output)
}
