package com.example.desktop

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.data.BookEntity
import com.example.summary.SummaryAnswer
import com.example.summary.SummaryFinder
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import org.junit.Rule
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** O resumo na ficha do computador: gravado na hora, à parte do "Salvar" dos outros campos. */
class BookSummaryScreenTest {
    @get:Rule val rule = createComposeRule()
    private val dir = Files.createTempDirectory("educlib-resumo")
    private val store = LibraryStore(dir.resolve("biblioteca.json"))
    private val prefs = DesktopPreferences(dir)
    private val asked = mutableListOf<String>()
    private val said = mutableListOf<String?>()
    private var internet: SummaryAnswer = SummaryAnswer.Nothing
    private val story = "Uma menina acha o diário da bisavó no sótão e descobre que a família veio de muito longe."
    private var open by mutableStateOf(true)

    @BeforeTest fun offline() { store.summaries = SummaryFinder({ title, _ -> asked += title; internet }) { b, text -> store.fillSummary(b, text) } }
    @AfterTest fun cleanUp() { dir.toFile().deleteRecursively() }

    private fun add(title: String, author: String) = store.saveBook(BookEntity(title = title, author = author, genre = "Romance", year = 1915, location = "", photoPath = null, totalQuantity = 2, availableQuantity = 2))
    private fun book() = store.data.value.books.single()
    private fun onDisk() = LibraryStore(dir.resolve("biblioteca.json")).data.value.books.single()
    private fun editor(title: String, author: String) {
        add(title, author); val book = book()
        rule.setContent { DesktopTheme(prefs) { val data by store.data.collectAsState(); if (open) BookEditor(book, data, store, prefs, { m, block -> said += m; block() }) { open = false } } }
    }
    private fun waitFor(text: String) = rule.waitUntil(5_000) { rule.waitForIdle(); rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun picture(name: String) = File("build/telas").apply { mkdirs() }.let { ImageIO.write(rule.onAllNodes(isDialog()).onLast().captureToImage().toAwtImage(), "png", File(it, "$name.png")) }

    @Test fun aFoundSummaryIsNotAnEdit_andAnOldCopyDoesNotEraseIt() {
        add("O Diário da Bisavó Inventada", "Autora Inventada"); val old = book()
        store.fillSummary(old, story)
        assertEquals(old.copy(summary = story, summarySource = "Google Livros"), book()); assertEquals(book(), onDisk())
        store.saveBook(old.copy(genre = "Conto")); assertEquals("Conto" to story, book().let { it.genre to it.summary })
        store.saveBook(book().copy(title = "Outro")); assertNull(book().summary)
        store.fillSummary(old, "Atrasado."); assertNull(book().summary)
        store.writeSummary(book().id, " Escrito aqui. "); store.fillSummary(book(), story)
        assertEquals("Escrito aqui." to null, onDisk().let { it.summary to it.summarySource })
    }

    @Test fun thePersonWritesTakesAwayAndBringsBackTheSummary() {
        editor("Triste Fim de Policarpo Quaresma", "Lima Barreto")
        waitFor("Resumo do EducLib"); picture("resumo-ficha"); assertTrue(asked.isEmpty())
        rule.onNodeWithTag("summary_edit").performClick(); picture("resumo-escrever")
        rule.onNodeWithTag("summary_field").performTextClearance(); rule.onNodeWithTag("summary_field").performTextInput("Escrito pela biblioteca.")
        rule.onNodeWithTag("summary_save").performClick()
        waitFor("Escrito pela biblioteca."); rule.onNodeWithText("Resumo do EducLib").assertDoesNotExist()
        assertEquals("Escrito pela biblioteca." to null, onDisk().let { it.summary to it.summarySource })
        // Em branco, fica sem resumo, e o app não traz outro por conta própria.
        rule.onNodeWithTag("summary_edit").performClick(); rule.onNodeWithTag("summary_field").performTextClearance(); rule.onNodeWithTag("summary_save").performClick()
        waitFor("Este livro ainda não tem resumo."); assertEquals("", onDisk().summary)
        // Mas traz quando a pessoa pede, para ela conferir antes de salvar.
        rule.onNodeWithTag("summary_write").performClick(); rule.onNodeWithTag("summary_look").performClick()
        rule.waitUntil(5_000) { rule.waitForIdle(); rule.onAllNodesWithTag("summary_look").fetchSemanticsNodes().isEmpty() }
        assertEquals("", book().summary); rule.onNodeWithTag("summary_save").performClick(); rule.waitForIdle()
        assertTrue(book().summary!!.contains("Quaresma")); assertEquals(listOf<String?>("Resumo salvo.", "Resumo retirado.", "Resumo salvo."), said); assertTrue(asked.isEmpty())
    }

    @Test fun whatArrivesWhileEditingStays_andTheSwitchStopsTheSearch() {
        prefs.summarySearchOff = true
        editor("O Diário da Bisavó Inventada", "Autora Inventada")
        waitFor("Este livro ainda não tem resumo."); assertTrue(asked.isEmpty())
        internet = SummaryAnswer.Found(story); prefs.summarySearchOff = false
        waitFor("Google Livros"); assertEquals(listOf("O Diário da Bisavó Inventada"), asked); rule.waitUntil(5_000) { book().summary == story }
        rule.onNodeWithText("Salvar").performClick(); rule.waitForIdle()
        assertEquals(story to "Google Livros", onDisk().let { it.summary to it.summarySource })
    }
}
