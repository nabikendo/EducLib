package com.example.desk

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class TokenFieldTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var chosen by mutableStateOf<List<TokenOption>>(emptyList())
    private val people = listOf(TokenOption(1, "Ana Souza"), TokenOption(2, "Bruno Lima"), TokenOption(3, "Carla Conceição"), TokenOption(4, "Iracema", enabled = false))
    private val field get() = rule.onNodeWithTag("campo_x")

    private fun show(single: Boolean = false) = rule.setContent {
        MyApplicationTheme { TokenField("Pessoas", "Escolha", people, chosen, { chosen = it }, single = single, tag = "x") }
    }
    private fun press(keys: List<Key>) { field.performKeyInput { keys.forEach { pressKey(it) } }; rule.waitForIdle() }

    @Test fun keyboardAlone_picksSeveral_andBackspaceTakesTheLastOut() {
        show()
        field.performClick()
        press(listOf(Key.Enter, Key.DirectionDown, Key.DirectionDown, Key.Enter))
        assertEquals(listOf(1, 3), chosen.map { it.id })
        press(listOf(Key.Backspace))
        assertEquals(listOf(1), chosen.map { it.id })
        press(listOf(Key.DirectionDown, Key.Enter))
        assertEquals("o item sem exemplar não entra", listOf(1), chosen.map { it.id })
        press(listOf(Key.Escape))
        rule.onNodeWithText("Bruno Lima").assertDoesNotExist()
    }

    @Test fun typing_filters_andEnterPicksTheFirst_thenClearsTheText() {
        show()
        field.performClick()
        field.performTextInput("conceicao")
        rule.waitForIdle()
        rule.onNodeWithText("Bruno Lima").assertDoesNotExist()
        press(listOf(Key.Enter))
        assertEquals(listOf(3), chosen.map { it.id })
        rule.onNodeWithText("Bruno Lima").assertExists()
        rule.onNodeWithContentDescription("Tirar Carla Conceição").performClick()
        assertEquals(emptyList<Int>(), chosen.map { it.id })
    }

    @Test fun single_replacesTheChoice_andCloses() {
        show(single = true)
        field.performClick()
        rule.onNodeWithText("Ana Souza").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Bruno Lima").assertDoesNotExist()
        press(listOf(Key.DirectionDown))
        rule.onNodeWithText("Bruno Lima").performClick()
        assertEquals(listOf(2), chosen.map { it.id })
    }

    /** O leitor USB digita o código e aperta Enter, sempre no campo em que o cursor já estava. */
    @Test fun usbReader_fillsBothFields_andNeverPicksALookAlike() {
        val ana = BorrowerEntity(1, "Ana Souza", "Aluno", "20240011", classRoom = "8º A")
        val bia = BorrowerEntity(2, "Bia Lima", "Aluno", "2024002", classRoom = "8º A")
        val book = BookEntity(id = 1, title = "Capitães da Areia", author = "Jorge Amado", genre = "", year = 1937, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1, isbn = "978-85-359-1406-1")
        val state = LendState()
        rule.setContent { MyApplicationTheme { LendForm(state, listOf(ana, bia), listOf(book), emptyList(), 7, 14, startFocused = true) } }
        rule.waitForIdle()
        val reader = rule.onNodeWithTag("campo_leitor")
        fun read(code: String) { reader.performTextInput(code); rule.waitForIdle(); reader.performKeyInput { pressKey(Key.Enter) }; rule.waitForIdle() }
        reader.assertIsFocused()
        read("2024001")
        assertEquals("a matrícula parecida não é escolhida", emptyList<Int>(), state.reader.map { it.id })
        read("2024002")
        read("9788535914061")
        assertEquals(listOf(2), state.reader.map { it.id })
        assertEquals(listOf(1), state.chosen.map { it.id })
        assertEquals(null, state.note)
        read("9788535914061")
        assertEquals("ler duas vezes não tira o livro", listOf(1), state.chosen.map { it.id })
    }
}
