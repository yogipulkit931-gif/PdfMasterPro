package com.pdfmaster.pro

import com.pdfmaster.pro.annotations.Point
import com.pdfmaster.pro.annotations.Shape
import com.pdfmaster.pro.annotations.decodeSignature
import com.pdfmaster.pro.annotations.encodeSignature
import com.pdfmaster.pro.annotations.placeSignature
import com.pdfmaster.pro.annotations.shapePoints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShapesTest {
    @Test fun rectangleIsClosed() {
        val points = shapePoints(Shape.RECTANGLE, Point(0.1f, 0.1f), Point(0.5f, 0.5f), 1.4f)
        assertEquals(5, points.size)
        assertEquals(points.first(), points.last())
    }

    @Test fun signatureSurvivesSaving() {
        val lines = listOf(listOf(Point(0f, 0f), Point(1f, 0.25f)), listOf(Point(0.5f, 0.1f)))
        assertEquals(lines, decodeSignature(encodeSignature(lines)))
    }

    @Test fun signatureStaysOnThePage() {
        val placed = placeSignature(listOf(listOf(Point(0f, 0f), Point(1f, 0.5f))), Point(0.99f, 0.99f), 1.4f)
        assertTrue(placed.flatten().all { it.x <= 1.001f && it.y <= 1.001f })
    }
}
