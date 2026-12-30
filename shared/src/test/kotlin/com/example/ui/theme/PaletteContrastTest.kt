package com.example.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test

/** Mede o contraste de todos os temas: 2 estilos × 5 cores × claro, escuro e AMOLED. */
class PaletteContrastTest {
    @Test fun everyThemeIsReadable() {
        val problems = mutableListOf<String>()
        for (expressive in listOf(false, true)) for (accent in EducAccent.entries)
        for ((dark, amoled) in listOf(false to false, true to false, true to true)) {
            val p = EducColors.palette(accent, dark, expressive, amoled = amoled)
            fun check(name: String, fg: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color, min: Double) {
                val ratio = contrastRatio(fg, bg)
                if (ratio < min) problems += "$accent dark=$dark amoled=$amoled expressive=$expressive $name = %.2f (mínimo $min)".format(ratio)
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
            // Botões de perigo (por exemplo, "Virar o ano") usam o vermelho como fundo e a superfície como texto.
            check("surface/dangerText", p.surface, p.dangerText, 4.5)
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** O azul do One UI num Galaxy Tab: branco sobre ele dava só 3,9. */
    @Test fun systemColorsAreAdjustedOnlyWhenNeeded() {
        val oneUi = androidx.compose.ui.graphics.Color(0xFF387AFF)
        val white = androidx.compose.ui.graphics.Color.White
        val paper = androidx.compose.ui.graphics.Color(0xFFEEEEF0)
        assertTrue(contrastRatio(white, oneUi) < 4.0)
        val fixed = oneUi.readableWith(listOf(white, paper))
        assertTrue(contrastRatio(white, fixed) >= 4.5 && contrastRatio(paper, fixed) >= 4.5)
        assertTrue("o ajuste deve ser pequeno, para continuar azul", fixed.blue > 0.75f && fixed.blue > fixed.red * 2)
        val fine = androidx.compose.ui.graphics.Color(0xFF1D5FA8)
        assertTrue(fine.readableWith(listOf(white, paper)) == fine)
        val dark = androidx.compose.ui.graphics.Color(0xFF1B1D20)
        assertTrue(contrastRatio(oneUi.readableWith(listOf(dark)), dark) >= 4.5)
    }
}
