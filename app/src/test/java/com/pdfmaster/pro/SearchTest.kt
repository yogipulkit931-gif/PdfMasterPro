package com.pdfmaster.pro

import com.pdfmaster.pro.pdf.Box
import com.pdfmaster.pro.pdf.matchBoxes
import com.pdfmaster.pro.pdf.snippetFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchTest {
    @Test fun mergesLettersOfAMatch() {
        val boxes = listOf(Box(0f, 0f, 0.1f, 0.1f), Box(0.1f, 0f, 0.2f, 0.1f))
        assertEquals(listOf(Box(0f, 0f, 0.2f, 0.1f)), matchBoxes("ab", boxes, "AB"))
    }

    @Test fun halfTurnTwiceIsUnchanged() {
        val box = Box(0.25f, 0.25f, 0.5f, 0.75f)
        assertEquals(box, box.rotated(180).rotated(180))
    }

    @Test fun findsIgnoringCaseAndLineBreaks() {
        assertEquals("Hello big World", snippetFor("Hello\nbig   World", "BIG world"))
        assertNull(snippetFor("Hello", "bye"))
    }
}
