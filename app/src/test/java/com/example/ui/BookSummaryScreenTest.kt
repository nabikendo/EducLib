package com.example.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import com.example.data.AppDatabase
import com.example.data.BookEntity
import com.example.data.LibraryRepository
import com.example.summary.SummaryAnswer
import com.example.summary.SummaryFinder
import com.example.ui.theme.AppMode
import com.example.ui.theme.Appearance
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** O resumo na ficha do livro: o que já vem com o app, o que a internet traz e o que a pessoa escreve. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class BookSummaryScreenTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var repository: LibraryRepository
    private val asked = mutableListOf<Pair<String, String>>()
    private var internet: SummaryAnswer = SummaryAnswer.Nothing
    private val story = "Uma menina acha o diário da bisavó no sótão e descobre que a família veio de muito longe. Com a ajuda do avô, refaz o caminho."

    @Before @After fun clean() { AppPrefs.setFindSummaries(rule.activity, true); Appearance.setMode(rule.activity, AppMode.CLARO) }

    private fun model(vararg books: Pair<String, String>): LibraryViewModel {
        repository = LibraryRepository(androidx.room.Room.inMemoryDatabaseBuilder(rule.activity, AppDatabase::class.java).build())
        runBlocking { books.forEach { (title, author) -> repository.insertBook(BookEntity(title = title, author = author, genre = "Romance", year = 1915, location = "", photoPath = null, totalQuantity = 3, availableQuantity = 3)) } }
        return LibraryViewModel(repository).apply { summaries = SummaryFinder({ t, a -> asked += t to a; internet }) { b, text -> repository.fillSummary(b, text) } }
    }
    private fun book() = runBlocking { repository.createBackupSnapshot() }.books.single()
    private var open by mutableStateOf(true)
    /** A ficha do celular. */
    private fun details(title: String, author: String): LibraryViewModel {
        val m = model(title to author); val book = book()
        rule.setContent { MyApplicationTheme { if (open) BookDetailsDialog(book, m, onDismiss = {}, onEdit = {}, onLoan = {}) } }
        rule.waitUntil(5_000) { rule.waitForIdle(); rule.onAllNodesWithTag("book_summary").fetchSemanticsNodes().isNotEmpty() }
        return m
    }
    private fun waitFor(text: String) = rule.waitUntil(5_000) { rule.waitForIdle(); rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun shot(name: String) = rule.onAllNodes(isDialog()).onLast().captureRoboImage("build/telas/resumo-$name.png")

    @Test fun aKnownBookShowsItsSummary_withoutTheInternet() {
        details("Triste Fim de Policarpo Quaresma", "Lima Barreto")
        waitFor("Resumo do EducLib"); rule.onNodeWithTag("summary_text").assertIsDisplayed(); shot("pronto")
        assertTrue(asked.isEmpty()); assertEquals("não ocupa o banco", null, book().summary)
    }

    @Test fun anotherBookIsLookedUpOnce_andTheAnswerIsKept() {
        internet = SummaryAnswer.Found(story)
        details("O Diário da Bisavó Inventada", "Autora Inventada")
        waitFor("Google Livros"); rule.onNodeWithText(story).assertIsDisplayed(); shot("internet")
        rule.waitUntil(5_000) { book().summary == story }
        open = false; rule.waitForIdle(); open = true; waitFor(story)
        assertEquals(listOf("O Diário da Bisavó Inventada" to "Autora Inventada"), asked)
    }

    @Test fun withoutAnAnswer_itSaysSo_andWithTheSwitchOffItNeverAsks() {
        AppPrefs.setFindSummaries(rule.activity, false)
        details("O Diário da Bisavó Inventada", "Autora Inventada")
        waitFor("Este livro ainda não tem resumo."); assertTrue(asked.isEmpty())
        rule.runOnUiThread { AppPrefs.setFindSummaries(rule.activity, true) }
        waitFor("Nenhum resumo encontrado."); assertEquals(1, asked.size); shot("nenhum")
    }

    @Test fun withoutInternet() {
        internet = SummaryAnswer.Offline
        details("O Diário da Bisavó Inventada", "Autora Inventada"); waitFor("Não deu para procurar o resumo agora.")
    }

    /** A janela de escrever é a mesma do computador, e é lá que ela é testada: aqui, um campo de texto dentro de uma janela deixa o teste esperando. */
    @Test fun whatThePersonWroteReplacesTheReadyOne_andBlankMeansNone() {
        val m = details("Triste Fim de Policarpo Quaresma", "Lima Barreto"); waitFor("Resumo do EducLib")
        rule.runOnUiThread { m.writeSummary(book().id, "Escrito pela biblioteca.") }
        waitFor("Escrito pela biblioteca."); rule.onNodeWithText("Resumo do EducLib").assertDoesNotExist(); rule.onNodeWithTag("summary_edit").assertIsDisplayed()
        rule.runOnUiThread { m.writeSummary(book().id, "") }
        waitFor("Este livro ainda não tem resumo."); rule.onNodeWithTag("summary_write").assertIsDisplayed(); assertTrue(asked.isEmpty())
    }

    @Test @Config(fontScale = 1.6f) fun largeTextInTheDark() {
        Appearance.setMode(rule.activity, AppMode.ESCURO)
        details("Triste Fim de Policarpo Quaresma", "Lima Barreto"); waitFor("Resumo do EducLib")
        rule.onNodeWithTag("summary_text").performScrollTo(); shot("letra-grande-escuro")
    }

    /** O tablet de quem pediu, com a letra grande: tocar no livro mostra o resumo ao lado, e "Emprestar" continua à vista. */
    @Test @Config(qualifiers = "w1280dp-h800dp-hdpi", fontScale = 1.3f) fun onTheTabletTheSummaryOpensBesideTheList() {
        internet = SummaryAnswer.Found(story)
        val m = model("Dom Casmurro" to "Machado de Assis", "O Diário da Bisavó Inventada" to "Autora Inventada", "Aquele Livro com um Título Muito Comprido para a Ficha" to "Autora Inventada", "Vidas Secas" to "Graciliano Ramos")
        rule.setContent { MyApplicationTheme { MainLibraryAppContent(m) } }
        rule.waitUntil(5_000) { rule.waitForIdle(); rule.onAllNodesWithText("Dom Casmurro").fetchSemanticsNodes().isNotEmpty() }
        fun tap(title: String) { rule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(5); rule.waitForIdle(); rule.onAllNodesWithTag("book_card_$title").onFirst().performClick() }
        tap("Dom Casmurro"); waitFor("Resumo do EducLib"); repeat(15) { Thread.sleep(40); rule.waitForIdle() }
        rule.onRoot().captureRoboImage("build/telas/resumo-tablet.png")
        rule.onNodeWithTag("summary_text").assertIsDisplayed(); rule.onAllNodesWithText("Emprestar").onLast().assertIsDisplayed(); assertTrue(asked.isEmpty())
        tap("O Diário da Bisavó Inventada"); waitFor("Google Livros"); repeat(15) { Thread.sleep(40); rule.waitForIdle() }
        rule.onRoot().captureRoboImage("build/telas/resumo-tablet-internet.png"); assertEquals(1, asked.size)
        // O maior resumo que a internet traz, com o título em três linhas: o botão não sai do lugar, e o resto se lê rolando.
        val button = rule.onAllNodesWithText("Emprestar").onLast().fetchSemanticsNode().boundsInRoot
        internet = SummaryAnswer.Found("$story $story $story"); tap("Aquele Livro com um Título Muito Comprido para a Ficha"); waitFor("Ler mais"); repeat(15) { Thread.sleep(40); rule.waitForIdle() }
        rule.onRoot().captureRoboImage("build/telas/resumo-tablet-longo.png")
        assertEquals(button, rule.onAllNodesWithText("Emprestar").onLast().fetchSemanticsNode().boundsInRoot)
        rule.onNodeWithText("Ver histórico e reservas").performScrollTo().assertIsDisplayed()
    }
}
