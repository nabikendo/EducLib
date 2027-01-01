package com.example.ui

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.AppDatabase
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import com.example.data.LibraryRepository
import com.example.data.RENEWAL_DAYS
import com.example.desk.DeskItem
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

/** No cartão do empréstimo, o motivo aparece no lugar do botão Renovar. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class LoanRenewalCardTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var model: LibraryViewModel
    private lateinit var repository: LibraryRepository
    private var now = System.currentTimeMillis()

    private fun waitFor(condition: () -> Boolean) = rule.waitUntil(5_000) { rule.waitForIdle(); condition() }
    private fun shows(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun loan() = runBlocking { repository.createBackupSnapshot().loans.single() }

    /** Ana pegou o livro há [lentDaysAgo] dias; com [waiting], a Bia está na fila. [search] é a busca aberta no Acervo. */
    private fun open(copies: Int = 1, lentDaysAgo: Int = 0, waiting: Boolean = false, search: String = "") {
        repository = LibraryRepository(androidx.room.Room.inMemoryDatabaseBuilder(rule.activity, AppDatabase::class.java).build(), clock = { now })
        runBlocking {
            repository.insertBook(BookEntity(id = 1, title = "Dom Casmurro", author = "Machado", genre = "", year = 1899, location = "", photoPath = null, totalQuantity = copies, availableQuantity = copies))
            repository.insertBorrower(BorrowerEntity(id = 1, name = "Ana Souza", type = "Aluno", identifier = "1", classRoom = "7º A"))
            repository.insertBorrower(BorrowerEntity(id = 2, name = "Bia Lima", type = "Aluno", identifier = "2", classRoom = "7º A"))
            now -= lentDaysAgo * DAY_MS
            assertNull(repository.lendAll(listOf(DeskItem(1)), 1))
            now += lentDaysAgo * DAY_MS
            if (waiting) assertNull(repository.reserve(1, 2))
        }
        model = LibraryViewModel(repository)
        model.searchBooks(search)
        rule.setContent { com.example.ui.theme.MyApplicationTheme { LoansTab(model) } }
        waitFor { shows("Ana Souza") }
    }

    @Test fun onTimeLoanIsRenewedFromTheCard() {
        open()
        val before = loan().dueDate
        rule.onNodeWithText("Renovar").performClick()
        waitFor { loan().dueDate != before }
        assertEquals(before + RENEWAL_DAYS * DAY_MS, loan().dueDate)
        waitFor { shows("renovado 1x") }
    }

    @Test fun whoIsWaitingShowsInPlaceOfTheButton() {
        // Nem uma busca aberta no Acervo, que não acha este livro, esconde o motivo.
        open(waiting = true, search = "Iracema")
        waitFor { shows("Não dá para renovar: Bia Lima está na fila deste livro. Veja em Reservas.") }
        rule.onNodeWithText("Renovar").assertDoesNotExist()
        assertEquals("o botão do topo e o do cartão", 2, rule.onAllNodesWithText("Devolver").fetchSemanticsNodes().size)
    }

    @Test fun lateLoanShowsTheReasonInPlaceOfTheButton() {
        open(lentDaysAgo = 10)
        waitFor { shows("Não dá para renovar um livro atrasado. Registre a devolução.") }
        assertTrue(shows("Atrasado há 3 dias"))
        rule.onNodeWithText("Renovar").assertDoesNotExist()
    }

    @Test fun aSearchInTheCatalogDoesNotHideTheFreeCopies() {
        // Dois exemplares: um com a Ana e o outro livre para a Bia.
        open(copies = 2, waiting = true, search = "Iracema")
        waitFor { model.reservations.value.isNotEmpty() && model.allBooks.value.isNotEmpty() }
        rule.waitForIdle()
        rule.onNodeWithText("Renovar").assertExists()
        assertFalse(shows("Não dá para renovar"))
        // Pelo mesmo motivo, a reserva da Bia dizia que esperava um exemplar que já estava na estante.
        rule.onNodeWithText("Reservas").performClick()
        waitFor { shows("Bia Lima") }
        assertTrue(shows("Exemplar disponível"))
    }
}
