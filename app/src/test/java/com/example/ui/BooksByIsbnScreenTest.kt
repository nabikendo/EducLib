package com.example.ui

import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.data.AppDatabase
import com.example.data.BookEntity
import com.example.data.BookToFind
import com.example.data.LibraryRepository
import com.example.data.SheetData
import com.example.data.SpreadsheetReader
import com.example.data.UNKNOWN_AUTHOR
import com.example.network.BookMatch
import com.example.network.BulkEnd
import com.example.network.BulkRun
import com.example.network.SearchOutcome
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A planilha que traz só o ISBN: a busca do título e do autor, o que fica para conferir e a ficha já preenchida. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class BooksByIsbnScreenTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var repository: LibraryRepository
    private val dom = "9788535914849"
    private val school = "9788526012073"
    private val nobody = "9780306406157"
    private val bases = mapOf(
        dom to BookMatch("Dom Casmurro", "MACHADO DE ASSIS", 2008, 256, isbn13 = dom, subjects = "Romance"),
        school to BookMatch("Coleção Eu gosto mais: Ensino Fundamental", isbn13 = school)
    )
    private val asked = mutableListOf<String>()

    @Before @After fun clean() { AppPrefs.setChecksDismissed(rule.activity, 0) }

    private fun model(seed: suspend () -> Unit = {}): LibraryViewModel {
        repository = LibraryRepository(androidx.room.Room.inMemoryDatabaseBuilder(rule.activity, AppDatabase::class.java).build())
        runBlocking { seed() }
        return LibraryViewModel(repository).apply { lookUp = { isbn -> synchronized(asked) { asked += isbn }; SearchOutcome(listOfNotNull(bases[isbn]), 3) } }
    }
    private fun waitWithoutScreen(condition: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!condition()) {
            assertTrue("demorou demais", System.nanoTime() < end)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(5)
        }
    }
    private fun import(model: LibraryViewModel, text: String): String {
        var said: String? = null
        model.importBooks(rule.activity, listOf(SheetData("Aba", SpreadsheetReader.read("a.csv", text.toByteArray()).single().rows))) { said = it?.summary() ?: "falhou" }
        waitWithoutScreen { said != null }
        return said!!
    }
    private fun finished(model: LibraryViewModel) = waitWithoutScreen { model.finding.value?.end != null && runBlocking { waiting() }.none { w -> books().any { it.isbn == w.isbn } } }
    private suspend fun waiting() = repository.booksToFind.first()
    private fun books() = runBlocking { repository.createBackupSnapshot() }.books
    private fun shows(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(condition: () -> Boolean) = rule.waitUntil(5_000) { rule.waitForIdle(); condition() }

    @Test fun theListBecomesBooks_andWhatNobodyKnowsWaits() {
        val m = model()
        assertEquals("3 livros vieram só com o ISBN; o EducLib busca o resto na internet.", import(m, "ISBN\n$dom\n$school\n$nobody\n$dom"))
        finished(m)
        assertEquals(BulkRun(3, 3, 2, BulkEnd.DONE), m.finding.value)
        val byIsbn = books().associateBy { it.isbn }
        assertEquals(setOf(dom, school), byIsbn.keys)
        assertEquals(listOf("Dom Casmurro", "Machado de Assis", 2008, 2, 256), byIsbn.getValue(dom).let { listOf(it.title, it.author, it.year, it.totalQuantity, it.pageCount) })
        assertEquals(UNKNOWN_AUTHOR to 0, byIsbn.getValue(school).let { it.author to it.year })
        assertEquals(listOf(nobody), runBlocking { waiting() }.map { it.isbn })

        // De novo, a mesma lista não repete nem pergunta pelo que já está aqui.
        asked.clear()
        val again = import(m, "ISBN\n$dom\n$school\n$nobody"); assertTrue(again, again.contains("2 já estavam no acervo"))
        finished(m); assertEquals(listOf(nobody), asked.toList()); assertEquals(2, books().size)

        // A cópia de segurança aceita o livro sem autor de volta.
        val snapshot = runBlocking { repository.createBackupSnapshot() }
        org.junit.Assert.assertNull(com.example.data.BackupFormat.validate(com.example.data.BackupFormat.fromJson(com.example.data.BackupFormat.toJson(snapshot))!!))
    }

    @Test fun withoutInternet_nothingIsLost_andItGoesOnLater() {
        val m = model(); m.lookUp = { SearchOutcome(emptyList(), 0) }
        import(m, "ISBN;Título\n$dom;\n$school;Eu gosto mais")
        finished(m); assertEquals(2, runBlocking { waiting() }.size); assertTrue(books().isEmpty())
        m.lookUp = { SearchOutcome(listOfNotNull(bases[it]), 3) }
        m.findMissingBooks(rule.activity); waitWithoutScreen { books().size == 2 }; finished(m)
        assertEquals(setOf("Dom Casmurro", "Eu gosto mais"), books().map { it.title }.toSet()); assertTrue(runBlocking { waiting() }.isEmpty())
    }

    @Test fun lookingAgainFillsTheAuthor_withoutTouchingTheRest() {
        val m = model { repository.insertBook(BookEntity(title = "Meu título", author = UNKNOWN_AUTHOR, isbn = dom, genre = "", year = 0, location = "B1", photoPath = null, totalQuantity = 1, availableQuantity = 1)) }
        m.findMissingBooks(rule.activity, authorsToo = true); waitWithoutScreen { books().single().author != UNKNOWN_AUTHOR }
        assertEquals(listOf("Meu título", "Machado de Assis", "B1", 2008), books().single().let { listOf(it.title, it.author, it.location, it.year) })
    }

    @Test fun theWaitingListSurvivesClosingTheApp() {
        val list = listOf(BookToFind(dom), BookToFind(nobody, "Título \"com aspas\"", "Autor", "Romance", 1999, "B1", 3))
        assertEquals(list, BookToFind.decode(BookToFind.encode(list))); assertEquals(emptyList<BookToFind>(), BookToFind.decode(null)); assertEquals(emptyList<BookToFind>(), BookToFind.decode("{estragado"))
    }

    private fun withPending(): LibraryViewModel = model().also { import(it, "ISBN;Gênero\n$dom;\n$school;\n$nobody;Poesia"); finished(it) }

    @Test fun theCatalogTellsWhatIsLeft_untilClosed() {
        val m = withPending()
        rule.setContent { MyApplicationTheme { CatalogTab(m, onAddBookClick = {}, onEditBookClick = {}) } }
        waitFor { shows("2 livros encontrados") && shows("1 da planilha ainda está sem título. 1 livro do acervo está sem o autor.") }
        rule.onRoot().captureRoboImage("build/telas/isbn_acervo.png")
        rule.onNodeWithTag("checks_close").performClick(); waitFor { !shows("livros encontrados") && !shows("para conferir") }
        assertEquals(2, AppPrefs.checksDismissed)
    }

    @Test fun theListOpensEachBook_withWhatIsKnown() {
        val m = withPending(); m.checkingBooks = true
        rule.setContent { MyApplicationTheme { BooksToCheckDialog(m) } }
        waitFor { shows("Sem título (1)") && shows("Sem o autor (1)") }
        rule.onAllNodes(isDialog()).onLast().captureRoboImage("build/telas/isbn_lista.png")
        rule.onNodeWithTag("check_$nobody").performClick(); rule.waitForIdle()
        assertEquals(BookToFind(nobody, genre = "Poesia"), m.bookForm?.draft)
        rule.onNodeWithTag("check_author_${books().first { it.isbn == school }.id}").performClick(); rule.waitForIdle()
        assertEquals(books().first { it.isbn == school }.id, m.bookForm?.bookId)
        rule.onNodeWithText("Fechar").performClick(); assertFalse(m.checkingBooks)
    }

    @Test fun theFormComesFilled_andTheYearIsOptional() {
        val m = model(); m.bookForm = BookForm(draft = BookToFind(nobody, "Poemas", genre = "Poesia", copies = 3))
        var closed = false
        rule.setContent { MyApplicationTheme { AddEditBookScreen(null, m) { closed = true } } }
        waitFor { rule.onAllNodesWithTag("book_title_input").fetchSemanticsNodes().isNotEmpty() }
        rule.onRoot().captureRoboImage("build/telas/isbn_ficha.png")
        assertTrue(shows("Poemas") && shows(nobody))
    }

    /** O último livro pode ser salvo antes de a lista reabrir: ela não pode voltar vazia. */
    @Test fun withNothingLeft_theListClosesItself() {
        val m = model { repository.insertBook(BookEntity(title = "Iracema", author = "José de Alencar", isbn = dom, genre = "", year = 0, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1)) }
        m.checkingBooks = true
        rule.setContent { MyApplicationTheme { if (m.checkingBooks) BooksToCheckDialog(m) } }
        waitFor { !m.checkingBooks }
    }

    @Test fun fromTheListToTheForm_andBackToTheList() {
        val m = withPending()
        rule.setContent { MyApplicationTheme { MainLibraryAppContent(m) } }
        waitFor { rule.onAllNodesWithTag("checks_list").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("checks_list").performClick(); waitFor { shows("Sem título (1)") }
        rule.onNodeWithTag("check_$nobody").performClick(); waitFor { shows("Novo livro") }
        assertFalse("a lista sai da frente", shows("Sem título (1)")); assertTrue(shows(nobody))
        rule.onNodeWithTag("book_title_input").performTextInput("Poemas escolhidos"); rule.onNodeWithTag("book_author_input").performTextInput("Cora Coralina")
        rule.onNodeWithText("Salvar").performClick()
        waitFor { shows("Sem o autor (1)") && !shows("Sem título") }
        assertEquals("Cora Coralina", books().first { it.isbn == nobody }.author)

        // A capa que chega no meio da edição não apaga o que já foi escrito.
        val id = books().first { it.isbn == school }.id
        rule.onNodeWithTag("check_author_$id").performClick(); waitFor { shows("Editar livro") }
        rule.onNodeWithTag("book_author_input").performTextInput("Célia Passos")
        runBlocking { repository.fillCover(id, "/capa.jpg") }
        waitFor { m.allBooks.value.first { it.id == id }.photoPath == "/capa.jpg" }; rule.waitForIdle()
        assertTrue("o autor digitado continua lá", shows("Célia Passos"))
        rule.onNodeWithText("Salvar").performClick(); waitFor { !m.checkingBooks }
        assertEquals("Célia Passos" to "/capa.jpg", books().first { it.id == id }.let { it.author to it.photoPath })
    }

    @Test @Config(qualifiers = "w360dp-h780dp-xhdpi", fontScale = 1.4f) fun darkAndLarge() {
        com.example.ui.theme.Appearance.setMode(rule.activity, com.example.ui.theme.AppMode.ESCURO)
        val m = withPending(); m.checkingBooks = true
        rule.setContent { MyApplicationTheme { BooksToCheckDialog(m) } }
        waitFor { shows("Sem título (1)") }
        rule.onAllNodes(isDialog()).onLast().captureRoboImage("build/telas/isbn_lista_escuro.png")
        com.example.ui.theme.Appearance.setMode(rule.activity, com.example.ui.theme.AppMode.CLARO)
    }
}
