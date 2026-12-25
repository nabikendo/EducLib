package com.example.desktop

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import com.example.data.RENEWAL_DAYS
import java.nio.file.Files
import org.junit.Rule
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Na tela de Empréstimos do computador, o motivo aparece no lugar do botão Renovar. */
class DesktopRenewalTest {
    @get:Rule val rule = createComposeRule()
    private val dir = Files.createTempDirectory("educlib-renovar-tela")
    private var now = System.currentTimeMillis()
    private val store = LibraryStore(dir.resolve("biblioteca.json")) { now }
    private val prefs = DesktopPreferences(dir).apply { welcomeDone = true; lastSeenNews = AppVersion.NAME }

    @AfterTest fun cleanUp() { dir.toFile().deleteRecursively() }

    private fun reader(name: String, id: String) = store.saveBorrower(BorrowerEntity(name = name, type = "Aluno", identifier = id, classRoom = "7º A"))

    /** Ana pegou o livro há [lentDaysAgo] dias. Devolve o número do livro. */
    private fun lend(lentDaysAgo: Int = 0): Int {
        val book = store.saveBook(BookEntity(title = "Dom Casmurro", author = "Machado", genre = "", year = 1899, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1))
        now -= lentDaysAgo * DAY_MS
        store.lend(book, reader("Ana Souza", "1"))
        now += lentDaysAgo * DAY_MS
        return book
    }

    private fun showLoans() {
        rule.setContent { DesktopTheme(prefs) { DesktopRoot(store, dir, prefs = prefs) } }
        rule.waitForIdle()
        rule.onNodeWithText("Empréstimos").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Dom Casmurro").assertExists()
    }

    @Test fun onTimeLoanIsRenewedAndTheReasonReplacesTheButtonWhenSomeoneWaits() {
        val book = lend()
        val due = store.data.value.loans.single().dueDate
        showLoans()
        rule.onNodeWithText("Renovar").performClick()
        rule.waitForIdle()
        assertEquals(due + RENEWAL_DAYS * DAY_MS, store.data.value.loans.single().dueDate)

        rule.runOnIdle { store.reserve(book, reader("Bia Lima", "2")) }
        rule.waitForIdle()
        rule.onNodeWithText("Não dá para renovar: Bia Lima está na fila deste livro. Veja em Reservas.").assertExists()
        rule.onNodeWithText("Renovar").assertDoesNotExist()
    }

    @Test fun lateLoanShowsTheReasonInPlaceOfTheButton() {
        lend(lentDaysAgo = 10)
        showLoans()
        rule.onNodeWithText("Não dá para renovar um livro atrasado. Registre a devolução.").assertExists()
        rule.onNodeWithText("Renovar").assertDoesNotExist()
        rule.onNodeWithText("Avisar").assertExists()
    }
}
