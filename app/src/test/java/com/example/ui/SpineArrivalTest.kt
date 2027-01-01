package com.example.ui

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.example.data.BookEntity
import com.example.room.CatalogSpines
import com.example.room.rememberCoverArt
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A entrada da fila de livros no tablet: desliza uma vez, sem anunciar os livros que passam, e cede ao dedo. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1000dp-h700dp-hdpi", sdk = [35])
class SpineArrivalTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val books = (1..40).map { BookEntity(id = it, title = "Livro $it", author = "Autoria $it", isbn = "", genre = "Romance", year = 1937, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1) }
    private var arrived by mutableStateOf(false)
    private var open by mutableStateOf(true)

    private fun start(animate: Boolean = true) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            // As figuras nunca chegam: só as cores são desenhadas, e duas imagens só diferem se a fila andou.
            val art = rememberCoverArt { _, _ -> awaitCancellation() }
            MyApplicationTheme {
                if (open) CatalogSpines(books, emptyList(), emptyList(), art, order = 0, expanded = true, onExpand = {}, animate = animate, onOpen = {}, height = 250.dp, arriving = !arrived, onArrived = { arrived = true })
            }
        }
        frames()
    }
    private fun frames(count: Int = 2) = repeat(count) { rule.mainClock.advanceTimeByFrame() }
    private fun row() = rule.onNodeWithTag("spine_row")
    private fun picture(): Bitmap = row().captureToImage().asAndroidBitmap()

    @Test fun glidesInOnce_withTheTitleAlreadyThere() {
        start()
        val first = picture()
        assertFalse(arrived)
        row().assertContentDescriptionContains("Livro 13 de 40", substring = true)
        rule.onNodeWithText("Livro 13").assertIsDisplayed()
        rule.mainClock.advanceTimeBy(3_000); frames()
        val settled = picture()
        assertTrue(arrived); assertFalse("a fila andou", first.sameAs(settled))
        open = false; frames(); open = true; frames(3)
        assertTrue("ao voltar, ela já está no lugar", picture().sameAs(settled))
    }

    @Test fun withReducedMotion_itIsAlreadyInPlace() {
        start(animate = false)
        val first = picture()
        assertTrue(arrived)
        rule.mainClock.advanceTimeBy(3_000); frames()
        assertTrue(first.sameAs(picture()))
    }

    @Test fun aFingerTakesOver() {
        start(); frames(4)
        assertFalse(arrived)
        row().performTouchInput { down(center); repeat(6) { moveBy(androidx.compose.ui.geometry.Offset(-60f, 0f)) } }
        frames(3)
        assertTrue("o dedo encerra a entrada", arrived)
        row().performTouchInput { up() }
        rule.mainClock.advanceTimeBy(3_000); frames()
        // O título volta a acompanhar a fila.
        val spoken = row().fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].single()
        rule.onNodeWithText(spoken.substringAfter(": ").substringBefore(",")).assertIsDisplayed()
    }
}
