package com.example.network

import com.example.data.BookEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IsbnLookupTest {
    private val dom = BookMatch(title = "Dom Casmurro", authors = "Machado de Assis", year = 2016, isbn13 = "9788535914849")
    private fun book(id: Int, isbn: String, copies: Int = 2) =
        BookEntity(id = id, title = "Livro $id", author = "A", isbn = isbn, genre = "", year = 2000, location = "", photoPath = null, totalQuantity = copies, availableQuantity = copies)

    @Test fun isbnFrom_readsWhatScannersDeliver() {
        assertEquals("9788535914849", IsbnLookup.isbnFrom("9788535914849"))
        assertEquals("9788535914849", IsbnLookup.isbnFrom(" 978-85-359-1484-9 "))
        assertEquals("9788535914849", IsbnLookup.isbnFrom("ISBN 978-85-359-1484-9"))
        assertEquals("9788535914849", IsbnLookup.isbnFrom("isbn:8535914846"))
        assertEquals("9780306406157", IsbnLookup.isbnFrom("0-306-40615-2"))
    }

    @Test fun isbnFrom_dropsThePriceAddOnSomeUsbScannersType() {
        assertEquals("9788535914849", IsbnLookup.isbnFrom("978853591484951990"))
        assertEquals("9788535914849", IsbnLookup.isbnFrom("9788535914849 51990"))
        assertEquals("9788535914849", IsbnLookup.isbnFrom("978853591484912"))
    }

    @Test fun isbnFrom_refusesWhatIsNotAnIsbn() {
        assertNull(IsbnLookup.isbnFrom("7891000315507")) // código de produto (EAN de mercado)
        assertNull(IsbnLookup.isbnFrom("9788535914848")) // dígito verificador errado
        assertNull(IsbnLookup.isbnFrom("789100031550751990")) // add-on colado a código que não é livro
        assertNull(IsbnLookup.isbnFrom("2025.0042")) // carteirinha
        assertNull(IsbnLookup.isbnFrom(""))
        assertNull(IsbnLookup.isbnFrom("abc9788535914849"))
    }

    @Test fun decide_fillsWhenABaseKnowsTheIsbn() {
        val r = IsbnLookup.decide("978-85-359-1484-9", SearchOutcome(listOf(dom), reached = 3))
        assertTrue(r is IsbnLookup.Result.Found)
        r as IsbnLookup.Result.Found
        assertEquals("9788535914849", r.isbn)
        assertEquals("Dom Casmurro", r.match.title)
        assertEquals("9788535914849", r.match.isbn13)
    }

    @Test fun decide_keepsTheIsbnWhenNothingIsFoundOrOffline() {
        assertEquals(IsbnLookup.Result.NotFound("9788535914849"), IsbnLookup.decide("9788535914849", SearchOutcome(emptyList(), reached = 4)))
        assertEquals(IsbnLookup.Result.Offline("9788535914849"), IsbnLookup.decide("9788535914849", SearchOutcome(emptyList(), reached = 0)))
        assertEquals(IsbnLookup.Result.Offline("9788535914849"), IsbnLookup.decide("9788535914849", null))
    }

    @Test fun decide_ignoresAMatchForAnotherIsbn() {
        val other = dom.copy(isbn13 = "9780306406157")
        assertEquals(IsbnLookup.Result.NotFound("9788535914849"), IsbnLookup.decide("9788535914849", SearchOutcome(listOf(other), reached = 2)))
    }

    @Test fun decide_saysWhenTheCodeIsNotAnIsbn() {
        assertEquals(IsbnLookup.Result.NotIsbn("7891000315507"), IsbnLookup.decide(" 7891000315507 ", SearchOutcome(listOf(dom), reached = 4)))
    }

    @Test fun lookup_searchesOnlyTheCleanIsbn() = runBlocking {
        val asked = mutableListOf<String>()
        val r = IsbnLookup.lookup("978853591484951990") { asked += it; SearchOutcome(listOf(dom), reached = 1) }
        assertEquals(listOf("9788535914849"), asked)
        assertTrue(r is IsbnLookup.Result.Found)
    }

    @Test fun lookup_doesNotSearchWhenTheCodeIsNotAnIsbn() = runBlocking {
        var called = false
        val r = IsbnLookup.lookup("7891000315507") { called = true; SearchOutcome(emptyList(), 0) }
        assertFalse(called)
        assertTrue(r is IsbnLookup.Result.NotIsbn)
    }

    @Test fun inCollection_findsTheSameIsbnWrittenAnotherWay_butNotTheBookBeingEdited() {
        val books = listOf(book(1, "978-85-359-1484-9"), book(2, ""))
        assertEquals(1, IsbnLookup.inCollection("9788535914849", books)?.id)
        assertNull(IsbnLookup.inCollection("9788535914849", books, editingId = 1))
        assertNull(IsbnLookup.inCollection("9780306406157", books))
    }

    @Test fun message_warnsAboutARepeatedBook() {
        val text = IsbnLookup.message(IsbnLookup.Result.Found("9788535914849", dom), book(1, "9788535914849", copies = 1))
        assertTrue(text.startsWith("Dados preenchidos pelo ISBN 9788535914849"))
        assertTrue(text.contains("“Livro 1”, com 1 exemplar."))
        assertTrue(IsbnLookup.message(IsbnLookup.Result.Offline("9788535914849")).contains("ficou no cadastro"))
    }
}
