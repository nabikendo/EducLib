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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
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
import com.example.ui.theme.AppStyle
import com.example.ui.theme.Appearance
import com.example.ui.theme.EducAccent
import com.example.ui.theme.LibraryPaper
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.contrastRatio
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

    /**
     * As capas passam por baixo da barra: nomes e ícones têm de se ler por cima da mais clara e da mais escura, em qualquer cor que a
     * pessoa escolher. Mede o que foi desenhado: a letra é o ponto que mais contrasta com o vidro em volta dela.
     */
    @Test fun osNomesSeLeemPorCimaDeQualquerCapa() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        var cover by mutableStateOf(Color.White)
        rule.setContent {
            MyApplicationTheme {
                val glass = rememberGlassState()
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().glassSource(glass).background(cover))
                    GlassTabBar(glass, 0, {}, Modifier.align(Alignment.BottomCenter).padding(10.dp))
                }
            }
        }
        val problems = mutableListOf<String>()
        try {
            // null são as cores do papel de parede.
            for (accent in EducAccent.entries + null) for (mode in listOf(AppMode.CLARO, AppMode.ESCURO, AppMode.AMOLED)) {
                rule.runOnUiThread {
                    Appearance.setStyle(context, AppStyle.VIDRO); Appearance.setMode(context, mode)
                    if (accent == null) Appearance.useSystemColors(context) else Appearance.setAccent(context, accent)
                }
                for (color in listOf(Color.White, Color(0xFFF5F0E1), Color(0xFFFFD400), Color(0xFFD32020), Color(0xFF3C78BE), Color(0xFF206C4B), Color.Black)) {
                    cover = color; rule.waitForIdle()
                    val image = rule.onRoot().captureToImage().asAndroidBitmap()
                    for (name in listOf("Acervo", "Leitores")) {
                        val text = rule.onNodeWithText(name, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
                        val behind = Color(image.getPixel((text.left - 4).toInt(), text.center.y.toInt()))
                        fun drawn(area: Rect) = (area.top.toInt() until area.bottom.toInt()).maxOf { y ->
                            (area.left.toInt() until area.right.toInt()).maxOf { x -> contrastRatio(Color(image.getPixel(x, y)), behind) }
                        }
                        val icon = with(rule.density) { Rect(text.center.x - 12.dp.toPx(), text.top - 24.dp.toPx(), text.center.x + 12.dp.toPx(), text.top) }
                        for ((what, ratio, min) in listOf(Triple("letra", drawn(text), 4.5), Triple("ícone", drawn(icon), 3.0)))
                            if (ratio < min) problems += "$what de $name em ${accent ?: "papel de parede"} $mode sobre $color: %.2f".format(ratio)
                    }
                }
            }
        } finally { rule.runOnUiThread { Appearance.setMode(context, AppMode.SISTEMA); Appearance.setAccent(context, EducAccent.VERDE) } }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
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
