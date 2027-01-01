package com.example.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.example.data.AppDatabase
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LibraryRepository
import com.example.ui.theme.AppMode
import com.example.ui.theme.AppStyle
import com.example.ui.theme.Appearance
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** O app inteiro no tablet: menu e conteúdo têm de parecer a mesma tela, em qualquer tema. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1100dp-h650dp-xhdpi", sdk = [35])
class TabletLookTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    @After fun restore() { Appearance.setMode(rule.activity, AppMode.SISTEMA); Appearance.setStyle(rule.activity, AppStyle.VIDRO) }

    private fun photo(name: String, color: Int): String = File(rule.activity.filesDir, "$name.png").also { file ->
        val image = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888); Canvas(image).drawColor(color)
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }.path

    private fun open(mode: AppMode, count: Int, style: AppStyle = AppStyle.VIDRO) {
        Appearance.setMode(rule.activity, mode); Appearance.setStyle(rule.activity, style)
        val repository = LibraryRepository(androidx.room.Room.inMemoryDatabaseBuilder(rule.activity, AppDatabase::class.java).build())
        val titles = listOf("A Hora da Estrela", "Capitães da Areia", "Dom Casmurro", "Helena", "Iracema", "Macunaíma", "O Cortiço", "O Guarani", "Quarto de Despejo", "Sagarana")
        val colors = listOf(Color.rgb(200, 90, 60), Color.rgb(60, 120, 190), Color.rgb(245, 240, 225), Color.rgb(20, 24, 40))
        runBlocking {
            titles.take(count).forEachIndexed { i, title ->
                repository.insertBook(BookEntity(title = title, author = "Autoria $i", genre = "Romance", year = 1937, location = "", photoPath = if (i % 3 == 2) null else photo("tablet$i", colors[i % 4]), totalQuantity = 2, availableQuantity = 1))
            }
            if (count > 0) repository.insertBorrower(BorrowerEntity(name = "Ana Souza", type = "Aluno", identifier = "7º A"))
        }
        rule.setContent { MyApplicationTheme { MainLibraryAppContent(LibraryViewModel(repository)) } }
        rule.waitUntil(5_000) { rule.waitForIdle(); rule.onAllNodesWithText(if (count == 0) "Seu acervo está vazio" else "Dom Casmurro").fetchSemanticsNodes().isNotEmpty() || rule.onAllNodesWithText("Destaques").fetchSemanticsNodes().isNotEmpty() }
    }
    private fun shot(name: String) = repeat(2) { rule.onRoot().captureRoboImage("build/telas/tablet-$name.png"); repeat(15) { Thread.sleep(40); rule.waitForIdle() } }

    /** O fundo em dois pontos à mesma altura: à esquerda do menu e na margem direita da tela. */
    private fun page(): List<Int> {
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        val image = rule.onRoot().captureToImage().asAndroidBitmap()
        return listOf(3, image.width - 3).map { image.getPixel(it, image.height / 4) }
    }
    private fun near(a: Int, b: Int) = listOf(Color.red(a) - Color.red(b), Color.green(a) - Color.green(b), Color.blue(a) - Color.blue(b)).all { kotlin.math.abs(it) <= 10 }

    @Test fun emptyCatalog_looksLikeTheOtherTabs() {
        for (mode in listOf(AppMode.CLARO, AppMode.ESCURO)) {
            if (mode == AppMode.CLARO) open(mode, 0) else { Appearance.setMode(rule.activity, mode); rule.waitForIdle() }
            val catalog = page()
            rule.onAllNodesWithText("Leitores").onFirst().performClick()
            assertEquals("$mode", page(), catalog)
            rule.onAllNodesWithText("Acervo").onFirst().performClick(); rule.waitForIdle()
            shot("vazio-$mode")
        }
    }

    @Test fun coverColor_goesUnderTheMenuToo_andLeavesWithTheTab() = checkTint(AppMode.CLARO)
    @Test fun coverColor_inTheDark() = checkTint(AppMode.ESCURO)
    @Test fun coverColor_inTheExpressiveStyle() = checkTint(AppMode.CLARO, AppStyle.EXPRESSIVE)
    private fun checkTint(mode: AppMode, style: AppStyle = AppStyle.VIDRO) {
        open(mode, 10, style); shot("livros-$style-$mode")
        val (left, right) = page()
        assertTrue("emenda entre o menu e o Acervo em $mode: ${Integer.toHexString(left)} e ${Integer.toHexString(right)}", near(left, right))
        rule.onAllNodesWithText("Leitores").onFirst().performClick(); rule.waitForIdle()
        val plain = page() // à esquerda ainda há a sombra do menu
        assertNotEquals("com livros, a capa dá o tom", plain[1], right)
        assertEquals("as outras abas ficam com o fundo do tema", com.example.ui.theme.EducColors.current.paper.toArgb(), plain[1])
    }

    @Test fun scrolledAndDetails() {
        open(AppMode.CLARO, 10)
        rule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(5); rule.waitForIdle(); shot("rolado")
        rule.onAllNodesWithTag("book_card_Dom Casmurro").onFirst().performClick(); rule.waitForIdle(); shot("detalhes")
    }

    /** A fila abre o Acervo, inteira e grande, antes dos destaques. É a tela do tablet de quem pediu: 1920 × 1200, com a letra grande. */
    private fun rowFirst(name: String) {
        open(AppMode.CLARO, 10); shot(name)
        val row = rule.onNodeWithTag("spine_row").fetchSemanticsNode()
        assertTrue("a fila do tablet é maior que a do celular", row.size.height > 1.35f * with(rule.density) { com.example.room.SPINE_ROW_HEIGHT.toPx() })
        assertTrue("cabe inteira sem rolar, com o título embaixo", row.boundsInRoot.height >= row.size.height - 1 && row.boundsInRoot.bottom < rule.onRoot().fetchSemanticsNode().size.height)
        rule.onNodeWithContentDescription("Próximo livro").assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("Destaques").fetchSemanticsNodes().all { it.boundsInRoot.top > row.boundsInRoot.bottom })
    }
    @Test @Config(qualifiers = "w1280dp-h800dp-hdpi") fun theBookRowComesFirst_andIsBig() = rowFirst("fila-primeiro")
    @Test @Config(qualifiers = "w1280dp-h800dp-hdpi", fontScale = 1.3f) fun theBookRowComesFirst_withLargeText() = rowFirst("fila-letra-grande")
    @Test @Config(qualifiers = "w800dp-h1280dp-hdpi") fun theBookRowComesFirst_upright() = rowFirst("fila-em-pe")

    /** Sem foto, o título é a capa; o cartão não pode escrevê-lo de novo por cima. */
    @Test @Config(qualifiers = "w1280dp-h800dp-hdpi", fontScale = 1.3f) fun aBookWithoutAPhoto_saysItsTitleOnce() {
        open(AppMode.CLARO, 10)
        rule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(5); rule.waitForIdle(); shot("sem-foto")
        val card = rule.onAllNodesWithTag("book_card_Dom Casmurro", useUnmergedTree = true).onFirst()
        val texts = card.fetchSemanticsNode().let { n -> generateSequence(listOf(n)) { l -> l.flatMap { it.children }.ifEmpty { null } }.flatten().toList() }
            .mapNotNull { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString()?.let { it to n.boundsInRoot } }
        assertEquals(1, texts.count { it.first == "Dom Casmurro" })
        // Nenhum texto do cartão encosta em outro.
        val lines = texts.filter { it.first.isNotBlank() }.sortedBy { it.second.top }
        lines.zipWithNext().forEach { (a, b) -> assertTrue("${a.first} por cima de ${b.first}", a.second.bottom <= b.second.top + 1f) }
    }

    /** Em pé, o menu deixa o Acervo estreito, e o botão de adicionar sumia. */
    @Test @Config(qualifiers = "w700dp-h1100dp-xhdpi") fun upright_canAddABook() {
        open(AppMode.CLARO, 0); shot("em-pe")
        rule.onNodeWithTag("add_book_button_header").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("book_title_input").fetchSemanticsNodes().isNotEmpty() }
    }
    @Test @Config(qualifiers = "w800dp-h1280dp-xhdpi") fun uprightLarge_canAddABook() {
        open(AppMode.CLARO, 10); shot("em-pe-grande")
        rule.onNodeWithText("Adicionar livro").assertExists()
    }
    /** No Expressive o botão fica no menu, e não se repete no Acervo. */
    @Test @Config(qualifiers = "w700dp-h1100dp-xhdpi") fun uprightExpressive_addsFromTheMenu() {
        open(AppMode.CLARO, 0, AppStyle.EXPRESSIVE); shot("em-pe-expressive")
        rule.onNodeWithTag("add_book_button_header").assertDoesNotExist()
        rule.onNodeWithContentDescription("Novo livro").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("book_title_input").fetchSemanticsNodes().isNotEmpty() }
    }
    /** O celular continua só com o + flutuante. */
    @Test @Config(qualifiers = "w411dp-h891dp-xhdpi") fun phone_hasOnlyTheFloatingButton() {
        open(AppMode.CLARO, 0)
        rule.onNodeWithTag("add_book_button_header").assertDoesNotExist()
    }
}
