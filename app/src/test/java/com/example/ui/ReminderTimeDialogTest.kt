package com.example.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.ui.theme.EducSwitch
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** O relógio do lembrete, em Ajustes, e a chave de ligar com ✓. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w411dp-h891dp-xhdpi", sdk = [35])
class ReminderTimeDialogTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun okReturnsTheChosenTime() {
        var chosen: Int? = null
        rule.setContent { MyApplicationTheme { ReminderTimeDialog(9 * 60, onDismiss = {}, onChoose = { chosen = it }) } }
        rule.onNodeWithText("Horário do lembrete").assertExists()
        // no mostrador das horas, tocar em 7
        rule.onNode(SemanticsMatcher("7 horas") { node -> node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith("7 ") } == true }, useUnmergedTree = false).performClick()
        rule.onNodeWithText("OK").performClick()
        assertEquals(7 * 60, chosen)
    }

    @Test fun cancelKeepsTheOldTime() {
        var chosen: Int? = null
        var dismissed = 0
        rule.setContent { MyApplicationTheme { ReminderTimeDialog(9 * 60, onDismiss = { dismissed++ }, onChoose = { chosen = it }) } }
        rule.onNodeWithText("Cancelar").performClick()
        assertEquals(1 to null, dismissed to chosen)
    }

    @Test fun switchTurnsOnWithATap() {
        rule.setContent { MyApplicationTheme { var on by remember { mutableStateOf(false) }; EducSwitch(on, { on = it }, Modifier.testTag("chave")) } }
        rule.onNodeWithTag("chave").performClick().assertIsOn()
    }
}
