package com.example.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.example.data.BookEntity
import com.example.ui.theme.EducAccent
import com.example.ui.theme.EducColors
import com.example.ui.theme.contrastRatio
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

    /** O tom da capa muda o fundo, mas nunca a ponto de apagar o texto: vale para qualquer capa e qualquer tema. */
    @Test fun coverTintKeepsTheTextReadable() {
        val covers = listOf(Color.White, Color.Black, Color.Yellow, Color.Red, Color.Blue, Color(0xFFF5E6C8), Color(0xFF2F5D50), Color(0xFF7F7F7F))
        for (accent in EducAccent.entries) for (dark in listOf(false, true)) for (expressive in listOf(false, true)) for (amoled in listOf(false, true)) {
            val palette = EducColors.palette(accent, dark, expressive, amoled)
            for (cover in covers) {
                val page = coverTint(cover, palette).compositeOver(palette.paper)
                assertTrue("$cover em $palette", contrastRatio(palette.muted, page) >= 4.5 && contrastRatio(palette.ink, page) >= 6.0)
                assertEquals("o fundo continua do tema", dark, page.luminance() < 0.3f)
            }
        }
        assertTrue("uma capa colorida aparece", coverTint(Color(0xFFC85A3C), EducColors.palette(EducAccent.VERDE, dark = false)).alpha >= 0.1f)
    }
}
