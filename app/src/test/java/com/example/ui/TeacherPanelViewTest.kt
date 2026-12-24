package com.example.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import com.example.data.LoanEntity
import com.example.data.loanClassLabel
import com.example.tools.TeacherPanelView
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class TeacherPanelViewTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val now = System.currentTimeMillis()
    private val ana = BorrowerEntity(1, "Ana Souza", "Aluno", "2024001", phone = "63999990001", classRoom = "8º A")
    private val bia = BorrowerEntity(2, "Bia Lima", "Aluno", "2024002", classRoom = "8º B")
    private val caio = BorrowerEntity(3, "Caio Reis", "Aluno", "2024003", classRoom = "9º A")
    private fun loan(id: Int, title: String, who: BorrowerEntity, due: Long) =
        LoanEntity(id, id, title, "Autor", who.name, who.loanClassLabel(), now - 9 * DAY_MS, due, null, 1, who.id)
    // Meio dia a mais: o teste não muda de resultado se rodar devagar.
    private val loans = listOf(loan(1, "Dom Casmurro", ana, now - 2 * DAY_MS + DAY_MS / 2), loan(2, "Iracema", bia, now + 3 * DAY_MS), loan(3, "Senhora", caio, now - DAY_MS))
    private val files = mutableListOf<String>()

    private fun show(rooms: String) = rule.setContent {
        MyApplicationTheme {
            TeacherPanelView(
                BorrowerEntity(9, "Rui Costa", "Professor", "História", classRoom = rooms), loans, listOf(ana, bia, caio),
                onExportPdf = { name, pdf -> assertTrue(String(pdf, Charsets.ISO_8859_1).startsWith("%PDF-")); files += name },
                modifier = Modifier.verticalScroll(rememberScrollState())
            )
        }
    }

    @Test fun showsTheTeachersClasses_filtersByClass_andExports() {
        show("8º A, 8º B")
        rule.onNodeWithText("Ana Souza").assertExists()
        rule.onNodeWithText("2 dias de atraso").assertExists()
        rule.onNodeWithText("Bia Lima").assertExists()
        rule.onNodeWithText("Caio Reis").assertDoesNotExist()
        rule.onNodeWithText("2024001", substring = true).assertDoesNotExist()
        rule.onNodeWithTag("painel_8º A").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Bia Lima").assertDoesNotExist()
        rule.onNodeWithTag("painel_pdf").performScrollTo().performClick()
        rule.waitUntil(5_000) { files.isNotEmpty() }
        assertEquals(listOf("educlib-painel-rui-costa-8-a.pdf"), files)
    }

    @Test fun saysWhichClassHasNoStudents() {
        show("8º A, 7º D")
        rule.onNodeWithText("Nenhum aluno cadastrado em: 7º D.", substring = true).assertExists()
        rule.onNodeWithText("Ana Souza").assertExists()
    }
}
