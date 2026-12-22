package com.example.security

import org.junit.Assert.assertEquals
import org.junit.Test

class AutoCopyTest {
    @Test fun keepsTheNewest_andNeverTouchesOtherFiles() {
        val mine = (1..6).map { "EducLib_semanal_2026-0$it-10.educlib" }
        val others = listOf("EducLib_2026-01-01.educlib", "notas.docx", "EducLib_semanal_2020-01-01.educlib.bak", "x EducLib_semanal_2020-01-01.educlib")
        assertEquals(mine.take(2).reversed(), AutoCopy.toDelete((mine + others).shuffled()))
        assertEquals(emptyList<String>(), AutoCopy.toDelete(mine.take(4)))
    }
}
