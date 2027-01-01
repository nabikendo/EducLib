package com.example.camera

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.google.zxing.BarcodeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Quais leituras valem e onde o visor fica em cada tela. */
class ScanRulesTest {
    private val dom = "9788535914849"
    private val iracema = "9788535902778"
    private fun ReadFilter.book(code: String, now: Long, waiting: Boolean = false) = accept(code, BarcodeFormat.EAN_13, now, waiting)

    @Test fun aBookLeftInFrontOfTheCamera_countsOnlyOnce() {
        val filter = ReadFilter()
        assertTrue(filter.book(dom, 0))
        for (t in 100L..20_000L step 100) assertFalse("parado na frente da câmera há $t ms", filter.book(dom, t))
        // Sumiu e voltou: é outra leitura, como a do segundo exemplar do mesmo título.
        assertFalse(filter.book(dom, 20_000 + ReadFilter.GONE_MS - 1))
        assertTrue(filter.book(dom, 20_000 + ReadFilter.GONE_MS - 1 + ReadFilter.GONE_MS))
    }

    @Test fun theNextBook_waitsALittle_andThePreviousOneIsNotReadAgain() {
        val filter = ReadFilter()
        assertTrue(filter.book(dom, 0))
        assertFalse("no mesmo instante, é o livro de trás", filter.book(iracema, 300))
        assertTrue(filter.book(iracema, ReadFilter.REST_MS))
        assertFalse("o primeiro ainda aparece num canto", filter.book(dom, 2_000))
    }

    @Test fun codesWithoutACheckDigit_needTwoEqualReads() {
        val filter = ReadFilter()
        assertFalse(filter.accept("2024001", BarcodeFormat.CODE_39, 0))
        assertFalse("a segunda saiu diferente: uma das duas está errada", filter.accept("2024007", BarcodeFormat.CODE_39, 40))
        assertFalse(filter.accept("2024001", BarcodeFormat.CODE_39, 80))
        assertTrue(filter.accept("2024001", BarcodeFormat.CODE_39, 120))
        assertTrue("o QR da carteirinha se confere sozinho", filter.accept("2024002", BarcodeFormat.QR_CODE, 2_000))
    }

    @Test fun whileTheScreenIsAsking_nothingCounts_andTheBookInFrontIsNotReadAgainAfterwards() {
        val filter = ReadFilter()
        assertTrue(filter.book(dom, 0))
        for (t in 100L..9_000L step 100) assertFalse(filter.book(dom, t, waiting = true))
        assertFalse("respondida a pergunta, o mesmo livro ainda está ali", filter.book(dom, 9_100))
        assertFalse(filter.book(iracema, 9_200, waiting = true))
        assertTrue("o livro novo vale assim que a pergunta fecha", filter.book(iracema, 9_300))
    }

    @Test fun aTypedCode_isNotRepeatedByTheCamera() {
        val filter = ReadFilter()
        filter.keep(dom, 0)
        assertFalse(filter.book(dom, 900))
        assertTrue(filter.book(iracema, 1_000))
    }

    private val screens = listOf(
        "celular" to (411.dp to 891.dp), "celular pequeno" to (320.dp to 569.dp), "celular estreito" to (360.dp to 640.dp), "celular deitado" to (891.dp to 411.dp),
        "celular pequeno deitado" to (569.dp to 320.dp), "tablet" to (1280.dp to 800.dp), "tablet em pé" to (800.dp to 1280.dp), "meia tela do tablet" to (640.dp to 800.dp), "dobrável" to (673.dp to 841.dp)
    )

    @Test fun thePill_fitsBetweenTheAnswerAndTheBar_onEveryScreen() {
        for ((name, size) in screens) for (text in listOf(1f, 1.3f, 2f)) for ((top, bottom) in listOf(0.dp to 0.dp, 28.dp to 48.dp)) {
            val (width, height) = size
            val at = "$name, letra $text, margens $top e $bottom"
            val layout = cameraLayout(width, height, top, bottom, text)
            val pill = layout.pill
            assertTrue("$at: dentro da tela", pill.left >= 0.dp && pill.right <= width && pill.top >= top && pill.bottom <= height)
            near("$at: no meio", width / 2, (pill.left + pill.right) / 2)
            assertTrue("$at: larga como um código de barras", pill.width >= 260.dp && pill.width > pill.height * 2)
            assertTrue("$at: alta o bastante para mirar", pill.height >= 88.dp)
            val bar = height - bottom - EDGE - BAR * text.coerceIn(1f, 1.5f)
            assertTrue("$at: não encosta na barra", pill.bottom + GAP <= bar + 0.5.dp)
            assertEquals(at, height < 560.dp, layout.low)
            // Numa janela baixa com letra grande não há lugar para tudo, e a resposta pode passar por cima do visor.
            if (!layout.low && height >= 800.dp) {
                val tall = if (layout.stacked) 134.dp else 76.dp // com o botão embaixo, a resposta tem mais uma linha
                val reply = top + EDGE + if (layout.beside) tall else CLOSE + GAP + tall
                assertTrue("$at: a resposta não cobre o visor", pill.top >= reply)
                assertTrue("$at: cabe a frase e o Concluir", pill.bottom + GAP + 46.dp + FINISH <= bar + 0.5.dp)
            }
        }
    }

    @Test fun zoom_goesAround_andStopsWhereTheCameraStops() {
        assertEquals(listOf(1f, 2f, 3f), zoomSteps(8f)); assertEquals(listOf(1f, 2f), zoomSteps(2.5f)); assertEquals(listOf(1f), zoomSteps(1f))
        assertEquals(listOf(2f, 3f, 1f), generateSequence(nextZoom(1f, 4f)) { nextZoom(it, 4f) }.take(3).toList())
        assertEquals("depois de aproximar com os dedos", 3f, nextZoom(2.4f, 4f)); assertEquals(1f, nextZoom(4.6f, 8f)); assertEquals(1f, nextZoom(1f, 1f))
        assertEquals(listOf("1×", "1,5×", "2×", "2×", "3×"), listOf(1f, 1.5f, 1.98f, 2.02f, 3f).map(::zoomText))
    }

    private fun near(message: String, expected: Dp, found: Dp) = assertEquals(message, expected.value, found.value, 0.5f)
}
