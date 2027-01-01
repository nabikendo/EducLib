package com.example.ui

import android.text.InputType
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.TextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.input.KeyboardType
import com.example.keyboard.KeyboardTheme
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class AppKeyboardTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var text by mutableStateOf("")
    private var secret by mutableStateOf("")
    private var year by mutableStateOf("")

    @After fun reset() = KeyboardSettings.set(rule.activity, KeyboardTheme.SISTEMA)

    private fun show(theme: KeyboardTheme) {
        KeyboardSettings.set(rule.activity, theme)
        rule.setContent {
            MyApplicationTheme {
                AppKeyboardHost {
                    Column {
                        TextField(text, { text = it }, Modifier.testTag("texto"), singleLine = true)
                        TextField(secret, { secret = it }, Modifier.testTag("senha"), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                        TextField(year, { year = it }, Modifier.testTag("ano"), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    }
                }
            }
        }
    }
    private fun focus(tag: String) { rule.onNodeWithTag(tag).performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(600); rule.waitForIdle() }
    private fun key(name: String) { rule.onNodeWithTag("tecla_$name").performClick(); rule.waitForIdle() }
    private fun missing(name: String) = rule.onNodeWithTag("tecla_$name").assertDoesNotExist()

    @Test fun writesAccents_capitals_symbols_andDeletes() {
        show(KeyboardTheme.MARFIM)
        focus("texto")
        key("Maiúscula"); key("j"); key("o")
        rule.onNodeWithTag("tecla_a").performTouchInput { longClick(durationMillis = 700) }
        rule.waitForIdle()
        key("o")
        assertEquals("Joáo", text)
        key("Apagar"); key("Apagar"); key("Espaço"); key("Números e sinais"); key("8")
        assertEquals("Jo 8", text)
        rule.onRoot().captureRoboImage("build/telas/teclado.png")
        key("Esconder o teclado")
        rule.mainClock.advanceTimeBy(800); rule.waitForIdle()
        missing("Espaço")
        assertEquals("Jo 8", text)
    }

    @Test fun passwordsStayWithTheDeviceKeyboard_andNumbersOpenOnDigits() {
        show(KeyboardTheme.EBANO)
        focus("senha")
        missing("Espaço")
        focus("ano")
        key("1"); key("9")
        assertEquals("19", year)
        assertEquals("", secret)
    }

    @Test fun deviceKeyboard_isTheDefault_andChangingThemeKeepsTheText() {
        show(KeyboardTheme.SISTEMA)
        focus("texto")
        missing("Espaço")
        text = "guardado"
        rule.runOnIdle { KeyboardSettings.set(rule.activity, KeyboardTheme.DESTAQUE) }
        focus("ano"); focus("texto")
        key("s")
        assertTrue(text.contains("guardado") && text.length == 9)
    }

    @Test fun passwordTypes() {
        assertTrue(isPasswordInput(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertTrue(isPasswordInput(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
        assertFalse(isPasswordInput(InputType.TYPE_CLASS_TEXT))
        assertFalse(isPasswordInput(InputType.TYPE_CLASS_PHONE))
    }
}
