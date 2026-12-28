package com.example.ui

import androidx.compose.ui.graphics.Color
import com.example.data.BookEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A lógica da vitrine do tablet: destaques e fileiras só com dados reais do acervo. */
class CatalogShowcaseTest {

    private fun book(
        id: Int,
        title: String,
        genre: String = "Romance",
        available: Int = 1,
        total: Int = 1
    ) = BookEntity(
        id = id,
        title = title,
        author = "Autora $id",
        genre = genre,
        year = 2020,
        location = "A1",
        photoPath = null,
        totalQuantity = total,
        availableQuantity = available
    )

    @Test fun featuredPutsMostLoanedFirstThenAvailable() {
        val books = listOf(
            book(1, "Alfa", available = 0),
            book(2, "Beta"),
            book(3, "Gama")
        )
        val featured = featuredBooks(books, mapOf(1 to 9, 2 to 2))
        assertEquals(listOf(1, 2, 3), featured.map { it.id })
    }

    @Test fun featuredWithoutHistoryPrefersAvailableInTitleOrder() {
        val books = listOf(book(1, "Zulu", available = 0), book(2, "Alfa"), book(3, "Beta"))
        assertEquals(listOf(2, 3, 1), featuredBooks(books, emptyMap()).map { it.id })
    }

    @Test fun rowsOnlyAppearWithRealDataBehindThem() {
        val books = (1..8).map { book(it, "Livro $it", genre = if (it <= 5) "Romance" else "Poesia", available = if (it == 8) 0 else 1) }
        val rows = showcaseRows(books, mapOf(1 to 4, 2 to 3, 3 to 1))
        val titles = rows.map { it.title }
        assertTrue("Em alta na biblioteca" in titles)
        assertTrue("Chegaram por último" in titles)
        assertTrue("Disponíveis agora" in titles)
        assertTrue("Romance" in titles)
        // Poesia tem só 3 livros... 6, 7 e 8: entra. Gênero inventado, não.
        assertTrue("História" !in titles)
        rows.forEach { assertTrue(it.books.isNotEmpty()) }
    }

    @Test fun smallCollectionGetsNoInventedRows() {
        val books = listOf(book(1, "Alfa"), book(2, "Beta"))
        assertTrue(showcaseRows(books, emptyMap()).isEmpty())
        assertTrue(showcaseRows(emptyList(), emptyMap()).isEmpty())
    }

    @Test fun ambientStaysDarkEnoughForWhiteText() {
        listOf(Color.White, Color.Yellow, Color(0xFFF5E6C8), Color(0xFF2F5D50), Color.Red).forEach { color ->
            val ambient = ambientFrom(color)
            val luminance = 0.2126f * ambient.red + 0.7152f * ambient.green + 0.0722f * ambient.blue
            assertTrue("fundo claro demais para $color: $luminance", luminance <= 0.17f)
        }
    }
}
