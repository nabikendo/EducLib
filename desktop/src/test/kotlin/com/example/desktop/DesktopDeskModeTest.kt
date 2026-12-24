package com.example.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.PasswordHasher
import java.nio.file.Files
import org.junit.Rule
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** O modo balcão do computador inteiro: abrir com senha, atender com o leitor USB e sair só com a senha. */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class DesktopDeskModeTest {
    @get:Rule val rule = createComposeRule()
    private val dir = Files.createTempDirectory("educlib-balcao")
    private val store = LibraryStore(dir.resolve("biblioteca.json"))
    private val prefs = DesktopPreferences(dir).apply { welcomeDone = true; lastSeenNews = AppVersion.NAME }

    @AfterTest fun cleanUp() { dir.toFile().deleteRecursively() }

    private fun show() = rule.setContent { DesktopTheme(prefs) { DesktopRoot(store, dir, prefs = prefs) } }
    private fun SemanticsNodeInteraction.read(code: String) { performTextInput(code); rule.waitForIdle(); performKeyInput { pressKey(Key.Enter) }; rule.waitForIdle() }

    @Test fun lendsAndReturnsWithTheUsbReader_andThereIsNothingElseOnScreen() {
        val book = store.saveBook(BookEntity(title = "Capitães da Areia", author = "Jorge Amado", genre = "", year = 1937, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1, isbn = "9788535914061"))
        store.saveBorrower(BorrowerEntity(name = "Ana Souza", type = "Aluno", identifier = "2024001", classRoom = "8º A"))
        prefs.deskMode = true
        show()
        rule.onNodeWithText("Ajustes").assertDoesNotExist()
        rule.onNodeWithText("Acervo").assertDoesNotExist()
        rule.onNodeWithTag("confirmar_emprestimo").assertIsNotEnabled()

        val reader = rule.onNodeWithTag("campo_leitor")
        reader.assertIsFocused()
        reader.read("2024001")
        reader.read("9788535914061")
        rule.onNodeWithTag("confirmar_emprestimo").performClick()
        rule.waitForIdle()
        assertEquals(book, store.data.value.loans.single().bookId)
        rule.onNodeWithTag("aviso_balcao").assertTextContains("Ana Souza levou 1 livro.", substring = true)
        rule.onNodeWithTag("campo_leitor").assertIsFocused()

        rule.onNodeWithTag("balcao_devolver").performClick()
        rule.waitForIdle()
        val returned = rule.onNodeWithTag("campo_devolvidos")
        returned.assertIsFocused()
        returned.read("9788535914061")
        rule.onNodeWithTag("confirmar_devolucao").performClick()
        rule.waitForIdle()
        assertNotNull(store.data.value.loans.single().returnDate)

        rule.onNodeWithTag("desfazer_balcao").performClick()
        rule.waitForIdle()
        assertNull(store.data.value.loans.single().returnDate)
        rule.onNodeWithTag("campo_devolvidos").assertIsFocused()
    }

    @Test fun leavingNeedsThePin_andClosingTheAppDoesNotLeave() {
        prefs.deskPin = PasswordHasher.hash("4821")
        prefs.deskMode = true
        assertTrue(DesktopPreferences(dir).deskMode, "abrir de novo continua no balcão")
        assertFalse(Files.readString(dir.resolve("preferencias.properties")).contains("4821"))
        show()
        rule.onNodeWithTag("sair_balcao").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("senha_sair").performTextInput("1111")
        rule.onNodeWithTag("confirmar_saida").performClick()
        rule.waitUntil(10_000) { runCatching { rule.onNodeWithText("Senha incorreta.").assertExists() }.isSuccess }
        assertTrue(prefs.deskMode)
        assertEquals(1, DesktopPreferences(dir).deskPinMistakes, "o erro fica guardado para a próxima abertura")
        rule.onNodeWithTag("senha_sair").performTextInput("4821")
        rule.onNodeWithTag("confirmar_saida").performClick()
        rule.waitUntil(10_000) { !prefs.deskMode }
        rule.waitForIdle()
        rule.onNodeWithText("Ajustes").assertExists()
        assertFalse(DesktopPreferences(dir).deskMode)
        assertEquals(0, DesktopPreferences(dir).deskPinMistakes)
    }

    @Test fun openingCreatesThePin_beforeEnteringTheDesk() {
        show()
        rule.onNodeWithText("Empréstimos").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Modo balcão").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("abrir_balcao").assertIsNotEnabled()
        rule.onNodeWithTag("senha_nova").performTextInput("4821")
        rule.onNodeWithTag("senha_repetida").performTextInput("4822")
        rule.waitForIdle()
        rule.onNodeWithTag("abrir_balcao").assertIsNotEnabled()
        rule.onNodeWithTag("senha_repetida").performKeyInput { pressKey(Key.Backspace) }
        rule.onNodeWithTag("senha_repetida").performTextInput("1")
        rule.waitForIdle()
        rule.onNodeWithTag("abrir_balcao").performClick()
        rule.waitUntil(10_000) { prefs.deskMode }
        assertTrue(PasswordHasher.verify("4821", prefs.deskPin))
        rule.waitForIdle()
        rule.onNodeWithTag("sair_balcao").assertExists()
    }
}
