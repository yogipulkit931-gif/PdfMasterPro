package com.pdfmaster.pro

import com.pdfmaster.pro.library.RecentDoc
import com.pdfmaster.pro.library.addRecent
import com.pdfmaster.pro.library.toggle
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentsTest {
    @Test fun bookmarkToggles() {
        assertEquals(setOf(2), toggle(emptySet(), 2))
        assertEquals(emptySet<Int>(), toggle(setOf(2), 2))
    }

    @Test fun reopeningMovesDocumentToTopWithoutDuplicate() {
        val a = RecentDoc("a", "A")
        val b = RecentDoc("b", "B")
        assertEquals(listOf(a, b), addRecent(listOf(b, a), a))
    }
}
