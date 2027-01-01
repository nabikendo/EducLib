package com.example.ui

import android.content.Intent
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.AppDatabase
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import com.example.data.LibraryRepository
import com.example.desk.DeskItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Da devolução à conversa no WhatsApp: a mensagem do próximo da fila abre pronta, e só a pessoa envia. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class ReservationNoticeFlowTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var model: LibraryViewModel
    private lateinit var repository: LibraryRepository

    private fun waitFor(condition: () -> Boolean) = rule.waitUntil(5_000) { rule.waitForIdle(); condition() }
    private fun shows(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    /** Dois livros de um exemplar com a Carla; Ana espera o primeiro e Bruno, o segundo. */
    private fun open(blockedAna: Boolean = false) {
        repository = LibraryRepository(androidx.room.Room.inMemoryDatabaseBuilder(rule.activity, AppDatabase::class.java).build())
        runBlocking {
            listOf("Dom Casmurro", "Iracema").forEachIndexed { i, title ->
                repository.insertBook(BookEntity(id = i + 1, title = title, author = "Autoria", genre = "", year = 1899, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1))
            }
            repository.insertBorrower(BorrowerEntity(id = 1, name = "Ana Souza", type = "Aluno", identifier = "1", classRoom = "7º A", phone = "(63) 98888-7777"))
            repository.insertBorrower(BorrowerEntity(id = 2, name = "Bruno Reis", type = "Aluno", identifier = "2", classRoom = "7º A"))
            repository.insertBorrower(BorrowerEntity(id = 3, name = "Carla Dias", type = "Aluno", identifier = "3", classRoom = "7º A"))
            assertNull(repository.lendAll(listOf(DeskItem(1), DeskItem(2)), 3))
            assertNull(repository.reserve(1, 1))
            assertNull(repository.reserve(2, 2))
            if (blockedAna) repository.updateBorrower(repository.createBackupSnapshot().borrowers.single { it.id == 1 }.copy(blockedUntil = System.currentTimeMillis() + 5 * DAY_MS))
        }
        model = LibraryViewModel(repository)
        rule.setContent { com.example.ui.theme.MyApplicationTheme { ReadyReservationsPrompt(model) } }
        rule.waitForIdle()
    }

    private fun giveBack(vararg books: Int) {
        val ids = runBlocking { repository.createBackupSnapshot().loans.filter { it.bookId in books }.map { it.id } }
        var done = false
        rule.runOnUiThread { model.returnAll(rule.activity, ids) { done = it } }
        waitFor { done }
    }

    @Test fun returningABookOpensTheMessageForTheNextInTheQueue() {
        open()
        giveBack(1)
        waitFor { shows("Olá, Ana! Aqui é da biblioteca da escola. O livro “Dom Casmurro”") }
        assertTrue(shows("Separe “Dom Casmurro” para Ana Souza"))
        assertNull("nada sai antes de a pessoa tocar", shadowOf(rule.activity).nextStartedActivity)

        rule.onNodeWithText("Abrir no WhatsApp").performClick()
        rule.waitForIdle()
        val opened = shadowOf(rule.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, opened.action)
        assertTrue(opened.dataString!!.startsWith("https://api.whatsapp.com/send?phone=5563988887777&text=Ol%C3%A1%2C%20Ana"))
        waitFor { model.reached.value.isEmpty() && !shows("Abrir no WhatsApp") }
    }

    @Test fun twoBooksBackShowTheList_andSendingOneLeavesTheOther() {
        open()
        giveBack(1, 2)
        waitFor { shows("Livros reservados") && shows("Bruno Reis") }
        val ana = runBlocking { repository.createBackupSnapshot().reservations.single { it.borrowerId == 1 }.id }
        rule.onNodeWithTag("avisar_reserva_$ana").performClick()
        waitFor { shows("Olá, Ana!") }
        rule.onNodeWithText("Abrir no WhatsApp").performClick()
        waitFor { shows("Olá, Bruno!") }
        assertTrue("sem telefone, a pessoa escolhe o contato", shows("Sem número, o WhatsApp abre para você escolher o contato."))
        rule.onNodeWithText("Cancelar").performClick()
        waitFor { model.reached.value.isEmpty() }
    }

    @Test fun aBlockedReaderIsNotCalled_andTheReasonShows() {
        open(blockedAna = true)
        giveBack(1)
        waitFor { shows("Ana Souza está bloqueado(a) por atraso") }
        rule.onNodeWithText("Avisar").assertDoesNotExist()
        rule.onNodeWithText("Fechar").performClick()
        waitFor { model.reached.value.isEmpty() }
    }

    @Test fun undoingTheReturnTakesTheMessageAway() {
        open()
        giveBack(1)
        waitFor { shows("Olá, Ana!") }
        rule.runOnUiThread { model.undoLast(rule.activity) {} }
        waitFor { model.reached.value.isEmpty() && !shows("Olá, Ana!") }
    }
}
