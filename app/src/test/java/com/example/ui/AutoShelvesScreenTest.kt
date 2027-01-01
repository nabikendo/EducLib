package com.example.ui

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.example.data.AppDatabase
import com.example.data.BackupSnapshot
import com.example.data.BookEntity
import com.example.data.LibraryRepository
import com.example.data.ShelfEntity
import com.example.map.PlanOptions
import com.example.map.planShelves
import com.example.map.shelfPlaceText
import com.example.map.suggestGroups
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** As estantes montadas pelas categorias: conferir, ver a proposta, gravar, desfazer e receber os livros novos. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class AutoShelvesScreenTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var repository: LibraryRepository

    private fun open(seed: suspend () -> Unit): LibraryViewModel {
        repository = LibraryRepository(androidx.room.Room.inMemoryDatabaseBuilder(rule.activity, AppDatabase::class.java).build())
        runBlocking { seed() }
        return LibraryViewModel(repository)
    }
    private fun waitFor(condition: () -> Boolean) = rule.waitUntil(5_000) { rule.waitForIdle(); condition() }
    private fun shows(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun snapshot(): BackupSnapshot = runBlocking { repository.createBackupSnapshot() }
    private fun BackupSnapshot.placeOf(title: String) = shelfPlaceText(books.first { it.title == title }, shelves, shelfPositions)
    private fun picture(name: String) = rule.onAllNodes(isDialog()).onLast().captureRoboImage("build/telas/$name.png")

    private fun tap(tag: String) { rule.onNodeWithTag("auto_list").performScrollToNode(hasTestTag(tag)); rule.onNodeWithTag(tag).performClick(); rule.waitForIdle() }

    private suspend fun add(genre: String, n: Int, location: String = "") = repeat(n) { i ->
        repository.insertBook(BookEntity(title = "$genre $i", author = "Autor %03d".format(i), genre = genre, year = 1937, location = location, photoPath = null, totalQuantity = 1, availableQuantity = 1))
    }

    @Test fun buildsFromTheGenres_andUndoes() {
        val model = open { add("Romance", 130); add("Poesia", 20); add("Mistério", 30); add("Literatura Clássica", 3) }
        val before = snapshot()
        rule.setContent { MyApplicationTheme { ShelvesScreen(model, onBack = {}) } }
        waitFor { shows("Montar por categoria") }
        rule.onNodeWithText("Montar por categoria").performClick()
        waitFor { shows("2 estantes novas para 183 livros") }
        picture("estantes_proposta")

        // Primeiro a conferência: o celular punha Literatura Clássica sozinho.
        rule.onNodeWithTag("auto_build").performClick()
        rule.onNodeWithText("Literatura Clássica 0").performClick(); rule.waitForIdle()
        picture("estantes_conferir")
        rule.onNodeWithTag("auto_genre_Poesia").performScrollTo().performClick()
        waitFor { shows("Autor 000 · Poesia") }
        rule.onNodeWithTag("auto_checked").performClick()
        waitFor { shows("Montar 2 estantes") }
        assertEquals(before, snapshot())
        rule.onNodeWithTag("auto_build").performClick()
        waitFor { shows("2 estantes montadas e 183 livros com lugar") }
        picture("estantes_pronto")

        val after = snapshot()
        assertEquals(listOf("Mistério, Poesia e Literatura Clássica", "Romance"), after.shelves.map { it.name })
        assertEquals("Romance · Prateleira 5", after.placeOf("Romance 0")); assertEquals("Poesia", after.books.first { it.title == "Literatura Clássica 0" }.genre)
        assertTrue(after.books.none { it.posicaoEstanteId == null })
        rule.onNodeWithTag("auto_close").performClick()
        waitFor { model.undo.value != null && shows("Todos os livros têm lugar") }
        var undone = false
        rule.runOnUiThread { model.undoLast(rule.activity) { undone = it } }
        waitFor { undone }
        assertEquals(before, snapshot())
    }

    @Test fun joinsCategories_leavesOneOut_andShowsTheRoom() {
        val model = open { add("Romance", 130); add("História", 120); add("Poesia", 110) }
        rule.setContent { MyApplicationTheme { ShelvesScreen(model, onBack = {}) } }
        waitFor { shows("Montar por categoria") }
        rule.onNodeWithText("Montar por categoria").performClick()
        waitFor { shows("3 estantes novas para 360 livros") }
        tap("auto_join_Poesia"); rule.onNodeWithTag("auto_with_História").performClick()
        waitFor { shows("História e Poesia") }
        // Dar outro nome é testado no computador: aqui, uma janela com campo de texto nunca fica parada para o teste.
        picture("estantes_juntas")
        tap("auto_group_Romance")
        waitFor { shows("de fora, sem lugar") }
        rule.onNodeWithTag("auto_build").performClick()
        waitFor { shows("com lugar") && shows("montada") }
        val after = snapshot()
        assertEquals(listOf("História e Poesia 1", "História e Poesia 2"), after.shelves.map { it.name }); assertEquals(130, after.books.count { it.posicaoEstanteId == null })
        rule.onNodeWithText("Ver a sala virtual").performClick()
        waitFor { shows("2 estantes · 230 livros") }
        picture("estantes_sala")
    }

    @Test fun newBookComesWithThePlaceOfItsGenre() {
        val model = open {
            add("Romance", 50); add("Outros", 1)
            repository.insertShelf(ShelfEntity(name = "Qualquer"))
            val b = repository.createBackupSnapshot(); val options = PlanOptions(useEmpty = false)
            repository.buildShelves(planShelves(b.books, emptyMap(), b.shelves, b.shelfPositions, b.records, suggestGroups(b.books.filter { it.genre == "Romance" }, emptyMap(), b.shelves, b.shelfPositions, options), options))
        }
        var closed = false
        rule.setContent { MyApplicationTheme { AddEditBookScreen(bookToEdit = null, viewModel = model, onBack = { closed = true }) } }
        rule.onNodeWithTag("book_title_input").performTextInput("Novo"); rule.onNodeWithTag("book_author_input").performTextInput("Zélia Zulu"); rule.onNodeWithTag("book_year_input").performTextInput("2020")
        // Nenhum gênero vem escolhido, e sem gênero não há sugestão.
        assertEquals(0, rule.onAllNodesWithTag("place_hinted").fetchSemanticsNodes().size)
        rule.onNode(hasText("Romance") and hasAnyAncestor(hasTestTag("book_genre_selector"))).performScrollTo().performClick()
        waitFor { shows("Fica em Romance, prateleira 4.") }
        rule.onNodeWithTag("place_none").performScrollTo().performClick()
        rule.onNodeWithTag("place_hint").performScrollTo().performClick()
        waitFor { rule.onAllNodesWithTag("place_hinted").fetchSemanticsNodes().isNotEmpty() }
        rule.onRoot().captureRoboImage("build/telas/estantes_cadastro.png")
        rule.onNodeWithTag("submit_book_form_button").performScrollTo().performClick()
        waitFor { closed && snapshot().books.any { it.title == "Novo" } }
        assertEquals("Romance · Prateleira 4", snapshot().placeOf("Novo"))
    }
}
