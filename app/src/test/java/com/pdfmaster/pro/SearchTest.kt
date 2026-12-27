package com.pdfmaster.pro

import com.pdfmaster.pro.pdf.snippetFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchTest {
    @Test fun findsIgnoringCaseAndLineBreaks() {
        assertEquals("Hello big World", snippetFor("Hello\nbig   World", "BIG world"))
        assertNull(snippetFor("Hello", "bye"))
    }
}
