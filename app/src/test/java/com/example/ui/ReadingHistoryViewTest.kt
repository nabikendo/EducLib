package com.example.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import com.example.data.LoanEntity
import com.example.tools.ReadingHistoryView
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import java.util.Calendar
import org.junit.Assert.assertEquals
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
class ReadingHistoryViewTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val ana = BorrowerEntity(1, "Ana Souza", "Aluno", "1", classRoom = "8º A")
    private val dom = BookEntity(id = 1, title = "Dom Casmurro", author = "Machado de Assis", genre = "", year = 1899, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1, pageCount = 256)
    private val iracema = dom.copy(id = 2, title = "Iracema", author = "José de Alencar", pageCount = 120)
    private fun day(y: Int, m: Int) = Calendar.getInstance().apply { clear(); set(y, m - 1, 10, 12, 0) }.timeInMillis
    private fun loan(id: Int, b: BookEntity, taken: Long) = LoanEntity(id, b.id, b.title, b.author, ana.name, "Aluno - 8º A", taken, taken + 7 * DAY_MS, taken + 5 * DAY_MS, 1, ana.id)

    @Test fun filtersByYear_andThePdfIsOnlyMadeWhenAsked() {
        val files = mutableListOf<Pair<String, ByteArray>>()
        rule.setContent {
            MyApplicationTheme {
                ReadingHistoryView(
                    ana, listOf(loan(1, dom, day(2025, 5)), loan(2, iracema, day(2026, 6))), listOf(ana), listOf(dom, iracema),
                    onExportPdf = { name, pdf -> files += name to pdf }, modifier = Modifier.verticalScroll(rememberScrollState())
                )
            }
        }
        rule.onNodeWithTag("resumo_historico").assertTextContains("2 livros lidos · 2 autores · 376 páginas")
        rule.onRoot().captureRoboImage("build/telas/historico-leitura.png")
        rule.onNodeWithTag("historico_2026").performClick()
        rule.onNodeWithTag("resumo_historico").assertTextContains("1 livro lido · 1 autor · 120 páginas")
        rule.onNodeWithText("Dom Casmurro").assertDoesNotExist()
        assertTrue(files.isEmpty())
        rule.onNodeWithTag("historico_pdf").performScrollTo().performClick()
        rule.waitUntil(5_000) { files.isNotEmpty() }
        assertEquals("educlib-historico-ana-souza-2026.pdf", files.single().first)
        assertTrue(String(files.single().second, Charsets.ISO_8859_1).startsWith("%PDF-1.4"))
    }
}
