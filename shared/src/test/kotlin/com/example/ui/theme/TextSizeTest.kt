package com.example.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextSizeTest {
    @Test fun normalKeepsTheSystemSize() {
        assertEquals(TextSize.NORMAL, TextSize.DEFAULT)
        assertEquals(1.2f, TextSize.NORMAL.applyTo(1.2f), 0.0001f)
    }

    @Test fun eachStepIsBiggerThanTheLast() {
        TextSize.entries.zipWithNext().forEach { (a, b) -> assertTrue("$a < $b", a.scale < b.scale) }
        assertEquals(1.3f * 1.2f, TextSize.MAIOR.applyTo(1.2f), 0.0001f)
    }

    @Test fun unknownNamesFallBackToNormal() {
        assertEquals(TextSize.NORMAL, TextSize.fromName(null))
        assertEquals(TextSize.NORMAL, TextSize.fromName("GIGANTE"))
        assertEquals(TextSize.ENORME, TextSize.fromName("ENORME"))
    }
}
