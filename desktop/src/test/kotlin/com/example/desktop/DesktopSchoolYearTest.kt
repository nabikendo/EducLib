package com.example.desktop

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.tools.FORMER_READER
import com.example.tools.SchoolYearView
import java.nio.file.Files
import org.junit.Rule
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Virada de ano no computador, com os dados gravados em disco: o PDF vem antes, e só depois os nomes saem. */
class DesktopSchoolYearTest {
    @get:Rule val rule = createComposeRule()
    private val dir = Files.createTempDirectory("educlib-virada")

    @AfterTest fun cleanUp() { dir.toFile().deleteRecursively() }

    @Test fun historyIsSavedBeforeTheNamesGo() {
        val store = LibraryStore(dir.resolve("biblioteca.json"))
        val book = store.saveBook(BookEntity(title = "Dom Casmurro", author = "Machado de Assis", genre = "", year = 1899, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1))
        val ana = store.saveBorrower(BorrowerEntity(name = "Ana Souza", type = "Aluno", identifier = "1", classRoom = "33.01"))
        store.saveBorrower(BorrowerEntity(name = "Bia Lima", type = "Aluno", identifier = "2", classRoom = "13.01"))
        store.lend(book, ana)
        store.returnLoan(store.data.value.loans.single().id)

        val pdf = dir.resolve("historico.pdf")
        rule.setContent {
            DesktopTheme(DesktopPreferences(dir)) {
                val data by store.data.collectAsState()
                SchoolYearView(
                    data.borrowers, data.loans, data.books, onSavePdf = { _, bytes, onSaved -> Files.write(pdf, bytes); onSaved() },
                    onApply = { store.turnYear(it) }, modifier = Modifier.verticalScroll(rememberScrollState())
                )
            }
        }
        rule.onNodeWithText("Revisar e aplicar").performScrollTo().performClick()
        rule.onNodeWithTag("virar_o_ano").assertIsNotEnabled()
        rule.onNodeWithText("Cancelar").performClick()
        rule.onNodeWithTag("salvar_historicos").performScrollTo().performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("historicos_salvos")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(Files.size(pdf) > 0)
        rule.onNodeWithText("Revisar e aplicar").performScrollTo().performClick()
        rule.onNodeWithTag("virar_o_ano").assertIsEnabled().performClick()
        rule.waitForIdle()

        val after = LibraryStore(dir.resolve("biblioteca.json")).data.value
        assertEquals(listOf("Bia Lima" to "23.01"), after.borrowers.map { it.name to it.classRoom })
        assertEquals(FORMER_READER, after.loans.single().borrowerName)
    }
}
