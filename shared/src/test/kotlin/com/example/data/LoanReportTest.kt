package com.example.data

import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoanReportTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val now = 100L * DAY_MS

    private fun loan(
        id: Int,
        title: String = "Livro $id",
        borrower: String = "Ana",
        dueDate: Long,
        returnDate: Long? = null,
        quantity: Int = 1,
    ) = LoanEntity(
        id = id, bookId = id, bookTitle = title, bookAuthor = "Autor", borrowerName = borrower,
        borrowerClass = "Aluno - 5º A", loanDate = dueDate - 7 * DAY_MS, dueDate = dueDate,
        returnDate = returnDate, quantity = quantity,
    )

    private fun lines(csv: String) = csv.removePrefix("\uFEFF").split("\r\n").filter { it.isNotEmpty() }

    @Test
    fun onlyOpenLoansPastDueAppearOrderedByDueDate() {
        val loans = listOf(
            loan(1, dueDate = now - 2 * DAY_MS),
            loan(2, dueDate = now + DAY_MS),                       // ainda no prazo
            loan(3, dueDate = now - 5 * DAY_MS, returnDate = now - DAY_MS), // já devolvido
            loan(4, dueDate = now - 9 * DAY_MS),
        )

        val rows = lines(LoanReport.overdueLoansCsv(loans, now, utc))

        assertEquals(LoanReport.HEADER, rows[0])
        assertEquals(3, rows.size)
        assertTrue(rows[1].startsWith("Livro 4;"))
        assertTrue(rows[2].startsWith("Livro 1;"))
    }

    @Test
    fun overdueDaysAreWholeDaysAndDatesUseGivenTimeZone() {
        val due = 50L * DAY_MS
        val rows = lines(LoanReport.overdueLoansCsv(listOf(loan(1, dueDate = due)), due + 3 * DAY_MS + 5_000, utc))

        val cells = rows[1].split(";")
        assertEquals("Livro 1", cells[0])
        assertEquals("1", cells[4])
        assertEquals("20/02/1970", cells[6]) // dia 50 desde o epoch, em UTC
        assertEquals("3", cells[7])
    }

    @Test
    fun cellsWithSeparatorsQuotesAndFormulasAreEscaped() {
        assertEquals("\"Dom; Casmurro\"", LoanReport.csvCell("Dom; Casmurro"))
        assertEquals("\"diz \"\"oi\"\"\"", LoanReport.csvCell("diz \"oi\""))
        assertEquals("'=1+1", LoanReport.csvCell("=1+1"))
        assertEquals("'+55 11", LoanReport.csvCell("+55 11"))
        assertEquals("Ana Maria", LoanReport.csvCell("Ana Maria"))
    }

    @Test
    fun outputStartsWithUtf8BomAndHasNoOverdueRowsWhenNothingIsLate() {
        val csv = LoanReport.overdueLoansCsv(listOf(loan(1, dueDate = now + DAY_MS)), now, utc)

        assertTrue(csv.startsWith("\uFEFF"))
        assertEquals(listOf(LoanReport.HEADER), lines(csv))
        assertFalse(csv.contains("Livro 1"))
    }
}
