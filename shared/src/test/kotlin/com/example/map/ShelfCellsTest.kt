package com.example.map

import com.example.data.BookEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfCellsTest {
    private val shelf = ShelfEntity(id = 1, name = "Infantil", levelCount = 5, columnCount = 2)

    private fun book(id: Int, positionId: Int?, loans: Int = 0) = BookEntity(
        id = id, title = "Livro $id", author = "A", genre = "G", year = 2000, location = "",
        photoPath = null, totalQuantity = 1, availableQuantity = 1, useFrequency = loans,
        posicaoEstanteId = positionId
    )

    @Test
    fun cellFromStructuredAndLegacyText() {
        assertEquals(ShelfCell(3, 2), cellOf(ShelfPositionEntity(1, 1, 3, "Coluna 2, Prateleira 3")))
        assertEquals(ShelfCell(4, 1), cellOf(ShelfPositionEntity(2, 1, 3, "Prateleira 4")))
        assertNull(cellOf(ShelfPositionEntity(3, 1, 3, "Canto da janela")))
    }

    @Test
    fun writtenCoordinateReadsBackAsSameCell() {
        val text = formatCellCoordinate(2, 2, shelf.columnCount)
        assertEquals(ShelfCell(2, 2), cellOf(ShelfPositionEntity(9, 1, 3, text)))
    }

    @Test
    fun accessibilityFollowsHeight() {
        // 1,8 m com 5 prateleiras: meios a 0,18 / 0,54 / 0,90 / 1,26 / 1,62 m.
        assertEquals(listOf(1, 1, 2, 3, 2), (1..5).map { accessibilityForLevel(shelf, it) })
    }

    @Test
    fun contentsGroupBooksByCell() {
        val positions = listOf(
            ShelfPositionEntity(10, 1, 3, "Coluna 1, Prateleira 1"),
            ShelfPositionEntity(11, 1, 3, "Prateleira 1"),
            ShelfPositionEntity(12, 1, 3, "Canto da janela"),
            ShelfPositionEntity(13, 2, 3, "Prateleira 1")
        )
        val books = listOf(book(1, 10), book(2, 11), book(3, 12), book(4, 13), book(5, null))
        val contents = shelfContents(shelf, positions, books)
        assertEquals(listOf(1, 2), contents.byCell[ShelfCell(1, 1)]!!.map { it.id })
        assertEquals(1, contents.elsewhere.size)
        assertEquals(3, contents.bookCount)
    }

    @Test
    fun suggestsMovingBusyBooksToEyeLevel() {
        val positions = listOf(ShelfPositionEntity(10, 1, 1, "Coluna 2, Prateleira 1"))
        val books = listOf(book(1, 10, loans = 7), book(2, 10, loans = 1))
        val suggestions = eyeLevelSuggestions(shelf, shelfContents(shelf, positions, books))
        assertEquals(1, suggestions.size)
        assertEquals(1, suggestions[0].book.id)
        assertEquals(ShelfCell(4, 2), suggestions[0].to)
    }

    @Test
    fun noSuggestionsWithoutEnoughLoans() {
        val positions = listOf(ShelfPositionEntity(10, 1, 1, "Prateleira 1"))
        assertTrue(eyeLevelSuggestions(shelf, shelfContents(shelf, positions, listOf(book(1, 10, loans = 2)))).isEmpty())
    }
}
