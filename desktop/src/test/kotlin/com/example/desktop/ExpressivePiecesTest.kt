package com.example.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.ui.theme.AppStyle
import com.example.ui.theme.ChoiceGroup
import com.example.ui.theme.LocalExpressive
import com.example.ui.theme.ProgressLine
import com.example.ui.theme.SplitButton
import java.nio.file.Files
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals

/** As peças do Material 3 Expressive compartilhadas com o celular. */
class ExpressivePiecesTest {
    @get:Rule val rule = createComposeRule()

    @Test fun choiceKeepsWorkingWhenTheStyleChanges() {
        val prefs = DesktopPreferences(Files.createTempDirectory("educlib-estilo"))
        var picked by mutableStateOf(0)
        var expressive = false
        rule.setContent {
            DesktopTheme(prefs) {
                expressive = LocalExpressive.current
                ChoiceGroup(listOf("1º", "2º", "3º"), picked) { picked = it }
            }
        }
        AppStyle.entries.forEachIndexed { i, style ->
            rule.runOnIdle { prefs.style = style }
            rule.onNodeWithText("${i + 2}º").performClick()
            rule.waitForIdle()
            assertEquals(style == AppStyle.EXPRESSIVE, expressive)
            assertEquals(i + 1, picked)
            rule.onNodeWithText("${i + 2}º").assertIsSelected()
        }
    }

    @Test fun splitButtonDoesTheMainActionAndOffersTheOthers() {
        val done = mutableListOf<String>()
        rule.setContent { SplitButton("PDF", { done += "pdf" }, "Outras formas de exportar", listOf("Planilha (CSV)" to { done += "csv" })) }
        rule.onNodeWithText("PDF").performClick()
        rule.onNodeWithText("Planilha (CSV)").assertDoesNotExist()
        rule.onNodeWithContentDescription("Outras formas de exportar").performClick()
        rule.onNodeWithText("Planilha (CSV)").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Planilha (CSV)").assertDoesNotExist()
        assertEquals(listOf("pdf", "csv"), done)
    }

    @Test fun progressIsReadTheSameInBothStyles() {
        val prefs = DesktopPreferences(Files.createTempDirectory("educlib-onda"))
        rule.setContent { DesktopTheme(prefs) { Column { ProgressLine(0.25f) } } }
        AppStyle.entries.forEach { style ->
            rule.runOnIdle { prefs.style = style }
            rule.waitForIdle()
            val info = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
            assertEquals(0.25f, info.current)
        }
    }
}
