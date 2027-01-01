package com.example.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.AppDatabase
import com.example.data.BookEntity
import com.example.data.LibraryRepository
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.map.ShelfCell
import com.example.map.cellOf
import com.example.map.describeShelfCell
import com.example.map.formatCellCoordinate
import com.example.tools.ShelfColor
import com.example.ui.theme.AppMode
import com.example.ui.theme.Appearance
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** O lugar do livro é opcional no cadastro, e a sala virtual mostra os livros com as capas onde eles ficam. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class VirtualRoomTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var repository: LibraryRepository

    private fun open(seed: suspend () -> Unit = {}): LibraryViewModel {
        repository = LibraryRepository(androidx.room.Room.inMemoryDatabaseBuilder(rule.activity, AppDatabase::class.java).build())
        runBlocking { seed() }
        // Sem internet: a ficha aberta aqui não pode sair procurando o resumo de um livro inventado.
        return LibraryViewModel(repository).apply { summaries = com.example.summary.SummaryFinder({ _, _ -> com.example.summary.SummaryAnswer.Nothing }) { _, _ -> } }
    }
    private fun waitFor(condition: () -> Boolean) = rule.waitUntil(5_000) { rule.waitForIdle(); condition() }
    private fun shows(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun books() = runBlocking { repository.createBackupSnapshot().books }
    private fun positions() = runBlocking { repository.getAllPositions() }
    private fun book(title: String, position: Int? = null, photo: String? = null) =
        BookEntity(title = title, author = "Autor", genre = "Romance", year = 1937, location = "", photoPath = photo, totalQuantity = 1, availableQuantity = 1, posicaoEstanteId = position)

    private fun form(model: LibraryViewModel, editing: BookEntity? = null, done: () -> Unit = {}) =
        rule.setContent { MyApplicationTheme { AddEditBookScreen(bookToEdit = editing, viewModel = model, onBack = done) } }
    private fun fill() {
        rule.onNodeWithTag("book_title_input").performTextInput("Vidas Secas")
        rule.onNodeWithTag("book_author_input").performTextInput("Graciliano Ramos")
        rule.onNodeWithTag("book_year_input").performTextInput("1938")
    }
    private fun save() = rule.onNodeWithTag("submit_book_form_button").performScrollTo().performClick()

    @Test fun bookIsSavedWithoutSayingWhereItIsKept() {
        val model = open()
        form(model)
        rule.onNodeWithText("Lugar na estante (opcional)").assertDoesNotExist()
        fill(); save()
        waitFor { books().isNotEmpty() }
        books().single().let { assertEquals("" to null, it.location to it.posicaoEstanteId) }
    }

    @Test fun withShelvesTheFormAsksForTheSpot_andStillDoesNotRequireIt() {
        val model = open { repository.insertShelf(ShelfEntity(1, "Literatura", levelCount = 4, columnCount = 2)); repository.insertShelf(ShelfEntity(2, "Ciências")) }
        form(model)
        waitFor { shows("Lugar na estante (opcional)") }
        fill()
        rule.onNodeWithTag("place_shelf_1").performScrollTo().performClick()
        save()
        waitFor { shows("Falta tocar na prateleira") }
        assertEquals(0, books().size)
        rule.onNodeWithTag("place_3_2").performScrollTo().performClick()
        waitFor { shows("Fica em Literatura, prateleira 3 · coluna 2.") }
        rule.onRoot().captureRoboImage("build/telas/sala-cadastro.png")
        save()
        waitFor { books().isNotEmpty() }
        val position = positions().single()
        assertEquals(position.id, books().single().posicaoEstanteId)
        assertEquals(1 to ShelfCell(3, 2), position.shelfId to cellOf(position))
    }

    @Test fun editingLeavesAnOldFreeTextSpotAlone() {
        lateinit var saved: BookEntity
        val model = open {
            repository.insertShelf(ShelfEntity(1, "Literatura"))
            repository.insertPosition(ShelfPositionEntity(id = 7, shelfId = 1, accessibilityLevel = 2, coordinate = "Canto da janela"))
            repository.insertBook(book("Iracema", position = 7)); saved = books().single()
        }
        var closed = 0
        form(model, saved) { closed++ }
        waitFor { shows("Lugar na estante (opcional)") }
        save()
        waitFor { closed == 1 }
        assertEquals(7, books().single().posicaoEstanteId)
    }

    @Test fun choosingNoPlaceTakesTheBookOffTheShelf() {
        lateinit var saved: BookEntity
        val model = open {
            repository.insertShelf(ShelfEntity(1, "Literatura"))
            repository.insertPosition(ShelfPositionEntity(id = 7, shelfId = 1, accessibilityLevel = 2, coordinate = "Prateleira 2"))
            repository.insertBook(book("Iracema", position = 7)); saved = books().single()
        }
        form(model, saved)
        waitFor { shows("Fica em Literatura, prateleira 2.") }
        rule.onNodeWithTag("place_none").performScrollTo().performClick()
        save()
        waitFor { books().single().posicaoEstanteId == null }
    }

    private fun photo(name: String, color: Int): String = File(rule.activity.filesDir, "$name.png").also { file ->
        val image = Bitmap.createBitmap(300, 440, Bitmap.Config.ARGB_8888)
        Canvas(image).apply { drawColor(color); drawCircle(150f, 250f, 90f, Paint().apply { this.color = Color.WHITE }); drawRect(40f, 50f, 260f, 110f, Paint().apply { this.color = Color.BLACK }) }
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }.path

    private fun library() = open {
        repository.insertShelf(ShelfEntity(1, "Literatura", mapX = 0.0, mapZ = 0.0, levelCount = 4))
        repository.insertShelf(ShelfEntity(2, "Infantil", mapX = 1.6, mapZ = 0.0, widthM = 1.6, heightM = 1.3, levelCount = 3, columnCount = 2))
        val titles = listOf("Capitães da Areia", "Dom Casmurro", "Vidas Secas", "A Hora da Estrela", "Quarto de Despejo", "O Cortiço", "Iracema", "Sagarana", "Senhora", "Macunaíma", "O Guarani", "Helena")
        val colors = listOf(Color.rgb(200, 90, 60), Color.rgb(60, 120, 190), Color.rgb(230, 170, 50), Color.rgb(70, 150, 90))
        var next = 1
        for ((shelf, levels, columns) in listOf(Triple(1, 4, 1), Triple(2, 3, 2))) for (level in 1..levels) for (column in 1..columns) {
            repository.insertPosition(ShelfPositionEntity(id = next, shelfId = shelf, accessibilityLevel = 2, coordinate = formatCellCoordinate(level, column, columns)))
            repeat(2 + next % 5) { k ->
                val n = next * 3 + k
                repository.insertBook(book(titles[n % titles.size] + if (n >= titles.size) " ${n / titles.size + 1}" else "", next, if (k % 3 == 1) null else photo("capa$n", colors[n % colors.size])))
            }
            next++
        }
        val blue = repository.getShelfById(2)!!.uid
        repository.editRecords { r, now -> r.withColor(blue, ShelfColor.BLUE, now) }
    }

    /** As capas chegam aos poucos, fora do relógio do teste. */
    private fun settle() = repeat(40) { Thread.sleep(40); rule.waitForIdle() }
    private fun dialogShot(name: String) { settle(); rule.onAllNodes(isDialog()).onLast().captureRoboImage("build/telas/sala-$name.png") }

    @Test fun roomShowsTheShelves_opensABook_andEditsIt() {
        val model = library()
        var edited: BookEntity? = null
        rule.setContent { MyApplicationTheme { ShelvesScreen(model, onEditBook = { edited = it }, onBack = {}) } }
        waitFor { shows("Sala virtual") }
        settle()
        rule.onRoot().captureRoboImage("build/telas/sala-estantes.png")
        rule.onNodeWithTag("cell_1_1").performScrollTo(); settle()
        rule.onRoot().captureRoboImage("build/telas/sala-grade.png")
        rule.onNodeWithTag("open_virtual_room").performScrollTo().performClick()
        waitFor { shows("2 estantes ·") }
        dialogShot("inteira")
        rule.onAllNodes(hasText("Infantil") and hasClickAction()).onLast().performClick()
        waitFor { shows("prateleiras") && shows("Toque num livro") }
        dialogShot("frente")
        // O livro do meio da fila já está com a capa virada. Tocar nela abre a ficha.
        val words = rule.onNodeWithTag("spine_row").fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
        val title = Regex("Livro \\d+ de 22: (.*), Prateleira").find(words)!!.groupValues[1]
        val at = positions().first { p -> p.id == books().first { it.title == title }.posicaoEstanteId }
        rule.onNodeWithTag("spine_row").performClick()
        waitFor { rule.onAllNodes(isDialog()).fetchSemanticsNodes().size == 2 }
        rule.onNodeWithTag("book_details_dialog").assertExists()
        rule.onNodeWithText("Infantil · ${describeShelfCell(cellOf(at)!!, 2)}").assertExists()
        rule.onNodeWithContentDescription("Mais ações do livro").performClick()
        rule.onNodeWithText("Editar livro").performClick()
        waitFor { edited != null }
        assertEquals(title, edited!!.title)
    }

    @Test fun arranging_addsFurniture_andPaintsTheShelf() {
        Appearance.setMode(rule.activity, AppMode.ESCURO)
        val model = library()
        rule.setContent { MyApplicationTheme { VirtualRoom(model, onEditBook = {}, onDismiss = {}) } }
        waitFor { shows("2 estantes ·") }
        rule.onNodeWithText("Arrumar").performClick()
        rule.onNodeWithText("Mesa").performClick()
        waitFor { runBlocking { repository.records.first() }.activeFurniture.size == 1 }
        // O registro chega ao banco um instante antes de a mesa aparecer na tela.
        waitFor { rule.onAllNodes(hasContentDescription("Girar 90 graus")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Girar 90 graus").performClick()
        waitFor { runBlocking { repository.records.first() }.activeFurniture.single().rotationDeg == 90 }
        dialogShot("arrumar")
        rule.onNodeWithContentDescription("Tirar mesa da sala").performClick()
        waitFor { runBlocking { repository.records.first() }.activeFurniture.isEmpty() }
        assertNull(runBlocking { repository.createBackupSnapshot() }.books.firstOrNull { it.posicaoEstanteId == null })
        assertNotNull(rule.onNodeWithText("Pronto").fetchSemanticsNode())
        Appearance.setMode(rule.activity, AppMode.SISTEMA)
    }
}
