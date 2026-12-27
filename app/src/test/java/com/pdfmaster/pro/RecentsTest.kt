package com.pdfmaster.pro

import com.pdfmaster.pro.library.RecentDoc
import com.pdfmaster.pro.library.addRecent
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentsTest {
    @Test fun reopeningMovesDocumentToTopWithoutDuplicate() {
        val a = RecentDoc("a", "A")
        val b = RecentDoc("b", "B")
        assertEquals(listOf(a, b), addRecent(listOf(b, a), a))
    }
}
