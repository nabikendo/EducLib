package com.example.ui

import android.view.WindowManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.fragment.app.FragmentActivity
import com.example.data.AppDatabase
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import com.example.data.LibraryRepository
import com.example.security.AppLock
import com.example.security.DeskMode
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.After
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

/** O app aberto no modo balcão: só empréstimo e devolução, com as regras de sempre. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class DeskModePageTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var model: LibraryViewModel
    private lateinit var repository: LibraryRepository

    @After fun leave() = DeskMode.stop(rule.activity)

    private fun open() {
        repository = LibraryRepository(androidx.room.Room.inMemoryDatabaseBuilder(rule.activity, AppDatabase::class.java).build())
        runBlocking {
            repository.insertBook(BookEntity(title = "Capitães da Areia", author = "Jorge Amado", genre = "", year = 1937, location = "", photoPath = null, totalQuantity = 2, availableQuantity = 2, isbn = "9788535914061"))
            repository.insertBorrower(BorrowerEntity(name = "Ana Souza", type = "Aluno", identifier = "2024001", classRoom = "8º A"))
            repository.insertBorrower(BorrowerEntity(name = "Bia Lima", type = "Aluno", identifier = "2024002", classRoom = "8º A", blockedUntil = System.currentTimeMillis() + DAY_MS))
        }
        model = LibraryViewModel(repository)
        model.openDesk(rule.activity)
        rule.setContent { LibraryApp(model) }
        waitFor { model.allBooks.value.isNotEmpty() && model.allBorrowers.value.size == 2 }
        rule.waitForIdle()
    }

    /** O ViewModel responde pela fila da tela principal, que no Robolectric só anda com waitForIdle. */
    private fun waitFor(condition: () -> Boolean) = rule.waitUntil(5_000) { rule.waitForIdle(); condition() }

    private fun read(field: String, code: String) {
        rule.onNodeWithTag(field).performClick()
        rule.onNodeWithTag(field).performTextInput(code)
        rule.waitForIdle()
        rule.onNodeWithTag(field).performKeyInput { pressKey(Key.Enter) }
        rule.waitForIdle()
    }

    @Test fun onlyLendingAndReturning_andTheScreenStaysOn() {
        open()
        rule.onNodeWithText("Balcão").assertExists()
        listOf("Acervo", "Leitores", "Ajustes").forEach { rule.onNodeWithText(it).assertDoesNotExist() }
        assertTrue(rule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0)
        rule.onRoot().captureRoboImage("build/telas/balcao-emprestar.png")

        read("campo_leitor", "2024001")
        read("campo_leitor", "9788535914061")
        rule.onRoot().captureRoboImage("build/telas/balcao-pronto.png")
        rule.onNodeWithTag("confirmar_emprestimo").assertIsEnabled().performClick()
        waitFor { model.loans.value.size == 1 }
        waitFor { rule.onAllNodesWithText("Ana Souza levou 1 livro.", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("confirmar_emprestimo").assertIsNotEnabled()

        rule.onNodeWithTag("balcao_devolver").performClick()
        rule.waitForIdle()
        read("campo_leitor", "2024001")
        rule.onNodeWithTag("confirmar_devolucao").assertIsEnabled().performClick()
        waitFor { model.loans.value.single().returnDate != null }
        waitFor { rule.onAllNodesWithText("Livro devolvido.").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("desfazer_balcao").performClick()
        waitFor { model.loans.value.single().returnDate == null }
        waitFor { rule.onAllNodesWithText("Devolução desfeita.").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test @Config(qualifiers = "w1100dp-h700dp-hdpi") fun blockedReaderIsRefused_andNobodyIsRegisteredHere() {
        open()
        read("campo_leitor", "2024002")
        rule.onNodeWithText("Bia Lima está bloqueado(a) por atraso.").assertExists()
        rule.onNodeWithTag("confirmar_emprestimo").assertIsNotEnabled()
        rule.onRoot().captureRoboImage("build/telas/balcao-tablet.png")
        rule.onNodeWithTag("limpar_balcao").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("campo_leitor").performTextInput("Pessoa Nova")
        rule.waitForIdle()
        rule.onNodeWithText("Cadastrar", substring = true).assertDoesNotExist()
    }

    @Test fun aReservedBookIsSetAside_andTheMessageWaitsForWhoLeavesTheDesk() {
        open()
        runBlocking {
            repository.insertBorrower(BorrowerEntity(name = "Caio Melo", type = "Aluno", identifier = "2024003", classRoom = "8º A", phone = "(63) 98888-7777"))
            val (book, ana, caio) = Triple(repository.createBackupSnapshot().books.single(), reader("Ana Souza"), reader("Caio Melo"))
            repository.updateBook(book.copy(totalQuantity = 1, availableQuantity = 1))
            assertNull(repository.lendAll(listOf(com.example.desk.DeskItem(book.id)), ana))
            assertNull(repository.reserve(book.id, caio))
        }
        waitFor { model.reservations.value.size == 1 && model.loans.value.size == 1 && model.allBooks.value.single().availableQuantity == 0 }
        rule.onNodeWithTag("balcao_devolver").performClick()
        rule.waitForIdle()
        read("campo_leitor", "2024001")
        rule.onNodeWithTag("confirmar_devolucao").performClick()
        waitFor { rule.onAllNodesWithText("Livro devolvido. Separe “Capitães da Areia”: está reservado.").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Caio", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Abrir no WhatsApp").assertDoesNotExist()
        assertEquals("a mensagem espera a saída do balcão", 1, model.reached.value.size)

        rule.onNodeWithTag("desfazer_balcao").performClick()
        waitFor { model.reached.value.isEmpty() }
    }

    private suspend fun reader(name: String) = repository.createBackupSnapshot().borrowers.single { it.name == name }.id

    @Test fun backDoesNotLeave_andTheModeSurvivesARestart() {
        open()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertFalse(rule.activity.isFinishing)
        rule.onNodeWithTag("aviso_balcao").assertTextContains("toque em Sair", substring = true)
        DeskMode.load(rule.activity)
        assertTrue(DeskMode.active)
    }

    @Test fun leavingAsksForTheDeviceLock_exceptWhenThereIsNone() {
        val activity = org.robolectric.Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
        val keyguard = org.robolectric.Shadows.shadowOf(activity.getSystemService(android.app.KeyguardManager::class.java))
        var left = 0
        AppLock.confirm(activity, "Sair do modo balcão", onProblem = {}) { left++ }
        assertEquals("sem PIN no aparelho não há o que conferir", 1, left)
        keyguard.setIsDeviceSecure(true)
        AppLock.confirm(activity, "Sair do modo balcão", onProblem = {}) { left++ }
        assertEquals("com PIN, só depois da verificação", 1, left)
    }
}
