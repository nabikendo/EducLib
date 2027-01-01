package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.data.AppDatabase
import com.example.data.BookEntity
import com.example.data.LibraryRepository
import com.example.ui.AppIconChoices
import com.example.ui.AppIconGallery
import com.example.ui.LibraryViewModel
import com.example.ui.LockScreen
import com.example.ui.MainLibraryAppContent
import com.example.ui.theme.AppMode
import com.example.ui.theme.AppStyle
import com.example.ui.theme.Appearance
import com.example.ui.theme.EducAccent
import com.example.ui.theme.LibraryPaper
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Abre as telas principais em cada tema. Falha se alguma quebrar; as imagens saem em build/telas. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class GreetingScreenshotTest(private val style: AppStyle, private val mode: AppMode, private val accent: EducAccent) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{1}-{2}")
        fun themes() = listOf(
            arrayOf<Any>(AppStyle.VIDRO, AppMode.CLARO, EducAccent.VERDE),
            arrayOf<Any>(AppStyle.VIDRO, AppMode.ESCURO, EducAccent.AZUL),
            arrayOf<Any>(AppStyle.EXPRESSIVE, AppMode.CLARO, EducAccent.AMEIXA),
            arrayOf<Any>(AppStyle.EXPRESSIVE, AppMode.ESCURO, EducAccent.TERRACOTA)
        )
    }

    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** A aparência é uma só para o aplicativo inteiro: sem isto, o teste seguinte abriria com o último tema daqui. */
    @org.junit.After fun restore() {
        Appearance.setStyle(rule.activity, AppStyle.VIDRO); Appearance.setMode(rule.activity, AppMode.SISTEMA); Appearance.setAccent(rule.activity, EducAccent.VERDE)
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/telas/$style-$mode-$name.png")
    }

    private fun theme() {
        Appearance.setStyle(rule.activity, style)
        Appearance.setMode(rule.activity, mode)
        Appearance.setAccent(rule.activity, accent)
        // Sem esta conferência o teste passava desenhando quatro vezes o tema padrão.
        org.junit.Assert.assertEquals(mode == AppMode.ESCURO, com.example.ui.theme.EducColors.current.isDark)
        org.junit.Assert.assertEquals(style to accent, Appearance.style to Appearance.accent)
    }

    private fun openApp() {
        theme()
        val repository = LibraryRepository(androidx.room.Room.inMemoryDatabaseBuilder(rule.activity, AppDatabase::class.java).build())
        runBlocking {
            listOf(
                "Capitães da Areia" to "Jorge Amado", "Dom Casmurro" to "Machado de Assis", "Vidas Secas" to "Graciliano Ramos",
                "A Hora da Estrela" to "Clarice Lispector", "Quarto de Despejo" to "Carolina Maria de Jesus", "O Cortiço" to "Aluísio Azevedo",
                "Iracema" to "José de Alencar", "Sagarana" to "Guimarães Rosa"
            ).forEach { (t, a) ->
                repository.insertBook(BookEntity(title = t, author = a, genre = "Romance", year = 1937, location = "Corredor B", photoPath = null, totalQuantity = 3, availableQuantity = 2))
            }
        }
        val model = LibraryViewModel(repository)
        rule.setContent { MyApplicationTheme { MainLibraryAppContent(model) } }
        // No tablet a fila abre o Acervo, e a tela pode acabar antes do primeiro cartão.
        rule.waitUntil(5_000) { rule.onAllNodesWithText("A Hora da Estrela", substring = true).fetchSemanticsNodes().isNotEmpty() || rule.onAllNodesWithTag("spine_row").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun phone() {
        openApp()
        shot("acervo")
        // Ao rolar, o título reaparece flutuando; tocar nele volta ao começo.
        rule.onNodeWithTag("titulo_ao_rolar").assertDoesNotExist()
        rule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(7)
        rule.waitForIdle()
        shot("rolado")
        rule.onNodeWithTag("titulo_ao_rolar").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("titulo_ao_rolar").assertDoesNotExist()
        rule.onAllNodesWithText("Ajustes").onFirst().performClick()
        // A tela principal traz só os assuntos; os itens ficam dentro de cada um.
        rule.onNodeWithText("Relatórios").assertDoesNotExist()
        shot("ajustes")
        rule.onNodeWithTag("ajustes_aparencia").performClick()
        shot("ajustes-aparencia")
        rule.onNodeWithText("Tema").performClick()
        shot("tema")
        // Trocar de estilo não pode tirar a pessoa da tela Tema.
        val other = AppStyle.entries.first { it != style }
        rule.onAllNodesWithText(other.label).onFirst().performClick()
        rule.waitForIdle()
        org.junit.Assert.assertEquals(other, Appearance.style)
        rule.onNodeWithText("Terracota").assertExists()
    }

    @Test @Config(qualifiers = "w1100dp-h700dp-hdpi") fun tablet() {
        openApp()
        shot("tablet-acervo")
        rule.onAllNodesWithText("Ajustes").onFirst().performClick()
        rule.onNodeWithText("Inventário").assertExists()
        shot("tablet-ajustes")
    }

    @Test fun iconsAndLock() {
        theme()
        rule.setContent {
            MyApplicationTheme {
                Column(Modifier.fillMaxSize().background(LibraryPaper).verticalScroll(rememberScrollState()).padding(16.dp)) {
                    AppIconGallery(AppIconChoices.Opcao.ESTANTE) {}
                }
            }
        }
        shot("icones")
    }

    /** As peças do estilo nas telas de ferramentas: no Expressive a exportação é um botão só, com a seta. */
    @Test fun tools() {
        theme()
        val books = listOf("Dom Casmurro", "Vidas Secas", "Iracema").mapIndexed { i, t -> BookEntity(id = i + 1, title = t, author = "Autor", genre = "Romance", year = 1937, location = "", photoPath = null, totalQuantity = 3, availableQuantity = 2, uid = "u$i") }
        val reader = com.example.data.BorrowerEntity(id = 1, name = "Leitor de exemplo", type = "Aluno", identifier = "1", classRoom = "13.01")
        val now = System.currentTimeMillis()
        val loan = com.example.data.LoanEntity(id = 1, bookId = 1, bookTitle = "Dom Casmurro", bookAuthor = "Autor", borrowerName = reader.name, borrowerClass = "13.01", loanDate = now, dueDate = now + 86_400_000, borrowerId = 1)
        val files = mutableListOf<String>()
        rule.setContent {
            MyApplicationTheme {
                Column(Modifier.fillMaxSize().background(LibraryPaper).verticalScroll(rememberScrollState()).padding(16.dp)) {
                    com.example.tools.ReportsView(listOf(loan), listOf(reader), { name, _ -> files += name }, onExportPdf = { _, _ -> })
                    com.example.tools.InventoryView(
                        books, emptyList(), emptyList(), com.example.tools.InventoryState(startedAt = now, counts = mapOf("u0" to com.example.tools.BookCount(3, 3))), {},
                        onExport = { name, _ -> files += name }, onExportPdf = { _, _ -> }
                    )
                    com.example.ui.DownloadLine(Modifier.padding(top = 20.dp))
                }
            }
        }
        shot("ferramentas")
        val more = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Outras formas de exportar"))
        if (style == AppStyle.EXPRESSIVE) {
            repeat(2) { more[it].performScrollTo().performClick(); rule.waitForIdle(); if (it == 0) shot("exportar"); rule.onAllNodesWithText("(CSV)", substring = true).onFirst().performClick() }
        } else {
            more.assertCountEquals(0)
            listOf("Exportar por turma (CSV)", "Planilha (CSV)").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        }
        rule.waitForIdle()
        org.junit.Assert.assertEquals(listOf("educlib-turmas.csv", "educlib-inventario.csv"), files)
    }

    /** No Expressive, a vista e o zoom do mapa ficam na barra flutuante. */
    @Test fun map() {
        theme()
        rule.setContent {
            MyApplicationTheme {
                com.example.map.LibraryMap3DDialog(listOf(com.example.data.ShelfEntity(1, "Norte", uid = "n1"), com.example.data.ShelfEntity(2, "Sul", uid = "s1")), emptyList(), emptyList(), onSaveShelf = {}, onDismiss = {})
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText(if (style == AppStyle.EXPRESSIVE) "3D" else "Vista 3D").assertIsSelected()
        listOf("Aproximar", "Afastar").forEach { rule.onNodeWithContentDescription(it).performClick() }
        rule.onNode(androidx.compose.ui.test.isDialog()).captureRoboImage("build/telas/$style-$mode-mapa.png")
        rule.onNodeWithText("Planta").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Planta").assertIsSelected()
    }

    @Test fun lock() {
        theme()
        rule.setContent { MyApplicationTheme { LockScreen() } }
        shot("bloqueio")
    }
}
