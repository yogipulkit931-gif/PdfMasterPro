package com.pdfmaster.pro

import com.pdfmaster.pro.navigation.Destination
import org.junit.Assert.assertEquals
import org.junit.Test

class DestinationTest {
    @Test fun fourUniqueRoutes() {
        assertEquals(4, Destination.entries.map { it.route }.toSet().size)
    }
}
