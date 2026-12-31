package com.example.desktop

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.example.data.BookEntity
import com.example.network.CoverEnd
import com.example.network.CoverRun
import com.example.tools.MissingCoversCard
import com.example.tools.offersCovers
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import org.junit.Rule
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MissingCoversScreenTest {
    @get:Rule val rule = createComposeRule()
    private val dir = Files.createTempDirectory("educlib-capas")

    @AfterTest fun cleanUp() { dir.toFile().deleteRecursively() }

    @Test fun aCoverThatArrivesIsNotAnEdit_andNeverReplacesAnother() {
        val store = LibraryStore(dir.resolve("biblioteca.json"))
        val id = store.saveBook(BookEntity(title = "Iracema", author = "José de Alencar", genre = "", year = 1865, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1))
        val before = store.data.value
        assertTrue(store.fillCover(id, byteArrayOf(1, 2, 3)))
        assertEquals(before, store.data.value); assertEquals(mapOf(id to 1), store.coverChanges.value)
        assertFalse(store.fillCover(id, byteArrayOf(9))); assertFalse(store.fillCover(999, byteArrayOf(9)))
        assertEquals(listOf<Byte>(1, 2, 3), store.covers.read(id)!!.toList())
        // Continua lá ao abrir de novo.
        assertTrue(LibraryStore(dir.resolve("biblioteca.json")).covers.find(id) != null)
    }

    @Test fun theCardOffers_countsAndSaysHowItEnded() {
        val run = mutableStateOf<CoverRun?>(null)
        var started = 0; var stopped = 0; var closed = 0
        rule.setContent { DesktopTheme(DesktopPreferences(dir)) { MissingCoversCard(128, run.value, { started++ }, { stopped++ }, { closed++ }) } }
        rule.onNodeWithText("Faltam as capas de 128 livros").assertExists()
        rule.onNodeWithTag("covers_start").performClick(); assertEquals(1, started)
        run.value = CoverRun(128, 34, 30); rule.waitForIdle()
        rule.onNodeWithText("34 de 128 livros.", substring = true).assertExists()
        File("build/telas").apply { mkdirs() }.let { ImageIO.write(rule.onRoot().captureToImage().toAwtImage(), "png", File(it, "capas-andamento.png")) }
        rule.onNodeWithTag("covers_stop").performClick(); assertEquals(1, stopped)
        run.value = CoverRun(128, 20, 16, CoverEnd.NO_ANSWER); rule.waitForIdle()
        rule.onNodeWithText("As bases de livros não responderam.", substring = true).assertExists()
        rule.onNodeWithText("Continuar").performClick(); assertEquals(2, started)
        run.value = CoverRun(128, 128, 110, CoverEnd.DONE); rule.waitForIdle()
        rule.onNodeWithText("110 capas baixadas").assertExists(); rule.onNodeWithTag("covers_close").performClick(); assertEquals(1, closed)
    }

    @Test fun whoClosedTheCardOnlySeesItAgainWithMoreBooks() {
        assertFalse(offersCovers(4, null, 0)); assertTrue(offersCovers(5, null, 0)); assertFalse(offersCovers(44, null, 40)); assertTrue(offersCovers(45, null, 40)); assertTrue(offersCovers(0, CoverRun(1), 40))
    }
}
