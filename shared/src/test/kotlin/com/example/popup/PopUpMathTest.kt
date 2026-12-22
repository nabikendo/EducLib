package com.example.popup

import com.example.data.BookEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.map.ShelfCell
import com.example.map.shelfContents
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PopUpMathTest {
    private val origin = V3(0f, 0f, 0f)

    /** Papel não estica: em qualquer momento da virada, os lados do piso medem o mesmo. */
    @Test fun floorNeverStretches() {
        for (step in 0..40) for (room in 0..3) {
            val s = Spread(room, step / 10f)
            if (s.opening > 90.01f) continue
            assertEquals(1f, s.corner.distance(s.left), 0.002f)
            assertEquals(1f, s.corner.distance(s.right), 0.002f)
            assertEquals(sqrt(2f), s.corner.distance(origin), 0.002f)
        }
    }

    @Test fun openPage_isFlat_andNeighboursAreFolded() {
        val open = Spread(2, 2f)
        assertEquals(90f, open.opening, 0.001f)
        assertEquals(0f, open.corner.y, 0.01f)
        assertEquals(1f, open.openness, 0f)
        for (n in listOf(1, 3)) { assertEquals(0f, Spread(n, 2f).openness, 0f); assertTrue(Spread(n, 2f).corner.y > 0.5f) }
        assertEquals(2, spreadsToPaint(5, 2f).last().index)
    }

    @Test fun leavesTurnWithoutJumps() {
        var last = leafAngle(-4f)
        for (i in -399..500) { val a = leafAngle(i / 100f); assertTrue(a >= last && a - last < 1.5f); last = a }
    }

    private fun book(id: Int, title: String, position: Int?) = BookEntity(id = id, title = title, author = "Autor", genre = "", year = 2000, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1, posicaoEstanteId = position)
    private val shelf = ShelfEntity(id = 7, name = "Romances", levelCount = 5, columnCount = 3)
    private val position = ShelfPositionEntity(id = 9, shelfId = 7, accessibilityLevel = 2, coordinate = "Coluna 2, Prateleira 4")

    /** Tocar no centro de cada prateleira desenhada devolve aquela prateleira, e fora do móvel, nenhuma. */
    @Test fun tapHitsTheShelfThatWasDrawn() {
        val page = ShelfPage(shelf, shelfContents(shelf, listOf(position), emptyList()))
        val stage = Stage(Size(1000f, 940f))
        val s = Spread(0, 0f)
        for (l in 1..5) for (c in 1..3) {
            val cell = ShelfCell(l, c)
            val center = cellCorners(stage, s, page, cell).let { q -> Offset(q.map { it.x }.average().toFloat(), q.map { it.y }.average().toFloat()) }
            assertEquals(cell, cellAt(stage, s, page, center))
        }
        assertNull(cellAt(stage, s, page, Offset(120f, 300f)))
    }

    @Test fun search_putsPlacedBooksFirst_andSaysWhichHaveNoPlace() {
        val books = listOf(book(1, "Capitães da Areia", null), book(2, "Areia e Vento", 9))
        val found = findOnShelves("areia", listOf(shelf), listOf(position), books)
        assertEquals(listOf(2, 1), found.map { it.first.id })
        assertEquals(ShelfCell(4, 2), found[0].second?.cell)
        assertNull(found[1].second)
        assertTrue(findOnShelves("a", listOf(shelf), listOf(position), books).isEmpty())
    }
}
