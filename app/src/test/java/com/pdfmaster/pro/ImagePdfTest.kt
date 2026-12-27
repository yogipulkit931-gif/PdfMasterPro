package com.pdfmaster.pro

import com.pdfmaster.pro.pdf.fitRect
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class ImagePdfTest {
    @Test fun centresPictureInsideMargins() {
        assertArrayEquals(floatArrayOf(10f, 60f, 80f, 80f), fitRect(100f, 200f, 50f, 50f, 10f), 0.001f)
    }
}
