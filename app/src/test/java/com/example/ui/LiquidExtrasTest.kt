package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.example.glass.glassSource
import com.example.glass.rememberGlassState
import com.example.ui.theme.AppMode
import com.example.ui.theme.Appearance
import com.example.ui.theme.LibraryForestDeep
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryPaper
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A gota das abas: segurar e arrastar escolhe a aba debaixo do dedo; um toque curto continua valendo. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h400dp-xhdpi", sdk = [35])
class LiquidExtrasTest {
    @get:Rule val rule = createComposeRule()
    private var tab by mutableIntStateOf(0)

    private fun open() = rule.setContent {
        MyApplicationTheme {
            val glass = rememberGlassState()
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().glassSource(glass).background(LibraryPaper)) {
                    repeat(12) { Text("Livro $it do acervo", Modifier.fillMaxWidth().height(34.dp).background(if (it % 2 == 0) Color(0xFFB5523B) else Color(0xFF2E6B57)), color = Color.White) }
                }
                AddBookDrop(glass, visible = tab == 0) {}
                GlassTabBar(glass, tab, { tab = it }, Modifier.align(Alignment.BottomCenter).padding(10.dp).testTag("barra"))
            }
        }
    }

    /** As capas passam por baixo da barra: os nomes têm de se ler por cima da mais clara e da mais escura. */
    @Test fun osNomesSeLeemPorCimaDeQualquerCapa() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        fun contrast(a: Color, b: Color) = (a.luminance() + .05f to b.luminance() + .05f).let { (x, y) -> maxOf(x, y) / minOf(x, y) }
        var cover by mutableStateOf(Color.White); var chosen = Color.Black; var other = Color.Black
        rule.setContent {
            MyApplicationTheme {
                chosen = LibraryForestDeep; other = LibraryInk
                val glass = rememberGlassState()
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().glassSource(glass).background(cover))
                    GlassTabBar(glass, 0, {}, Modifier.align(Alignment.BottomCenter).padding(10.dp))
                }
            }
        }
        try {
            for (mode in listOf(AppMode.CLARO, AppMode.ESCURO)) {
                rule.runOnUiThread { Appearance.setMode(context, mode) }
                for (color in listOf(Color.White, Color(0xFFF5F0E1), Color(0xFFFFD400), Color(0xFFD32020), Color(0xFF3C78BE), Color(0xFF206C4B), Color.Black)) {
                    cover = color; rule.waitForIdle()
                    val image = rule.onRoot().captureToImage().asAndroidBitmap()
                    for ((name, ink) in listOf("Acervo" to chosen, "Leitores" to other)) {
                        val text = rule.onNodeWithText(name, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
                        val behind = Color(image.getPixel((text.left - 4).toInt(), text.center.y.toInt()))
                        assertTrue("$name em $mode sobre $color: ${contrast(ink, behind)}", contrast(ink, behind) >= 4.5f)
                    }
                }
            }
        } finally { rule.runOnUiThread { Appearance.setMode(context, AppMode.SISTEMA) } }
    }

    @Test fun toqueCurtoEscolheAAba() {
        open()
        rule.onNodeWithText("Leitores").performClick()
        rule.runOnIdle { assertEquals(2, tab) }
    }

    @Test fun arrastarAGotaEscolheAAbaDebaixoDoDedo() {
        open()
        rule.onNodeWithTag("barra").performTouchInput {
            down(Offset(width / 8f, height / 2f))
            advanceEventTime(300)
            repeat(10) { moveBy(Offset(width / 20f, 0f)) }
        }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals("só escolhe ao soltar", 0, tab) }
        rule.onRoot().captureRoboImage("build/telas/gota-no-alto.png")
        rule.onNodeWithTag("barra").performTouchInput { up() }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(2, tab) }
        rule.onNodeWithText("Leitores").assertIsSelected()
        rule.onRoot().captureRoboImage("build/telas/gota-solta.png")
    }

    @Test fun botaoDeAdicionarSeSeparaDaBarra() {
        tab = 1
        open()
        rule.onNodeWithTag("fab_add_book").assertDoesNotExist()
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { tab = 0 }
        repeat(5) { rule.mainClock.advanceTimeBy(48); rule.onRoot().captureRoboImage("build/telas/botao-saindo-$it.png") }
        rule.mainClock.autoAdvance = true
        rule.onNodeWithTag("fab_add_book").assertExists()
    }

    @Test fun topoDesfocaAosPoucosQuandoAListaRola() {
        val title = ScrollTitle()
        rule.setContent {
            MyApplicationTheme {
                val glass = rememberGlassState()
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().glassSource(glass).background(LibraryPaper)) {
                        repeat(12) { Text("Livro $it do acervo municipal", Modifier.fillMaxWidth().height(28.dp)) }
                    }
                    TopEdge(glass, title, Modifier.align(Alignment.TopCenter))
                }
            }
        }
        rule.onRoot().captureRoboImage("build/telas/topo-parado.png")
        rule.runOnIdle { title.current = ScrollTitle.Entry("Acervo", LazyGridState()) }
        rule.onRoot().captureRoboImage("build/telas/topo-rolado.png")
    }
}
