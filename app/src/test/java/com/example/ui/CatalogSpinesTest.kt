package com.example.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.data.AppDatabase
import com.example.data.BookEntity
import com.example.data.LibraryRepository
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.ui.theme.AppMode
import com.example.ui.theme.Appearance
import com.example.ui.theme.LibraryPaper
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A fila de lombadas no alto do Acervo: segue os filtros, abre a ficha, some na busca e pode ser recolhida. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class CatalogSpinesTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @After fun restore() { Appearance.setMode(rule.activity, AppMode.SISTEMA); AppPrefs.setSpineRow(rule.activity, true) }

    private fun photo(name: String, color: Int): String = File(rule.activity.filesDir, "$name.png").also { file ->
        val image = Bitmap.createBitmap(300, 440, Bitmap.Config.ARGB_8888)
        Canvas(image).apply { drawColor(color); drawCircle(150f, 270f, 90f, Paint().apply { this.color = Color.WHITE }); drawRect(40f, 50f, 260f, 110f, Paint().apply { this.color = Color.BLACK }) }
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }.path

    private fun open(count: Int = 12) {
        val repository = LibraryRepository(androidx.room.Room.inMemoryDatabaseBuilder(rule.activity, AppDatabase::class.java).build())
        val titles = listOf("A Hora da Estrela", "Capitães da Areia", "Dom Casmurro", "Helena", "Iracema", "Macunaíma", "O Cortiço", "O Guarani", "Quarto de Despejo", "Sagarana", "Senhora", "Vidas Secas")
        val colors = listOf(Color.rgb(200, 90, 60), Color.rgb(60, 120, 190), Color.rgb(230, 170, 50), Color.rgb(70, 150, 90))
        runBlocking {
            repository.insertShelf(ShelfEntity(1, "Literatura"))
            repository.insertPosition(ShelfPositionEntity(id = 7, shelfId = 1, accessibilityLevel = 2, coordinate = "Prateleira 2"))
            titles.take(count).forEachIndexed { i, title ->
                repository.insertBook(BookEntity(title = title, author = "Autoria $i", genre = "Romance", year = 1937, location = "", photoPath = if (i % 3 == 2) null else photo("fila$i", colors[i % 4]), totalQuantity = 1, availableQuantity = if (i < 6) 1 else 0, posicaoEstanteId = if (i == 5) 7 else null))
            }
        }
        model = LibraryViewModel(repository)
        rule.setContent { MyApplicationTheme { Box(Modifier.fillMaxSize().background(LibraryPaper)) { CatalogTab(model, onAddBookClick = {}, onEditBookClick = {}) } } }
        rule.waitUntil(5_000) { rule.waitForIdle(); rule.onAllNodesWithTag("book_card_${titles.first()}").fetchSemanticsNodes().isNotEmpty() || rows() > 0 }
    }
    private lateinit var model: LibraryViewModel
    private fun rows() = rule.onAllNodesWithTag("spine_row").fetchSemanticsNodes().size
    private fun row() = rule.onNodeWithTag("spine_row")
    /** As capas são pedidas ao desenhar e chegam aos poucos, fora do relógio do teste: a primeira foto só faz o pedido. */
    private fun shot(name: String) = repeat(2) { rule.onRoot().captureRoboImage("build/telas/fila-$name.png"); repeat(20) { Thread.sleep(40); rule.waitForIdle() } }

    @Test fun arrowsTurnTheBooks_andTheCoverOpensTheRecord() {
        open()
        // As estantes saem do banco à parte dos livros: o lugar aparece um instante depois.
        rule.waitUntil(5_000) { rule.waitForIdle(); rule.onAllNodesWithContentDescription("Prateleira 2", substring = true).fetchSemanticsNodes().isNotEmpty() }
        row().assertContentDescriptionContains("Livro 6 de 12: Macunaíma, Literatura · Prateleira 2")
        shot("acervo")
        assertEquals("no celular, a fila continua do mesmo tamanho", with(rule.density) { com.example.room.SPINE_ROW_HEIGHT.roundToPx() }, row().fetchSemanticsNode().size.height)
        rule.onNodeWithContentDescription("Próximo livro").performClick()
        rule.onNodeWithContentDescription("Próximo livro").performClick()
        rule.waitForIdle()
        row().assertContentDescriptionContains("Livro 8 de 12: O Guarani")
        row().performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("book_details_dialog").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun followsTheFilter_andLeavesRoomForTheSearch() {
        open()
        rule.onNodeWithContentDescription("Próximo livro").performClick()
        rule.onNodeWithText("Disponíveis").performClick()
        rule.waitForIdle()
        row().assertContentDescriptionContains("Livro 3 de 6: Dom Casmurro", substring = true)
        rule.onNodeWithTag("search_books_input").performTextInput("sen")
        rule.waitUntil(5_000) { rule.waitForIdle(); rows() == 0 }
        rule.onNodeWithTag("search_books_input").performTextClearance()
        rule.waitUntil(5_000) { rule.waitForIdle(); rows() == 1 }
    }

    @Test fun foldsAway_andStaysThatWay() {
        open()
        rule.onNodeWithTag("catalog_spines_toggle").performClick()
        rule.waitForIdle()
        row().assertDoesNotExist()
        AppPrefs.load(rule.activity)
        assertFalse(AppPrefs.spineRow)
        rule.onNodeWithContentDescription("Mostrar a fila de livros").performClick()
        row().assertExists()
    }

    @Test fun fewBooksNeedNoRow() {
        open(count = 3)
        rule.onNodeWithTag("catalog_spines_toggle").assertDoesNotExist()
    }

    @Test fun darkPhone() { Appearance.setMode(rule.activity, AppMode.ESCURO); open(); shot("acervo-escuro") }

    @Test @Config(qualifiers = "w1280dp-h1100dp-xhdpi") fun tablet() {
        open()
        shot("tablet")
        rule.onNodeWithContentDescription("Próximo livro").performClick()
        rule.waitForIdle()
        row().assertContentDescriptionContains("Livro 7 de 12", substring = true)
    }
}
