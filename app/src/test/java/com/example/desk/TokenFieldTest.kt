package com.example.desk

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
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
}
