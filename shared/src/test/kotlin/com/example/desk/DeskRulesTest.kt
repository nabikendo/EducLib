package com.example.desk

import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LoanEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeskRulesTest {
    private val day = 86_400_000L
    private val now = 100 * day
    private fun book(id: Int, title: String, copies: Int = 1, isbn: String = "") = BookEntity(id = id, title = title, author = "Autor", genre = "", year = 2000, location = "", photoPath = null, totalQuantity = copies, availableQuantity = copies, isbn = isbn)
    private val ana = BorrowerEntity(1, "Ana Conceição", "Aluno", "2024001", classRoom = "8º A")
    private val rui = BorrowerEntity(2, "Rui Costa", "Professor", "Matemática")
    private val areia = book(1, "Capitães da Areia", isbn = "978-85-359-1406-1")
    private val memorias = book(2, "Memórias Póstumas de Brás Cubas")
    private val esgotado = book(3, "Iracema", copies = 0)
    private val books = listOf(areia, memorias, esgotado)
    private fun loan(id: Int, book: BookEntity, who: BorrowerEntity, due: Long) = LoanEntity(id = id, bookId = book.id, bookTitle = book.title, bookAuthor = "", borrowerName = who.name, borrowerClass = "", loanDate = 0, dueDate = due, borrowerId = who.id)

    @Test fun oneBadBookRefusesTheWholeDesk() {
        assertNull(deskRefusal(listOf(DeskItem(1), DeskItem(2)), ana, books, emptyList(), now))
        assertTrue(deskRefusal(listOf(DeskItem(1), DeskItem(3)), ana, books, emptyList(), now)!!.contains("Iracema"))
        assertNotNull(deskRefusal(listOf(DeskItem(1), DeskItem(1)), ana, books, emptyList(), now))
        assertNotNull(deskRefusal(emptyList(), ana, books, emptyList(), now))
        assertNotNull(deskRefusal(listOf(DeskItem(1)), null, books, emptyList(), now))
        assertNotNull(deskRefusal(listOf(DeskItem(2)), ana, books, listOf(loan(9, areia, ana, now - day)), now))
        assertNotNull(deskRefusal(listOf(DeskItem(1)), ana.copy(blockedUntil = now + day), books, emptyList(), now))
    }

    @Test fun scannerTellsCardsFromBooks() {
        val people = listOf(ana, rui)
        assertEquals(Scanned.Reader(ana), readCode("2024001", people, books))
        assertEquals(Scanned.Reader(rui), readCode("Rui Costa", people, books))
        assertEquals(Scanned.Title(areia), readCode("9788535914061", people, books))
        assertEquals(Scanned.Title(areia), readCode("978853591406151990", people, books)) // leitor USB com o add-on de preço
        assertEquals(Scanned.Title(memorias), readCode("Memorias Postumas de", people, books))
        assertEquals(Scanned.Unknown, readCode("nada", people, books))
        assertTrue(readCode("2024001", listOf(ana, ana.copy(id = 5, name = "Outra")), books) is Scanned.Ambiguous)
    }

    @Test fun lendState_collectsScans_andRefusesRepeatsAndMissingCopies() {
        val s = LendState()
        assertTrue(s.scan("2024001", listOf(ana), books, emptyList(), now))
        assertTrue(s.scan("9788535914061", listOf(ana), books, emptyList(), now))
        s.scan("9788535914061", listOf(ana), books, emptyList(), now)
        assertEquals(listOf(DeskItem(1)), s.items)
        assertTrue(s.note!!.contains("já está"))
        assertTrue(s.canLend(listOf(ana), books, emptyList()))
        s.scan("Iracema", listOf(ana), books, emptyList(), now)
        assertEquals(1, s.items.size)
        assertFalse(s.scan("xyz", listOf(ana), books, emptyList(), now))
    }

    @Test fun returnState_neverGuessesWhoseCopyItIs() {
        val loans = listOf(loan(1, areia, ana, now + day), loan(2, areia, rui, now + day), loan(3, memorias, rui, now - day))
        val s = ReturnState()
        s.scan("9788535914061", listOf(ana, rui), books, loans, now)
        assertTrue(s.chosen.isEmpty() && s.note!!.contains("Escolha o leitor"))
        s.scan("Rui Costa", listOf(ana, rui), books, loans, now)
        s.scan("9788535914061", listOf(ana, rui), books, loans, now)
        assertEquals(listOf(2), s.chosen.map { it.id })
        s.scan("2024001", listOf(ana, rui), books, loans, now)
        assertTrue("trocar de leitor tira os livros do outro", s.chosen.isEmpty())
        assertEquals("Atrasado", loanOptions(loans, now).first().alert)
    }

    @Test fun search_ignoresAccents_ranksStarts_andMarksTheMatch() {
        val options = listOf(TokenOption(1, "Mariana Conceição"), TokenOption(2, "Conceição Lima"), TokenOption(3, "Ana", keywords = "2024001"))
        assertEquals(listOf(2, 1), filterOptions("concei", options).map { it.id })
        assertEquals(listOf(3), filterOptions("2024", options).map { it.id })
        assertEquals("Conceição", "Mariana Conceição".substring(matchRange("conceicao", "Mariana Conceição")!!))
        assertNull(matchRange("zzz", "Ana"))
    }
}
