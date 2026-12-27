package com.pdfmaster.pro

import com.pdfmaster.pro.annotations.History
import com.pdfmaster.pro.annotations.Point
import com.pdfmaster.pro.annotations.Stroke
import com.pdfmaster.pro.annotations.touches
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnotationTest {
    private val line = Stroke(0, 0, 0.01f, listOf(Point(0f, 0.5f), Point(1f, 0.5f)))

    @Test fun textBoxCanBeHitInsideOnly() {
        val box = Stroke(0, 0, 0.03f, listOf(Point(0.1f, 0.1f)), text = "Hello world")
        assertTrue(box.touches(listOf(Point(0.2f, 0.11f)), 0.01f, 1.4f))
        assertFalse(box.touches(listOf(Point(0.8f, 0.11f)), 0.01f, 1.4f))
    }

    @Test fun undoAndRedo() {
        val drawn = History().change(listOf(line))
        assertEquals(emptyList<Stroke>(), drawn.undo().strokes)
        assertEquals(listOf(line), drawn.undo().redo().strokes)
    }

    @Test fun eraserHitsMiddleOfLineOnly() {
        assertTrue(line.touches(listOf(Point(0.5f, 0.505f)), 0.015f, 1.4f))
        assertFalse(line.touches(listOf(Point(0.5f, 0.8f)), 0.015f, 1.4f))
    }

    @Test fun rotationCanBeReversed() {
        val point = Point(0.25f, 0.75f)
        assertEquals(point, point.rotated(90).rotated(-90))
    }
}
