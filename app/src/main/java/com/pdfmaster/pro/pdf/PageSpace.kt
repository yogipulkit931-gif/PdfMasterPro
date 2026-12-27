package com.pdfmaster.pro.pdf

/**
 * Maps the page as displayed (origin bottom left, in points) to PDF user space.
 * x0, y0, w, h describe the crop box; rotation is the page's own /Rotate.
 * Returns a, b, c, d, e, f of a PDF transformation matrix.
 */
fun displayMatrix(rotation: Int, x0: Float, y0: Float, w: Float, h: Float): FloatArray =
    when ((rotation % 360 + 360) % 360) {
        90 -> floatArrayOf(0f, 1f, -1f, 0f, x0 + w, y0)
        180 -> floatArrayOf(-1f, 0f, 0f, -1f, x0 + w, y0 + h)
        270 -> floatArrayOf(0f, -1f, 1f, 0f, x0, y0 + h)
        else -> floatArrayOf(1f, 0f, 0f, 1f, x0, y0)
    }
