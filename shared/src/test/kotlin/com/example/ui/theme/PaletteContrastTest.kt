package com.example.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test

/** Mede o contraste de todos os temas: 2 estilos × 5 cores × claro e escuro. */
class PaletteContrastTest {
    @Test fun everyThemeIsReadable() {
        val problems = mutableListOf<String>()
        for (expressive in listOf(false, true)) for (accent in EducAccent.entries) for (dark in listOf(false, true)) {
            val p = EducColors.palette(accent, dark, expressive)
            fun check(name: String, fg: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color, min: Double) {
                val ratio = contrastRatio(fg, bg)
                if (ratio < min) problems += "$accent dark=$dark expressive=$expressive $name = %.2f (mínimo $min)".format(ratio)
            }
            for ((n, bg) in listOf("paper" to p.paper, "surface" to p.surface, "surfaceAlt" to p.surfaceAlt)) {
                check("ink/$n", p.ink, bg, 7.0)
                check("muted/$n", p.muted, bg, 4.5)
            }
            check("accent/surface", p.accent, p.surface, 4.5)
            check("accent/paper", p.accent, p.paper, 4.5)
            check("onAccent/accent", p.onAccent, p.accent, 4.5)
            check("accentDeep/soft", p.accentDeep, p.accentSoft, 4.5)
            check("accentDeep/softStrong", p.accentDeep, p.accentSoftStrong, 4.5)
            check("terracotta/surface", p.terracotta, p.surface, 4.5)
            check("controlOutline/surface", p.controlOutline, p.surface, 3.0)
            check("ok", p.okText, p.okBg, 4.5)
            check("warn", p.warnText, p.warnBg, 4.5)
            check("danger", p.dangerText, p.dangerBg, 4.5)
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
