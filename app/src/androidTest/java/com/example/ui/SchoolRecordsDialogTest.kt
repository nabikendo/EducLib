package com.example.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.BookEntity
import com.example.tools.SchoolCalendarView
import com.example.tools.SchoolRecords
import com.example.tools.WriteOffDialog
import com.example.tools.WriteOffReason
import com.example.tools.WriteOffRequest
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * As janelas do calendário e das baixas, num Android de verdade (job "device-tests" do CI).
 * No Robolectric, um campo de texto dentro de um diálogo pede medida sem parar e o teste nunca termina.
 */
@RunWith(AndroidJUnit4::class)
class SchoolRecordsDialogTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val book = BookEntity(id = 1, title = "Dom Casmurro", author = "Machado", genre = "", year = 1899, location = "", photoPath = null, totalQuantity = 3, availableQuantity = 2, uid = "b")

    @Test fun calendarIsTurnedOnAndAPeriodIsAdded() {
        var records by mutableStateOf(SchoolRecords.NONE)
        var clock = 1L
        rule.setContent { MyApplicationTheme { Column(Modifier.verticalScroll(rememberScrollState())) { SchoolCalendarView(records, emptyList(), { records = it(records, clock++) }, {}) } } }
        rule.onNodeWithTag("pular_dias").performClick()
        assertTrue(records.rule.on)
        rule.onNodeWithTag("novo_periodo").performScrollTo().performClick()
        rule.onNodeWithTag("periodo_nome").performTextInput("Recesso")
        rule.onNodeWithTag("periodo_inicio").performTextInput("12/10/2027")
        rule.onNodeWithTag("guardar_periodo").performClick()
        rule.waitForIdle()
        assertEquals("Recesso", records.closedDays.single().period.name)
        rule.onNodeWithText("Tirar").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(records.closedDays.isEmpty())
    }

    @Test fun writeOffAsksAgainWhenThereAreNotEnoughCopies() {
        var sent by mutableStateOf<WriteOffRequest?>(null)
        rule.setContent { MyApplicationTheme { WriteOffDialog(listOf(book), book, onDismiss = {}) { request, done -> sent = request; done("O livro mudou.") } } }
        rule.onNodeWithTag("baixa_quantos").performTextReplacement("9")
        rule.onNodeWithTag("confirmar_baixa").performClick()
        rule.waitForIdle()
        assertNull(sent)
        rule.onNodeWithText("Só há 2", substring = true).assertExists()
    }

    @Test fun refusalFromTheLibraryStaysInTheDialog() {
        var sent by mutableStateOf<WriteOffRequest?>(null)
        rule.setContent { MyApplicationTheme { WriteOffDialog(listOf(book), book, onDismiss = {}) { request, done -> sent = request; done("O livro mudou.") } } }
        rule.onNodeWithTag("motivo_danificado").performClick()
        rule.onNodeWithTag("confirmar_baixa").performClick()
        rule.waitForIdle()
        assertEquals(WriteOffReason.DAMAGED to 1, sent!!.reason to sent!!.copies)
        rule.onNodeWithText("O livro mudou.").assertExists()
    }
}
