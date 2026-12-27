package com.pdfmaster.pro

import com.pdfmaster.pro.pdf.moved
import com.pdfmaster.pro.pdf.parseRanges
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageToolsTest {
    @Test fun readsRanges() {
        assertEquals(listOf(0..2, 4..4), parseRanges("1-3, 5", 5))
        assertNull(parseRanges("3-1", 5))
        assertNull(parseRanges("6", 5))
        assertNull(parseRanges("abc", 5))
    }

    @Test fun movesItem() {
        assertEquals(listOf("b", "a"), listOf("a", "b").moved(1, 0))
    }
}
