package com.pdfmaster.pro

import com.pdfmaster.pro.pdf.displayMatrix
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class PageSpaceTest {
    @Test fun quarterTurnPutsDisplayTopLeftAtPageBottomLeft() {
        // Page 100 x 200, shown rotated 90: display is 200 x 100, its top left is (0, 100).
        val m = displayMatrix(90, 0f, 0f, 100f, 200f)
        val corner = floatArrayOf(m[2] * 100f + m[4], m[3] * 100f + m[5])
        assertArrayEquals(floatArrayOf(0f, 0f), corner, 0.001f)
    }
}
