package com.example.desktop

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.*
import com.example.data.BorrowerEntity
import com.example.print.CardFormat
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** A escolha do tamanho da carteirinha nas duas janelas do computador. */
@OptIn(ExperimentalTestApi::class)
class CardDialogTest {
    private val dir = Files.createTempDirectory("educlib-carteirinha")
    private val prefs = DesktopPreferences(dir)
    private val ana = BorrowerEntity(id = 1, name = "Ana Beatriz Souza", type = "Aluno", identifier = "2024001", classRoom = "7º A")

    @AfterTest fun cleanUp() { dir.toFile().deleteRecursively() }

    private fun ComposeUiTest.picture(name: String) = File("build/telas").apply { mkdirs() }.let {
        ImageIO.write(onAllNodes(isDialog()).onLast().captureToImage().toAwtImage(), "png", File(it, "$name.png"))
    }

    @Test fun choosingTheCard_isRemembered() = runDesktopComposeUiTest(1024, 768) {
        setContent { DesktopTheme(prefs) { TicketDialog(ana, prefs) {} } }
        waitUntil(timeoutMillis = 8_000) { onAllNodesWithText("Pronta para ler").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Cartão").performClick()
        waitForIdle()
        onNodeWithText("cabe na carteira", substring = true).assertIsDisplayed()
        onNodeWithText("Pronta para ler").assertExists()
        assertEquals(CardFormat.BANK, DesktopPreferences(dir).cardFormat)
        picture("carteirinha-computador")
    }

    @Test fun inALowWindow_theSizesAreReachable_andTheButtonsStay() = runDesktopComposeUiTest(1024, 520) {
        setContent { DesktopTheme(prefs) { TicketDialog(ana, prefs) {} } }
        waitUntil(timeoutMillis = 8_000) { onAllNodesWithText("Pronta para ler").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Imprimir").assertIsDisplayed()
        onNodeWithText("Cartão").performScrollTo().assertIsDisplayed().performClick()
        waitForIdle()
        assertEquals(CardFormat.BANK, prefs.cardFormat)
        picture("carteirinha-janela-baixa")
    }

    @Test fun aClass_takesFewerSheetsAsCards() = runDesktopComposeUiTest(1024, 768) {
        val people = (1..9).map { ana.copy(id = it, name = "Aluno $it", identifier = "20240$it", classRoom = if (it < 5) "7º A" else "8º B") }
        setContent { DesktopTheme(prefs) { PrintAllDialog(cards = true, people, emptyList(), prefs) {} } }
        onNodeWithText("9 carteirinha(s) em 2 folha(s) A4", substring = true).assertExists()
        onNodeWithText("Cartão").performClick()
        waitForIdle()
        onNodeWithText("9 carteirinha(s) em 1 folha(s) A4", substring = true).assertExists()
        picture("carteirinhas-computador")
    }
}
