package com.pdfmaster.pro

import com.pdfmaster.pro.reader.formatSize
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatSizeTest {
    @Test fun formatsUnits() {
        assertEquals("Unknown", formatSize(-1))
        assertEquals("512 B", formatSize(512))
        assertEquals("1.5 KB", formatSize(1536))
        assertEquals("2.0 MB", formatSize(2L * 1024 * 1024))
    }
}
