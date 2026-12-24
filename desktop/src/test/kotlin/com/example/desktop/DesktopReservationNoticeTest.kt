package com.example.desktop

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import java.nio.file.Files
import org.junit.Rule
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Quando o livro volta, a mensagem para o próximo da fila abre pronta no computador também. */
class DesktopReservationNoticeTest {
    @get:Rule val rule = createComposeRule()
    private val dir = Files.createTempDirectory("educlib-aviso-reserva")
    private val store = LibraryStore(dir.resolve("biblioteca.json"))
    private val prefs = DesktopPreferences(dir).apply { welcomeDone = true; lastSeenNews = AppVersion.NAME }

    @AfterTest fun cleanUp() { dir.toFile().deleteRecursively() }

    private fun show() { rule.setContent { DesktopTheme(prefs) { DesktopRoot(store, dir, prefs = prefs) } }; rule.waitForIdle() }
    private fun book(title: String) = store.saveBook(BookEntity(title = title, author = "Autoria", genre = "", year = 1899, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1))
    private fun reader(name: String, id: String, phone: String = "") = store.saveBorrower(BorrowerEntity(name = name, type = "Aluno", identifier = id, classRoom = "7º A", phone = phone))
    private fun giveBack(vararg books: Int) { rule.runOnIdle { store.returnAll(store.data.value.loans.filter { it.returnDate == null && it.bookId in books }.map { it.id }) }; rule.waitForIdle() }

    @Test fun returningABookOpensTheMessageForTheNextInTheQueue() {
        val dom = book("Dom Casmurro")
        val carla = reader("Carla Dias", "3")
        store.lend(dom, carla)
        store.reserve(dom, reader("Ana Souza", "1", "(63) 98888-7777"))
        show()
        rule.onNodeWithText("Abrir no WhatsApp").assertDoesNotExist()
        giveBack(dom)
        rule.onNodeWithText("Separe “Dom Casmurro” para Ana Souza").assertExists()
        rule.onNodeWithText("Olá, Ana! Aqui é da biblioteca da escola.", substring = true).assertExists()
        rule.onNodeWithText("(63) 98888-7777").assertExists()
        rule.onNodeWithText("Para o responsável").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("reservado por Ana Souza (turma 7º A)", substring = true).assertExists()
        rule.onNodeWithText("Fechar").performClick()
        rule.waitForIdle()
        assertTrue(store.reached.value.isEmpty())
        rule.onNodeWithText("Abrir no WhatsApp").assertDoesNotExist()
    }

    @Test fun deskReturnsWaitForWhoLeavesTheDesk() {
        val dom = book("Dom Casmurro")
        val iracema = book("Iracema")
        val carla = reader("Carla Dias", "3")
        store.lend(dom, carla)
        store.lend(iracema, carla)
        val ana = store.reserve(dom, reader("Ana Souza", "1"))
        store.reserve(iracema, reader("Bruno Reis", "2"))
        prefs.deskMode = true
        show()
        giveBack(dom, iracema)
        rule.onNodeWithText("Livros reservados").assertDoesNotExist()
        rule.runOnIdle { prefs.deskMode = false }
        rule.waitForIdle()
        rule.onNodeWithText("Livros reservados").assertExists()
        rule.onNodeWithTag("avisar_reserva_$ana").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Olá, Ana!", substring = true).assertExists()
    }

    @Test fun undoLendingOrCancellingTakesTheNoticeAway() {
        val dom = book("Dom Casmurro")
        store.lend(dom, reader("Carla Dias", "3"))
        val first = store.reserve(dom, reader("Ana Souza", "1"))
        val step = store.undoable("Devolução") { store.returnAll(store.data.value.loans.map { it.id }) }!!
        assertEquals(setOf(first), store.reached.value)
        assertTrue(store.undo(step))
        assertTrue(store.reached.value.isEmpty())
        store.returnAll(store.data.value.loans.map { it.id })
        store.promoteReservation(first)
        assertTrue(store.reached.value.isEmpty())
    }
}
