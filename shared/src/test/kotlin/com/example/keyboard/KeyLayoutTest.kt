package com.example.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyLayoutTest {
    /** Do celular pequeno ao tablet: nada sai da tela e nenhuma tecla cobre outra. */
    @Test fun keysFit_andNeverOverlap() {
        for (width in listOf(320f, 411f, 760f)) for (rows in listOf(letters, symbols)) {
            val placed = placeKeys(rows, width, 26f, 46f)
            placed.forEach { assertTrue("${it.key.label} em $width", it.rect.left >= 0f && it.rect.right <= width && it.rect.width > 20f) }
            for (i in placed.indices) for (j in i + 1 until placed.size) assertFalse("${placed[i].key.label}/${placed[j].key.label}", placed[i].rect.overlaps(placed[j].rect))
        }
    }

    /** Tudo que se escreve em português precisa estar em alguma tecla ou em algum acento. */
    @Test fun portugueseIsComplete() {
        val all = (letters + symbols).flatten().joinToString("") { it.label + it.more }
        for (c in "abcdefghijklmnopqrstuvwxyzáàâãéêíóôõúüç0123456789.,;:?!-/()\"'ºª&@%$+_#=*") assertTrue("falta $c", c in all)
        assertEquals("cada tecla tem um nome só", letters.flatten().size, letters.flatten().map { it.spoken }.toSet().size)
        assertEquals(symbols.flatten().size, symbols.flatten().map { it.spoken }.toSet().size)
    }

    @Test fun shift_worksOnce_orLocksOnDoubleTap() {
        assertEquals("Á", Caps.ONCE.apply("á"))
        assertEquals(Caps.OFF, Caps.OFF.tapped(false).afterLetter())
        assertEquals(Caps.LOCKED, Caps.OFF.tapped(false).tapped(true).afterLetter())
        assertEquals(Caps.OFF, Caps.LOCKED.tapped(true))
        assertEquals(Caps.OFF, Caps.ONCE.tapped(false))
    }
}
