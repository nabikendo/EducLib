package com.example.desktop

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import com.example.desk.DeskItem
import com.example.desk.readCode
import com.example.print.SheetKind
import com.example.print.drawLoanLabel
import com.example.print.justLent
import com.example.print.loanLabelsOf
import com.example.print.loanLabelsPdf
import com.example.print.renderSheet
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import org.junit.Rule
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A etiqueta que vai no livro emprestado: o que ela diz, onde sai na folha e quando a janela dela abre. */
class LoanLabelTest {
    @get:Rule val rule = createComposeRule()
    private val dir = Files.createTempDirectory("educlib-etiqueta")
    private val store = LibraryStore(dir.resolve("biblioteca.json"))
    private val prefs = DesktopPreferences(dir)
    private val measurer = TextMeasurer(createFontFamilyResolver(), Density(1f), LayoutDirection.Ltr)

    @AfterTest fun cleanUp() { dir.toFile().deleteRecursively() }

    private fun book(id: Int, title: String, isbn: String = "", copies: Int = 5) =
        BookEntity(id = id, title = title, author = "Machado de Assis", isbn = isbn, genre = "Romance", year = 1899, location = "", photoPath = null, totalQuantity = copies, availableQuantity = copies)
    private fun loan(id: Int, book: BookEntity, reader: String = "Maria Fernanda de Albuquerque Cavalcanti", quantity: Int = 1, group: String = "Aluno - 7º A") =
        LoanEntity(id = id, bookId = book.id, bookTitle = book.title, bookAuthor = book.author, borrowerName = reader, borrowerClass = group, loanDate = 1_767_100_000_000, dueDate = 1_767_700_000_000, returnDate = null, borrowerId = 1, quantity = quantity)
    private fun shows(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(text: String) = rule.waitUntil(5_000) { rule.waitForIdle(); shows(text) }
    private fun picture(name: String) = File("build/telas").apply { mkdirs() }.let { ImageIO.write(rule.onAllNodes(isDialog()).onLast().captureToImage().toAwtImage(), "png", File(it, "$name.png")) }

    @Test fun oneLabelPerCopy_andTheDeskReadsItsCode() {
        val dom = book(1, "Dom Casmurro", "978-85-359-1484-9")
        val labels = loanLabelsOf(listOf(loan(1, dom, "Rui Lima", quantity = 3, group = "Prof - Sem Turma"), loan(2, book(2, "Iracema"))), listOf(dom, book(2, "Iracema")))
        assertEquals(listOf("exemplar 1 de 3", "exemplar 2 de 3", "exemplar 3 de 3", ""), labels.map { it.copy })
        assertEquals("Professor", labels[0].group); assertEquals("7º A", labels[3].group)
        // A folha começa na segunda etiqueta; o que o leitor de código lê é o livro.
        val page = renderSheet(SheetKind.LABELS, 2) { if (it > 0) drawLoanLabel(labels[0], measurer) }
        val pixels = page.toAwtImage().getRGB(0, 0, page.width, page.height, null, 0, page.width)
        val code = MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(page.width, page.height, pixels)))).text
        assertEquals("9788535914849", code)
        assertTrue(readCode(code, emptyList(), listOf(dom)).toString().contains("Dom Casmurro"))
    }

    @Test fun thePdfFollowsTheSheet_andLongTextsFit() {
        val long = book(1, "Memórias póstumas de Brás Cubas e outras histórias do Rio de Janeiro antigo em edição comentada para a escola", "9788535914849")
        fun pages(n: Int, start: Int): ByteArray = loanLabelsPdf(loanLabelsOf(List(n) { loan(it, long, quantity = 1) }, listOf(long)), start)
        fun ByteArray.count() = Regex("/Type\\s*/Page\\b").findAll(toString(Charsets.ISO_8859_1)).count()
        assertEquals(1, pages(1, 0).count()); assertEquals(1, pages(4, 20).count()); assertEquals(2, pages(5, 20).count()); assertEquals(2, pages(25, 0).count())
        File("build/telas").apply { mkdirs() }.resolve("etiqueta-emprestimo.pdf").writeBytes(
            loanLabelsPdf(loanLabelsOf(listOf(loan(1, long, quantity = 2), loan(2, book(2, "Iracema"), "Ana"), loan(3, book(9, "Livro apagado"))), listOf(long, book(2, "Iracema"))), 22)
        )
    }

    @Test fun justLent_isTheNewestLoanOfEachBook() {
        val a = book(1, "A"); val b = book(2, "B")
        val loans = listOf(loan(1, a).copy(loanDate = 10), loan(2, a).copy(loanDate = 20), loan(3, b).copy(loanDate = 5), loan(4, b).copy(loanDate = 9, returnDate = 9), loan(5, b).copy(loanDate = 99, borrowerId = 7))
        assertEquals(listOf(2, 3), loans.justLent(1, listOf(1, 2, 2)).map { it.id })
    }

    private fun seed() {
        store.saveBook(book(0, "Dom Casmurro", "9788535914849")); store.saveBook(book(0, "Iracema"))
        store.saveBorrower(BorrowerEntity(name = "Ana Souza", type = "Aluno", identifier = "1", classRoom = "7º A"))
    }

    @Test fun lendingOpensTheLabel_andTheNextSheetStartsWhereThisOneStopped() {
        seed()
        var closed = false
        rule.setContent {
            DesktopTheme(prefs) { val data by store.data.collectAsState(); if (!closed) LendDialog(data.books.first(), data, store, prefs, { _, block -> block() }) { closed = true } }
        }
        rule.onNodeWithTag("campo_leitor").performClick(); waitFor("Ana Souza")
        rule.onNodeWithText("Ana Souza", substring = true).performClick(); waitFor("Devolver até")
        picture("emprestar-com-etiqueta")
        rule.onAllNodesWithText("Emprestar").onLast().performClick()
        waitFor("Etiqueta do empréstimo")
        assertEquals(1, store.data.value.loans.size); assertFalse(closed)
        assertTrue(rule.onAllNodesWithContentDescription("Etiqueta de Dom Casmurro, com Ana Souza, 7º A", substring = true).fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithContentDescription("Próxima etiqueta da folha").performClick(); waitFor("Começar na etiqueta 2 de 24")
        picture("etiqueta-computador")
        rule.onNodeWithText("Fechar").performClick(); rule.waitForIdle()
        assertTrue(closed); assertEquals(0, prefs.labelStart, "só anda quando imprime")
    }

    @Test fun withTheOptionOff_lendingJustCloses_andTheListStillHasTheLabel() {
        seed()
        val data0 = store.data.value
        prefs.loanLabelOff = true
        store.lendAll(listOf(DeskItem(data0.books.last().id)), data0.borrowers.single().id)
        rule.setContent {
            DesktopTheme(prefs) { val data by store.data.collectAsState(); LoansScreen(data, store, prefs, { _, block -> block() }, { _, block -> block() }) }
        }
        waitFor("Iracema")
        rule.onNodeWithContentDescription("Etiqueta do empréstimo").performClick()
        waitFor("Começar na etiqueta 1 de 24"); assertTrue(shows("Salvar PDF"))
    }
}
