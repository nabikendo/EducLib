package com.example.data

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoanRulesTest {
    private val book = BookEntity(id = 1, title = "Livro", author = "Autoria", genre = "", year = 2020, location = "", photoPath = null, totalQuantity = 3, availableQuantity = 3)
    private val student = BorrowerEntity(id = 1, name = "Ana", type = "Aluno", identifier = "123", classRoom = "7º A")
    private val teacher = BorrowerEntity(id = 2, name = "Bia", type = "Professor", identifier = "História")
    private fun loan(qty: Int = 2, due: Long = 10 * DAY_MS, returned: Long? = null) =
        LoanEntity(id = 5, bookId = 1, bookTitle = "Livro", bookAuthor = "Autoria", borrowerName = "Ana", borrowerClass = "Aluno - 7º A", loanDate = 0, dueDate = due, returnDate = returned, quantity = qty)

    @Test
    fun loanClassAndDueDateMatchTheAndroidApp() {
        assertEquals("Aluno - 7º A", student.loanClassLabel())
        assertEquals("Prof - Sem Turma", teacher.loanClassLabel())
        assertEquals(7 * DAY_MS, loanDueDate(student.loanClassLabel(), 0, 7, 15))
        assertEquals(15 * DAY_MS, loanDueDate(teacher.loanClassLabel(), 0, 7, 15))
    }

    @Test
    fun refusesUnavailableBlockedOrOverdueBorrowers() {
        assertNull(loanRefusal(book, 2, student, emptyList(), now = 0))
        assertNotNull(loanRefusal(book, 4, student, emptyList(), now = 0))
        assertNotNull(loanRefusal(book, 0, student, emptyList(), now = 0))
        assertNotNull(loanRefusal(book, 1, student.copy(blockedUntil = 100), emptyList(), now = 50))
        assertNotNull(loanRefusal(book, 1, student, listOf(loan(due = 10)), now = 2 * DAY_MS))
        assertNull(loanRefusal(book, 1, student, listOf(loan(due = 10, returned = 20)), now = 2 * DAY_MS))
    }

    @Test
    fun partialReturnKeepsRemainderActiveAndRecordsHistory() {
        val partial = loan(qty = 3).applyReturn(requestedQuantity = 1, returnDate = 99)!!
        assertEquals(2, partial.updatedLoan.quantity)
        assertNull(partial.updatedLoan.returnDate)
        assertEquals(1, partial.returnedRecord!!.quantity)
        assertEquals(99L, partial.returnedRecord!!.returnDate)
        assertEquals(0, partial.returnedRecord!!.id)

        val full = loan(qty = 3).applyReturn(requestedQuantity = -1, returnDate = 99)!!
        assertEquals(3, full.returnedQuantity)
        assertNull(full.returnedRecord)
        assertNull(loan(returned = 5).applyReturn(1, 99))
        assertEquals(3, book.copy(availableQuantity = 2).afterReturn(5).availableQuantity)
    }

    /** Um horário de outubro de 2026 no fuso [zone]. */
    private fun at(day: Int, hour: Int, minute: Int = 0, zone: TimeZone = TimeZone.getDefault()) =
        Calendar.getInstance(zone).apply { clear(); set(2026, Calendar.OCTOBER, day, hour, minute) }.timeInMillis

    @Test
    fun theDueDayBelongsToTheReader() {
        // Emprestado às 8h do dia 1 por 7 dias: "devolver até 08/10" vale até a noite do dia 8.
        val l = loan(due = loanDueDate("Aluno - 7º A", at(1, 8), 7, 15))
        for (now in listOf(at(8, 7), at(8, 10), at(8, 23, 59))) {
            assertEquals(0, l.daysLate(now))
            assertFalse(l.isOverdue(now))
            assertNull(loanRefusal(book, 1, student, listOf(l), now))
            assertNull(penaltyBlockedUntil(l, returnDate = now, currentBlockedUntil = null, now = now))
        }
        assertEquals(1, l.daysLate(at(9, 0)))
        assertEquals(1, l.daysLate(at(9, 20)))
        assertEquals(2, l.daysLate(at(10, 0)))
        assertNotNull(loanRefusal(book, 1, student, listOf(l), at(9, 0)))
        assertEquals(at(9, 20) + DAY_MS, penaltyBlockedUntil(l, returnDate = at(9, 20), currentBlockedUntil = null, now = at(9, 20)))
    }

    @Test
    fun everyScreenCountsTheSameDaysLate() {
        val due = at(8, 8)
        val l = loan(due = due).copy(borrowerId = 1)
        for (now in listOf(at(9, 7), at(9, 20), at(10, 7), at(10, 20), at(20, 8))) {
            val days = l.daysLate(now)
            assertEquals(days.toInt(), com.example.notice.overdueGroups(listOf(l), listOf(student), now).single().daysLate(now))
            assertEquals(days.toString(), LoanReport.overdueLoansCsv(listOf(l), now).trim().lines().last().substringAfterLast(';'))
            assertTrue(overdueBlockReason(student, listOf(l), now, 0)!!.contains(if (days == 1L) "há 1 dia." else "há $days dias."))
            assertEquals(now + days * DAY_MS, penaltyBlockedUntil(l, returnDate = now, currentBlockedUntil = null, now = now))
        }
    }

    @Test
    fun daysAreCountedInTheLocalCalendar() {
        val palmas = TimeZone.getTimeZone("America/Araguaina") // UTC−3: às 22h daqui já é outro dia em UTC
        val due = at(8, 22, zone = palmas)
        assertEquals(0, daysPastDue(due, at(8, 23, 30, palmas), palmas))
        assertEquals(1, daysPastDue(due, at(9, 0, 5, palmas), palmas))
        assertEquals(1, daysPastDue(due, at(9, 23, 30, palmas), palmas))
        // Com horário de verão, um dia de 23 horas ainda é um dia.
        val lisbon = TimeZone.getTimeZone("Europe/Lisbon")
        assertEquals(1, daysPastDue(at(24, 23, 30, lisbon), at(25, 0, 30, lisbon), lisbon))
        assertEquals(2, daysPastDue(at(24, 1, 0, lisbon), at(26, 0, 30, lisbon), lisbon))
        assertEquals(0, daysPastDue(due, at(1, 8, zone = palmas), palmas))
    }

    @Test
    fun lateReturnBlocksOneDayPerDayLate() {
        val l = loan(due = 10 * DAY_MS)
        assertNull(penaltyBlockedUntil(l, returnDate = 10 * DAY_MS, currentBlockedUntil = null, now = 0))
        assertEquals(13 * DAY_MS + 3 * DAY_MS, penaltyBlockedUntil(l, returnDate = 13 * DAY_MS, currentBlockedUntil = null, now = 13 * DAY_MS))
    }

    @Test
    fun bookWithActiveLoanCannotBeDeleted() {
        assertNotNull(bookDeletionRefusal(book, listOf(loan())))
        assertNull(bookDeletionRefusal(book, listOf(loan(returned = 3))))
    }

    @Test
    fun backupAcceptsReturnedHistoryAndOrphanReservationsButNotActiveOrphanLoans() {
        fun payload(loans: List<LoanEntity>, reservations: List<ReservationEntity> = emptyList()) = BackupPayload(
            formatVersion = BackupFormat.CURRENT_FORMAT_VERSION, books = emptyList(), loans = loans, borrowers = emptyList(),
            reservations = reservations, shelves = emptyList(), shelfPositions = emptyList(), weeklySuggestions = emptyList()
        )
        assertNull(BackupFormat.validate(payload(listOf(loan(returned = 3)))))
        assertNull(BackupFormat.validate(payload(emptyList(), listOf(ReservationEntity(id = 1, bookId = 9, bookTitle = "X", borrowerName = "Ana", borrowerClass = "7º A")))))
        assertTrue(BackupFormat.validate(payload(listOf(loan())))!!.contains("não corresponde"))
    }

    @Test
    fun teacherTermIsNotARenewal() {
        fun loan(cls: String, days: Long) = LoanEntity(bookId = 1, bookTitle = "", bookAuthor = "", borrowerName = "", borrowerClass = cls, loanDate = 0, dueDate = days * DAY_MS)
        assertEquals(0, loan("Prof - Sem Turma", 15).renewals(7, 15))
        assertEquals(2, loan("Prof - Sem Turma", 29).renewals(7, 15))
        assertEquals(1, loan("Aluno - 8º A", 14).renewals(7, 15))
        assertEquals(0, loan("Aluno - 8º A", 10).renewals(7, 15))
    }
}
