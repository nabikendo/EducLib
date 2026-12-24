package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BorrowerLinksTest {
    private val ana8 = BorrowerEntity(1, "Ana Souza", "Aluno", "101", classRoom = "8º A")
    private val ana6 = BorrowerEntity(2, "Ana Souza", "Aluno", "202", classRoom = "6º B")
    private val rui = BorrowerEntity(3, "Rui", "Professor", "História")
    private val all = listOf(ana8, ana6, rui)
    private val book = BookEntity(id = 1, title = "L", author = "A", genre = "", year = 2000, location = "", photoPath = null, totalQuantity = 5, availableQuantity = 5)
    private fun loan(name: String, cls: String, id: Int? = null, due: Long = 0) = LoanEntity(id = 1, bookId = 1, bookTitle = "L", bookAuthor = "A", borrowerName = name, borrowerClass = cls, loanDate = 0, dueDate = due, borrowerId = id)

    @Test fun oneAnasDelayNeverStopsTheOther() {
        val late = listOf(loan("Ana Souza", "Aluno - 8º A", id = 1, due = 10))
        assertNotNull(loanRefusal(book, 1, ana8, late, now = 2 * DAY_MS))
        assertNull(loanRefusal(book, 1, ana6, late, now = 2 * DAY_MS))
    }

    @Test fun oldRecords_areLinkedOnlyWhenThereIsNoDoubt() {
        val linked = linkLoans(listOf(loan("rui ", "Prof - qualquer"), loan("Ana Souza", "Aluno - 6º B"), loan("Ana Souza", "Aluno - 7º C"), loan("Ana Souza", "x", id = 9)), all)
        assertEquals(listOf(3, 2, null, 9), linked.map { it.borrowerId })
        assertFalse(linked[2].isOf(ana8) || linked[2].isOf(ana6))
    }

    @Test fun sameNameIsAllowed_whenSomethingTellsThemApart() {
        assertNull(duplicateRefusal(ana6.copy(id = 0, identifier = "303"), all))
        assertNotNull(duplicateRefusal(ana8.copy(id = 0, name = "ANA SOUZA "), all))
        assertNull(duplicateRefusal(ana8, all))
        assertNotNull(borrowerDeletionRefusal(ana8, listOf(loan("Ana Souza", "", id = 1))))
        assertTrue(borrowerDeletionRefusal(ana6, listOf(loan("Ana Souza", "", id = 1))) == null)
    }
}
