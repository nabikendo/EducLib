package com.example.data

import com.example.map.shelfOrder
import com.example.network.BookMatch
import com.example.print.authorNotation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookToFindTest {
    private val isbn = "9788535914849"

    @Test fun theSheetWinsOverTheSearch() {
        val match = BookMatch("Título da base", "Outra Pessoa", 2008, 256, "Editora", isbn, subjects = "Poesia")
        val b = BookToFind(isbn, "Dom Casmurro", "", "Romance", null, "B1", 4).toBook(match)!!
        assertEquals(listOf("Dom Casmurro", "Outra Pessoa", "Romance", 2008, 256, "B1", 4, 4), listOf(b.title, b.author, b.genre, b.year, b.pageCount, b.location, b.totalQuantity, b.availableQuantity))
        assertEquals("Poesia", BookToFind(isbn).toBook(match)!!.genre)
    }

    @Test fun nobodyKnowsTheTitle_itWaits_andWithoutTheAuthorItEntersToBeChecked() {
        assertNull(BookToFind(isbn).toBook(null)); assertNull(BookToFind(isbn).toBook(BookMatch(" ", "Alguém")))
        val b = BookToFind(isbn).toBook(BookMatch("Coleção  Eu gosto m@is: Ensino Fundamental 5º ano", "", isbn13 = isbn))!!
        assertEquals(UNKNOWN_AUTHOR, b.author); assertTrue(b.lacksAuthor); assertEquals("Didáticos", b.genre); assertEquals("Coleção Eu gosto m@is: Ensino Fundamental 5º ano", b.title)
        assertEquals("", BookToFind(isbn).toBook(BookMatch("O Cortiço (Aluno)", "Aluísio Azevedo"))!!.genre)
    }

    @Test fun authorsInCapitalsBecomeNames() {
        assertEquals("Ian Mcewan, Maria da Silva", BookToFind.properNames("IAN MCEWAN, MARIA DA  SILVA")); assertEquals("bell hooks", BookToFind.properNames("bell hooks")); assertEquals("J. R. R. Tolkien", BookToFind.properNames("J. R. R. Tolkien"))
    }

    @Test fun aMissingAuthorIsNotAName() {
        assertEquals(shelfOrder("", "Zebra"), shelfOrder(UNKNOWN_AUTHOR, "Zebra")); assertEquals(authorNotation("", "Zebra"), authorNotation(UNKNOWN_AUTHOR, "Zebra"))
        listOf("", UNKNOWN_AUTHOR, "Vários autores", "DESCONHECIDO").forEach { assertFalse(it, isAuthorName(it)) }; assertTrue(isAuthorName("Machado de Assis"))
        val books = listOf("Autor não informado" to "A", "Zélia Gattai" to "B").mapIndexed { i, (a, t) -> BookEntity(id = i + 1, title = t, author = a, genre = "", year = 0, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1) }
        assertEquals("quem não tem autor vai para o fim", listOf("B", "A"), books.sortedWith(compareBy({ it.lacksAuthor }, { it.author.lowercase() })).map { it.title })
    }
}
