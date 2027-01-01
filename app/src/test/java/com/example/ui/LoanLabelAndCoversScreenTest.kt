package com.example.ui

import android.graphics.Bitmap
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.example.data.AppDatabase
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LibraryRepository
import com.example.data.SheetData
import com.example.data.SpreadsheetReader
import com.example.desk.DeskItem
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A foto e a etiqueta em Empréstimos, as capas que faltam no Acervo e a planilha com ISBN. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class LoanLabelAndCoversScreenTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var repository: LibraryRepository

    private fun waitFor(condition: () -> Boolean) = rule.waitUntil(5_000) { rule.waitForIdle(); condition() }
    /** Sem tela aberta, a espera do Compose procura uma por segundos a cada volta; aqui basta andar a fila da thread principal. */
    private fun waitWithoutScreen(condition: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!condition()) {
            assertTrue("demorou demais", System.nanoTime() < end)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(5)
        }
    }
    private fun shows(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun snapshot() = runBlocking { repository.createBackupSnapshot() }

    private fun open(seed: suspend () -> Unit): LibraryViewModel {
        // O relógio anda a cada empréstimo: dois no mesmo milésimo empatam na lista, e ela deixa de começar pelo mais novo.
        val clock = java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis())
        repository = LibraryRepository(androidx.room.Room.inMemoryDatabaseBuilder(rule.activity, AppDatabase::class.java).build(), clock = { clock.addAndGet(1_000) })
        runBlocking { seed() }
        return LibraryViewModel(repository)
    }
    private fun book(title: String, isbn: String = "", photo: String? = null) =
        BookEntity(title = title, author = "Machado de Assis", isbn = isbn, genre = "Romance", year = 1899, location = "", photoPath = photo, totalQuantity = 3, availableQuantity = 3)
    private fun photo(name: String, color: Int): String = File(rule.activity.filesDir, name).also { f ->
        f.outputStream().use { Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }.absolutePath

    @Test fun theReaderPhotoShows_andTheLabelOpensFromTheMenu() {
        val face = photo("ana.jpg", android.graphics.Color.rgb(200, 90, 40))
        val model = open {
            repository.insertBook(book("Dom Casmurro", "9788535914849")); repository.insertBook(book("Iracema"))
            repository.insertBorrower(BorrowerEntity(id = 1, name = "Ana Souza", type = "Aluno", identifier = "1", classRoom = "7º A", photoUri = face))
            repository.insertBorrower(BorrowerEntity(id = 2, name = "Bia Lima", type = "Aluno", identifier = "2", classRoom = "7º A"))
            assertNull(repository.lendAll(listOf(DeskItem(1)), 1)); assertNull(repository.lendAll(listOf(DeskItem(2)), 2))
        }
        rule.setContent { MyApplicationTheme { LoansTab(model) } }
        waitFor { shows("Ana Souza") && shows("Bia Lima") && shows("BI") }
        // Os empréstimos podem chegar antes dos leitores, e até lá o cartão mostra as iniciais. Depois a foto é aberta em
        // outra thread; a cor dela no meio do cartão mostra que não é um círculo vazio.
        fun orange(): Boolean {
            val face = rule.onAllNodesWithContentDescription("Foto do Leitor", useUnmergedTree = true)
            if (face.fetchSemanticsNodes().isEmpty()) return false
            val shot = face.onFirst().captureToImage().asAndroidBitmap()
            val c = shot.getPixel(shot.width / 2, shot.height / 2)
            return android.graphics.Color.red(c) > 170 && android.graphics.Color.blue(c) < 90
        }
        waitFor { Thread.sleep(50); orange() }
        rule.onRoot().captureRoboImage("build/telas/emprestimos_foto.png")
        assertFalse("com foto, nada de iniciais", rule.onAllNodesWithText("AN").fetchSemanticsNodes().isNotEmpty())

        val ana = snapshot().loans.first { it.borrowerId == 1 }
        rule.onAllNodes(SemanticsMatcher("menu do empréstimo") { n -> n.config.any { it.value.toString().contains("Mais ações deste empréstimo") } })
            .let { menus -> menus[if (snapshot().loans.maxByOrNull { it.id } == ana) 0 else menus.fetchSemanticsNodes().lastIndex].performClick() }
        waitFor { rule.onAllNodesWithTag("loan_label_btn_${ana.id}").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("loan_label_btn_${ana.id}").performClick()
        waitFor { shows("Etiqueta do empréstimo") }
        rule.onNodeWithTag("label_after").performClick(); rule.waitForIdle()
        assertTrue(shows("Começar na etiqueta 2 de 24"))
        rule.onAllNodes(isDialog()).onLast().captureRoboImage("build/telas/etiqueta_celular.png")
        rule.onNodeWithText("Fechar").performClick(); rule.waitForIdle()
        assertFalse(shows("Começar na etiqueta"))
    }

    @Test fun promotingAReservation_leavesTheLoanReadyForItsLabel() {
        val model = open {
            repository.insertBook(book("Dom Casmurro")); repository.insertBorrower(BorrowerEntity(id = 1, name = "Ana Souza", type = "Aluno", identifier = "1", classRoom = "7º A"))
            assertNull(repository.reserve(1, 1))
        }
        val lent = mutableListOf<String>()
        var refusal: String? = "nada"
        model.promoteReservationToLoan(rule.activity, snapshot().reservations.single(), onLent = { l -> lent += l.map { it.bookTitle } }) { refusal = it }
        waitWithoutScreen { refusal != "nada" }; assertNull(refusal)
        assertEquals(listOf("Dom Casmurro"), lent)
    }

    @Test fun theCatalogOffersTheMissingCovers_untilClosed() {
        AppPrefs.setCoversDismissed(rule.activity, 0)
        val model = open { repeat(12) { repository.insertBook(book("Livro $it")) } }
        rule.setContent { MyApplicationTheme { CatalogTab(model, onAddBookClick = {}, onEditBookClick = {}) } }
        waitFor { shows("Faltam as capas de 12 livros") }
        rule.onRoot().captureRoboImage("build/telas/acervo_capas.png")
        rule.onNodeWithTag("covers_close").performClick()
        waitFor { !shows("Faltam as capas") }
        assertEquals(12, AppPrefs.coversDismissed)
        AppPrefs.setCoversDismissed(rule.activity, 0)
    }

    @Test fun aCoverIsGivenOnlyToABookWithoutOne_andIsNotAnEdit() {
        open { repository.insertBook(book("Sem")); repository.insertBook(book("Com", photo = "/minha.jpg")) }
        val before = snapshot().books.associateBy { it.title }
        runBlocking {
            assertTrue(repository.fillCover(before.getValue("Sem").id, "/nova.jpg")); assertFalse(repository.fillCover(before.getValue("Sem").id, "/outra.jpg"))
            assertFalse(repository.fillCover(before.getValue("Com").id, "/nova.jpg")); assertFalse(repository.fillCover(999, "/nova.jpg"))
        }
        val after = snapshot().books.associateBy { it.title }
        assertEquals(before.getValue("Sem").copy(photoPath = "/nova.jpg"), after["Sem"]); assertEquals(before["Com"], after["Com"])
    }

    private fun import(model: LibraryViewModel, vararg text: String): String? {
        var said: String? = "nada"
        val sheets = text.map { SheetData("Aba", SpreadsheetReader.read("a.csv", it.toByteArray()).single().rows) }
        model.importBooks(rule.activity, sheets) { said = it?.summary() }
        waitWithoutScreen { said != "nada" }
        return said
    }

    @Test fun theSheetKeepsTheIsbn_andCompletesWhatWasImportedBefore() {
        val model = open { }
        assertEquals("2 livros importados.", import(model, "Instruções\nLeia antes", "Titulo,Autor\nDom Casmurro,Machado de Assis\nIracema,José de Alencar"))
        assertEquals("1 livro importado. 2 já estavam no acervo e não foram repetidos. 2 deles foram completados pela planilha.",
            import(model, "Titulo,Autor,ISBN\nDom Casmurro,Machado de Assis,9788535914849\nIracema,José de Alencar,9780306406157\nSenhora,José de Alencar,"))
        assertEquals(mapOf("Dom Casmurro" to "9788535914849", "Iracema" to "9780306406157", "Senhora" to ""), snapshot().books.associate { it.title to it.isbn })
    }

    @Test @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 1.3f) fun theReadersTitleIsWhole() {
        val model = open { repository.insertBorrower(BorrowerEntity(id = 1, name = "Ana Souza", type = "Aluno", identifier = "1", classRoom = "7º A")) }
        rule.setContent { MyApplicationTheme { BorrowersTab(model) } }
        waitFor { shows("Ana Souza") }
        rule.onRoot().captureRoboImage("build/telas/leitores_titulo.png")
        rule.onNodeWithContentDescription("Novo leitor").assertExists()
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        rule.onAllNodesWithText("Leitores")[0].fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!(layouts)
        assertFalse("o título não pode ser cortado", layouts.single().isLineEllipsized(0))
    }
}
