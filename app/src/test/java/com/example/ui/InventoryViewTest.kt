package com.example.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.BookEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.tools.InventoryState
import com.example.tools.InventoryView
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A pergunta "Quantos estão na estante?" é testada num emulador, em InventoryCountTest (androidTest). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class InventoryViewTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val dom = BookEntity(id = 1, title = "Dom Casmurro", author = "Machado de Assis", isbn = "9788535914061", genre = "", year = 1899, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1, posicaoEstanteId = 1, uid = "u1")
    private val quimica = dom.copy(id = 2, title = "Química", author = "Brown", isbn = "9788535902778", totalQuantity = 5, availableQuantity = 4, uid = "u2")
    private val iracema = dom.copy(id = 3, title = "Iracema", author = "Alencar", isbn = "", uid = "u3")
    private var state by mutableStateOf<InventoryState?>(null)
    private var nextCode = ""
    private val replies = mutableListOf<List<String?>>()
    private val files = mutableListOf<String>()

    private fun show() = rule.setContent {
        MyApplicationTheme {
            InventoryView(
                listOf(dom, quimica, iracema), listOf(ShelfEntity(1, "Norte", uid = "n1")), listOf(ShelfPositionEntity(1, 1, 2, "A")),
                state, { state = it }, onExport = { name, _ -> files += name }, onExportPdf = { name, pdf -> assertTrue(String(pdf, Charsets.ISO_8859_1).startsWith("%PDF-")); files += name },
                modifier = Modifier.verticalScroll(rememberScrollState()),
                scanButton = { reply, _, onCode ->
                    LaunchedEffect(reply) { reply?.let { replies += listOf("${it.kind}", it.title, it.detail, it.tally) } }
                    Button(onClick = { onCode(nextCode) }) { Text("CAM") }
                }
            )
        }
    }
    private fun tap(tag: String) { rule.onNodeWithTag(tag).performScrollTo().performClick(); rule.waitForIdle() }
    private fun camera(code: String) { nextCode = code; rule.onNodeWithText("CAM").performScrollTo().performClick(); rule.waitForIdle() }

    @Test fun camera_reads_thenFinishes_exportsAndResumes() {
        show()
        tap("comecar_inventario")
        camera("9788535914061")
        assertEquals("a câmera continua aberta e mostra o livro lido", listOf("OK", "Dom Casmurro", "Conferido", "1 de 3"), replies.single())
        camera("9788535914061")
        assertEquals(listOf("AGAIN", "Dom Casmurro", "Já tinha sido conferido", "1 de 3"), replies.last())
        camera("zzz")
        assertEquals(listOf("PROBLEM", "O código zzz não é de nenhum livro cadastrado.", "1 de 3"), listOf(replies.last()[0], replies.last()[2], replies.last()[3]))
        rule.onNodeWithText("O código zzz não é de nenhum livro cadastrado.").assertExists()
        assertEquals("código desconhecido não conta nada", setOf("u1"), state!!.counts.keys)
        tap("concluir_inventario")
        assertNotNull(state!!.finishedAt)
        rule.onNodeWithText("Faltam 5 exemplares.").assertExists()
        tap("inventario_pdf")
        rule.waitUntil(5_000) { files.isNotEmpty() }
        assertTrue(files.single().matches(Regex("educlib-inventario-\\d{4}\\.pdf")))
        tap("continuar_inventario")
        assertNull(state!!.finishedAt)
        assertEquals(setOf("u1"), state!!.counts.keys)
        tap("descartar_inventario")
        rule.onNodeWithTag("confirmar_descarte").performClick()
        rule.waitForIdle()
        assertNull(state)
    }

    @Test fun savedInventory_continues_andTheLastReadingCanBeUndone() {
        state = InventoryState(startedAt = 1_796_000_000_000, counts = mapOf("u1" to com.example.tools.BookCount(1, 1)))
        show()
        rule.onNodeWithText("1 de 3 livros conferidos").assertExists()
        rule.onNodeWithTag("codigo_inventario").performTextInput("9788535902778")
        rule.onNodeWithTag("codigo_inventario").performImeAction()
        rule.waitForIdle()
        assertEquals("digitado ou pelo leitor USB, conta um exemplar", 1, state!!.counts["u2"]!!.found)
        tap("desfazer_leitura")
        assertNull(state!!.counts["u2"])
    }
}
