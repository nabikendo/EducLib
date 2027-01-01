package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.runtime.mutableStateOf
import androidx.test.core.app.ApplicationProvider
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import com.example.data.LoanEntity
import com.example.tools.ClassMove
import com.example.tools.SchoolYearView
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Assert.assertArrayEquals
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
class SchoolYearViewTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val ana = BorrowerEntity(1, "Ana Souza", "Aluno", "1", classRoom = "33.01")
    private val bia = BorrowerEntity(2, "Bia Lima", "Aluno", "2", classRoom = "13.01")
    private val dom = BookEntity(id = 1, title = "Dom Casmurro", author = "Machado de Assis", genre = "", year = 1899, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1)
    private fun loan(id: Int) = LoanEntity(id, 1, dom.title, dom.author, ana.name, "Aluno - 33.01", id * 100 * DAY_MS, id * 100 * DAY_MS + 7 * DAY_MS, id * 100 * DAY_MS + 5 * DAY_MS, 1, ana.id)

    private val files = mutableListOf<Pair<String, ByteArray>>()
    private var applied: List<ClassMove>? = null
    private var disk = true
    private val loans = mutableStateOf(listOf(loan(1)))

    private fun show() = rule.setContent {
        MyApplicationTheme {
            SchoolYearView(
                listOf(ana, bia), loans.value, listOf(dom),
                onSavePdf = { name, pdf, onSaved -> files += name to pdf; if (disk) onSaved() },
                onApply = { applied = it }, modifier = Modifier.verticalScroll(rememberScrollState())
            )
        }
    }

    private fun savePdf() {
        val before = files.size
        rule.onNodeWithTag("salvar_historicos").performScrollTo().performClick()
        rule.waitUntil(5_000) { files.size > before }
        rule.waitForIdle()
    }

    private fun review() = rule.onNodeWithText("Revisar e aplicar").performScrollTo().performClick()

    @Test fun yearOnlyTurnsAfterThePdfIsSaved() {
        show()
        rule.onRoot().captureRoboImage("build/telas/virada-de-ano.png")
        review()
        rule.onNodeWithTag("virar_o_ano").assertIsNotEnabled()
        rule.onNodeWithText("Cancelar").performClick()

        // Fechar a tela de salvar sem escolher o lugar não conta.
        disk = false
        savePdf()
        rule.onNodeWithTag("historicos_salvos").assertDoesNotExist()
        review()
        rule.onNodeWithTag("virar_o_ano").assertIsNotEnabled()
        rule.onNodeWithText("Cancelar").performClick()

        disk = true
        savePdf()
        assertTrue(files.last().first.startsWith("educlib-historico-de-quem-sai-"))
        assertTrue(String(files.last().second, Charsets.ISO_8859_1).startsWith("%PDF-1.4"))
        rule.onNodeWithTag("historicos_salvos").performScrollTo().assertIsDisplayed()
        review()
        rule.onNodeWithTag("virar_sem_pdf").assertDoesNotExist()
        rule.onNodeWithTag("virar_o_ano").assertIsEnabled().performClick()
        assertEquals(listOf("13.01" to "23.01", "33.01" to null), applied!!.map { it.from to it.to })
    }

    @Test fun anotherLoanAfterThePdf_asksForANewOne() {
        show()
        savePdf()
        rule.runOnIdle { loans.value = listOf(loan(1), loan(2)) }
        rule.onNodeWithTag("historicos_salvos").assertDoesNotExist()
        review()
        rule.onNodeWithTag("virar_o_ano").assertIsNotEnabled()
        // Quem não quer o arquivo diz isso com todas as letras.
        rule.onNodeWithTag("virar_sem_pdf").performScrollTo().performClick()
        rule.onNodeWithTag("virar_o_ano").assertIsEnabled()
    }

    @Test fun withoutHistoryToLose_nothingIsAsked() {
        loans.value = emptyList()
        show()
        rule.onNodeWithTag("salvar_historicos").assertDoesNotExist()
        review()
        rule.onNodeWithTag("virar_o_ano").assertIsEnabled()
    }

    @Test fun writingTheDocument_onlyCountsWhenEveryByteIsThere() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.cacheDir, "historico.pdf")
        val content = ByteArray(5_000) { it.toByte() }
        assertTrue(writeDocument(context, Uri.fromFile(file), content))
        assertArrayEquals(content, file.readBytes())
        assertFalse(writeDocument(context, Uri.fromFile(File(context.cacheDir, "nao-existe/historico.pdf")), content))
    }
}
