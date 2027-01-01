package com.example.desktop

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import com.example.data.BookEntity
import com.example.data.ShelfEntity
import com.example.map.shelfPlaceText
import com.example.tools.UndoStep
import java.nio.file.Files
import org.junit.Rule
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** As estantes por categoria no computador, gravadas em disco e desfeitas de uma vez. */
class DesktopAutoShelvesTest {
    @get:Rule val rule = createComposeRule()
    private val dir = Files.createTempDirectory("educlib-estantes")
    private val store = LibraryStore(dir.resolve("biblioteca.json"))
    private val offered = mutableListOf<UndoStep>()

    @AfterTest fun cleanUp() { dir.toFile().deleteRecursively() }

    private fun add(genre: String, n: Int, location: String = "") = repeat(n) { i -> store.saveBook(BookEntity(title = "$genre $i", author = "Autor $i", genre = genre, year = 1950, location = location, photoPath = null, totalQuantity = 1, availableQuantity = 1)) }
    private fun shows(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(text: String) = rule.waitUntil(5_000) { rule.waitForIdle(); shows(text) }

    @Test fun usesTheEmptyShelf_buildsAnother_andOffersUndoAfterClosing() {
        val old = store.saveShelf(ShelfEntity(name = "Estante velha", levelCount = 2))
        add("Romance", 12); add("fantasia", 100); add("História", 3, location = "Corredor B")
        val before = store.data.value
        rule.setContent {
            val prefs = remember { DesktopPreferences(dir) }
            DesktopTheme(prefs) { val data by store.data.collectAsState(); ShelvesScreen(data, store, prefs, { _, block -> block() }, offered::add, onOpenMap = {}) }
        }
        waitFor("115 livros ainda estão fora das estantes.")
        rule.onNodeWithText("Abrir").performClick()
        // As medidas de partida são as da estante cadastrada: duas prateleiras de 1 metro.
        waitFor("2 estantes novas para 112 livros")
        rule.onNodeWithTag("auto_scope_WRITTEN").performClick()
        waitFor("para 115 livros")
        rule.onNodeWithTag("auto_list").performScrollToNode(hasText("Apagar o lugar escrito à mão")); rule.onNodeWithText("Apagar o lugar escrito à mão").performClick()
        rule.waitForIdle()
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("auto_build") and hasText("Montar", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("auto_build").performClick()
        waitFor("115 livros com lugar")
        assertTrue(offered.isEmpty())
        rule.onNodeWithTag("auto_close").performClick(); rule.waitForIdle()

        val after = LibraryStore(dir.resolve("biblioteca.json")).data.value
        assertEquals("Estante velha · Prateleira 2", shelfPlaceText(after.books.first { it.title == "fantasia 0" }, after.shelves, after.positions))
        assertTrue(after.books.all { it.posicaoEstanteId != null && it.location.isEmpty() }); assertEquals(old, after.shelves.first().id)
        assertTrue(store.undo(offered.single()))
        assertEquals(before, store.data.value)
    }

    @Test fun joinsAndRenames() {
        add("Romance", 130); add("História", 120); add("Poesia", 110)
        rule.setContent {
            val prefs = remember { DesktopPreferences(dir) }
            DesktopTheme(prefs) { val data by store.data.collectAsState(); ShelvesScreen(data, store, prefs, { _, block -> block() }, offered::add, onOpenMap = {}) }
        }
        rule.onNodeWithText("Montar").performClick()
        waitFor("3 estantes novas para 360 livros")
        tap("auto_join_Poesia"); rule.onNodeWithTag("auto_with_História").performClick()
        waitFor("História e Poesia")
        tap("auto_rename_História"); rule.onNodeWithTag("auto_name").performTextReplacement("Sala 2"); rule.onNodeWithText("Salvar").performClick()
        waitFor("De cima para baixo: História, Poesia.")
        tap("auto_group_Romance")
        waitFor("de fora, sem lugar")
        rule.onNodeWithTag("auto_build").performClick()
        waitFor("230 livros com lugar")
        assertEquals(listOf("Sala 2 1", "Sala 2 2"), store.data.value.shelves.map { it.name }); assertEquals(130, store.data.value.books.count { it.posicaoEstanteId == null })
    }
    private fun tap(tag: String) { rule.onNodeWithTag("auto_list").performScrollToNode(hasTestTag(tag)); rule.onNodeWithTag(tag).performClick(); rule.waitForIdle() }
}
