package com.example.desktop

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import org.junit.Rule
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** As telas novas do computador, do clique até o arquivo de dados. */
class DesktopSchoolRecordsTest {
    @get:Rule val rule = createComposeRule()
    private val dir = Files.createTempDirectory("educlib-telas-novas")
    private val store = LibraryStore(dir.resolve("biblioteca.json"))
    private val prefs = DesktopPreferences(dir).apply { welcomeDone = true; lastSeenNews = AppVersion.NAME }

    @AfterTest fun cleanUp() { dir.toFile().deleteRecursively() }

    private fun open(section: String? = null) {
        val book = store.saveBook(BookEntity(title = "Dom Casmurro", author = "Machado", genre = "", year = 1899, location = "Sala 1", photoPath = null, totalQuantity = 2, availableQuantity = 2))
        store.lend(book, store.saveBorrower(BorrowerEntity(name = "Ana Souza", type = "Aluno", identifier = "1", classRoom = "8º A")))
        rule.setContent { DesktopTheme(prefs) { DesktopRoot(store, dir, prefs = prefs) } }
        rule.waitForIdle()
        // O Acervo é a tela que abre primeiro.
        section?.let { rule.onNodeWithText(it).performClick(); rule.waitForIdle() }
    }

    @Test fun lostLoanLeavesTheCollectionAndIsListed() {
        open("Empréstimos")
        rule.onNodeWithContentDescription("Perdido ou danificado").performClick()
        rule.onNodeWithTag("motivo_doado").assertDoesNotExist()
        rule.onNodeWithTag("motivo_danificado").performClick()
        rule.onNodeWithTag("confirmar_baixa").performClick()
        rule.waitForIdle()
        assertEquals(1, store.data.value.books.single().totalQuantity)
        rule.onNodeWithText("Baixas").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Danificado · 1 exemplar", substring = true).assertExists()
        rule.onNodeWithText("Voltou").performClick()
        rule.onNodeWithTag("confirmar_volta").performClick()
        rule.waitForIdle()
        assertEquals(2, store.data.value.books.single().let { it.totalQuantity.coerceAtMost(it.availableQuantity) })
        rule.onNodeWithText("Nenhuma baixa registrada.").assertExists()
    }

    @Test fun periodIsCheckedBeforeItIsSaved() {
        open("Ajustes")
        rule.onNodeWithTag("pular_dias").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(store.data.value.records.rule.on)
        rule.onNodeWithTag("feriados_to").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(3, store.data.value.records.closedDays.size)
        rule.onNodeWithTag("feriados_to").assertDoesNotExist()
        rule.onNodeWithTag("novo_periodo").performScrollTo().performClick()
        rule.onNodeWithTag("periodo_nome").performTextInput("Férias de julho")
        rule.onNodeWithTag("periodo_inicio").performTextInput("31/06/2027")
        rule.onNodeWithTag("guardar_periodo").performClick()
        rule.waitForIdle()
        assertEquals(3, store.data.value.records.closedDays.size)
        rule.onNodeWithTag("periodo_fim").performTextInput("30/07/2027")
        rule.onNodeWithTag("guardar_periodo").assertIsEnabled()
        rule.onNodeWithText("Cancelar").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Férias de julho").assertDoesNotExist()
    }

    @Test fun goalAppearsInTheReport() {
        open("Relatórios")
        rule.onNodeWithTag("meta_8º A").performScrollTo().performClick()
        rule.onNodeWithTag("meta_livros").performTextInput("40")
        rule.onNodeWithTag("guardar_meta").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("0 de 40 livros", substring = true).assertExists()
    }

    @Test fun catalogOpensStaysOnAndCloses() {
        open()
        rule.onNodeWithText("Consulta pelo celular").performClick()
        rule.onNodeWithTag("ligar_consulta").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Desligar").fetchSemanticsNodes().isNotEmpty() }
        val shown = rule.onAllNodesWithText("http://", substring = true).fetchSemanticsNodes()
        rule.onNodeWithText("Fechar").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Consulta ligada").assertExists()
        // Sem rede na máquina de teste não há endereço para mostrar, e a tela diz isso.
        if (shown.isNotEmpty()) {
            val url = shown.single().config[androidx.compose.ui.semantics.SemanticsProperties.Text].single().text
            val page = (URL("http://127.0.0.1:${URL(url).port}/").openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection).inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            assertTrue(page.contains("Dom Casmurro") && !page.contains("Ana Souza"))
        }
        rule.onNodeWithText("Consulta ligada").performClick()
        rule.onNodeWithTag("desligar_consulta").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Ligar a consulta").fetchSemanticsNodes().isNotEmpty() }
    }
}
