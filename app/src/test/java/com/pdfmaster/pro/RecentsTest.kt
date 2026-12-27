package com.pdfmaster.pro

import com.pdfmaster.pro.library.RecentDoc
import com.pdfmaster.pro.library.addRecent
import com.pdfmaster.pro.library.arrange
import com.pdfmaster.pro.library.toggle
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentsTest {
    @Test fun reopeningKeepsStar() {
        val old = RecentDoc("a", "A", starred = true)
        assertEquals(true, addRecent(listOf(old), RecentDoc("a", "A")).single().starred)
    }

    @Test fun filtersAndSortsByName() {
        val list = listOf(RecentDoc("2", "beta.pdf"), RecentDoc("1", "Alpha.pdf"))
        assertEquals(listOf("Alpha.pdf", "beta.pdf"), arrange(list, "pdf", true).map { it.name })
    }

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
