package com.example.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.camera.FakeCamera
import com.example.camera.LocalCameraFeed
import com.example.camera.ReadFilter
import com.example.camera.equip
import com.example.data.AppDatabase
import com.example.data.BookEntity
import com.example.data.BookToFind
import com.example.data.BorrowerEntity
import com.example.data.LibraryRepository
import com.example.security.DeskMode
import com.example.tools.InventoryState
import com.example.tools.InventoryView
import com.example.ui.theme.MyApplicationTheme
import com.google.zxing.BarcodeFormat
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock

/** A câmera nos lugares em que o app a usa: no balcão, no inventário e no Acervo. A imagem é de mentira; o resto é o app. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class CameraFlowsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val camera = FakeCamera()
    private lateinit var model: LibraryViewModel
    private val areia = "9788535914061"
    private val vidas = "9788501012074"

    @After fun leave() = DeskMode.stop(rule.activity)

    private fun start(free: Int = 2) {
        rule.activity.equip()
        val repository = LibraryRepository(androidx.room.Room.inMemoryDatabaseBuilder(rule.activity, AppDatabase::class.java).build())
        runBlocking {
            repository.insertBook(book("Capitães da Areia", areia, free)); repository.insertBook(book("Vidas Secas", vidas, 1))
            repository.insertBorrower(BorrowerEntity(name = "Ana Souza", type = "Aluno", identifier = "2024001", classRoom = "8º A"))
        }
        model = LibraryViewModel(repository)
    }
    private fun book(title: String, isbn: String, free: Int) =
        BookEntity(title = title, author = "Autor", genre = "", year = 1937, location = "", photoPath = null, totalQuantity = 2, availableQuantity = free, isbn = isbn)

    private fun waitFor(condition: () -> Boolean) = rule.waitUntil(5_000) { rule.waitForIdle(); condition() }
    private fun exists(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun says(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun tap(tag: String) { rule.onNodeWithTag(tag).performClick(); rule.waitForIdle() }
    private fun read(code: String, format: BarcodeFormat = BarcodeFormat.EAN_13) {
        ShadowSystemClock.advanceBy(Duration.ofMillis(ReadFilter.REST_MS + 20))
        camera.read(code, format); rule.waitForIdle()
    }

    @Test fun theDesk_lendsAndTakesBackAPile_withoutClosingTheCamera() {
        start(); model.openDesk(rule.activity)
        rule.setContent { CompositionLocalProvider(LocalCameraFeed provides camera.feed) { LibraryApp(model) } }
        waitFor { model.allBooks.value.size == 2 && model.allBorrowers.value.size == 1 }

        tap("camera_balcao")
        assertFalse("as fotos do aparelho não são do monitor", exists("camera_foto"))
        read("2024001", BarcodeFormat.QR_CODE); assertTrue(says("Agora leia os livros") && says("Ana Souza"))
        read(areia); assertTrue(says("Para Ana Souza") && says("Concluir · 1 livro"))
        read(vidas); assertTrue(says("Concluir · 2 livros")); assertTrue("a câmera continua aberta", exists("camera"))
        tap("camera_concluir"); assertFalse(exists("camera"))
        rule.onNodeWithTag("confirmar_emprestimo").assertIsEnabled().performClick()
        waitFor { model.loans.value.size == 2 }

        tap("balcao_devolver"); tap("camera_balcao")
        read("2024001", BarcodeFormat.QR_CODE); assertTrue(says("Está com 2 livros"))
        read(areia); assertTrue(says("Falta 1 livro de Ana Souza"))
        read(vidas); assertTrue(says("Era o último livro de Ana Souza"))
        rule.mainClock.advanceTimeBy(1_500); rule.waitForIdle()
        assertFalse("sem mais nada para ler, ela fecha sozinha", exists("camera"))
        rule.onNodeWithTag("confirmar_devolucao").assertIsEnabled().performClick()
        waitFor { model.loans.value.all { it.returnDate != null } }
    }

    @Test fun theInventory_countsOneBookAfterTheOther() {
        rule.activity.equip()
        val books = listOf("Capitães da Areia" to areia, "Vidas Secas" to vidas).mapIndexed { i, (title, isbn) -> book(title, isbn, 1).copy(id = i + 1, uid = "u$i", totalQuantity = 1) }
        var state by mutableStateOf<InventoryState?>(InventoryState(startedAt = 1_796_000_000_000))
        rule.setContent {
            CompositionLocalProvider(LocalCameraFeed provides camera.feed) {
                MyApplicationTheme {
                    InventoryView(
                        books, emptyList(), emptyList(), state, { state = it }, onExport = { _, _ -> }, onExportPdf = { _, _ -> }, modifier = Modifier.verticalScroll(rememberScrollState()),
                        scanButton = { reply, waiting, onCode -> InventoryCamera(reply, waiting, onCode) }
                    )
                }
            }
        }
        rule.onNodeWithContentDescription("Ler com a câmera").performScrollTo().performClick(); rule.waitForIdle()
        read(areia); assertTrue(says("Conferido") && says("Concluir · 1 de 2"))
        read(vidas); assertTrue(says("Concluir · 2 de 2") && exists("camera"))
        assertEquals(setOf("u0", "u1"), state!!.counts.keys)
        tap("camera_concluir"); assertFalse(exists("camera"))
        rule.onNodeWithContentDescription("Ler com a câmera").performScrollTo().performClick(); rule.waitForIdle()
        assertFalse("aberta de novo, ela não repete a resposta da vez passada", exists("camera_resposta"))
        tap("fechar_camera")
    }

    @Test fun theCatalog_opensTheBook_andStartsTheFormOfAMissingOne() {
        start(free = 0)
        rule.setContent { CompositionLocalProvider(LocalCameraFeed provides camera.feed) { MyApplicationTheme { CatalogTab(model, onAddBookClick = {}, onEditBookClick = {}) } } }
        waitFor { model.allBooks.value.size == 2 }
        tap("scanner_station_button")
        read(areia); assertTrue(says("Esgotado") && says("Ver ficha"))
        read("9788535914849"); assertTrue(says("Livro fora do acervo") && says("ISBN 9788535914849"))
        tap("camera_acao")
        assertFalse(exists("camera")); assertEquals("9788535914849" to true, model.bookForm!!.let { it.draft!!.isbn to it.search })
        tap("scanner_station_button"); read(areia); tap("camera_acao")
        waitFor { exists("book_details_dialog") }
    }

    @Test fun theFormOfABookReadByTheCamera_startsSearchingByItself() {
        start(); model.bookForm = BookForm(BookToFind("9788535914849"), search = true)
        rule.setContent { MyApplicationTheme { AddEditBookScreen(null, model) {} } }
        rule.waitForIdle()
        // Com ou sem internet no teste: ou ainda procura, ou já diz o que achou.
        assertTrue(says("Buscando o livro…") || exists("scan_isbn_note"))
    }
}
