package com.example.data

import com.example.desk.DeskItem
import com.example.desk.deskRefusal
import com.example.desk.readerOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Bloqueio por livro atrasado em aberto, com o limite de dias de Ajustes. */
class OverdueBlockRulesTest {
    private val now = 100 * DAY_MS
    private val book = BookEntity(id = 1, title = "Iracema", author = "Alencar", genre = "", year = 1865, location = "", photoPath = null, totalQuantity = 2, availableQuantity = 2)
    private val ana = BorrowerEntity(id = 1, name = "Ana", type = "Aluno", identifier = "1", classRoom = "7º A")
    private val bia = BorrowerEntity(id = 2, name = "Bia", type = "Aluno", identifier = "2", classRoom = "7º A")
    private fun lateBy(days: Long, extraMs: Long = 0, title: String = "Dom Casmurro", returned: Long? = null) = LoanEntity(
        id = 9, bookId = 2, bookTitle = title, bookAuthor = "Machado", borrowerName = "Ana", borrowerClass = "Aluno - 7º A",
        loanDate = 0, dueDate = now - days * DAY_MS - extraMs, returnDate = returned, borrowerId = 1
    )

    @Test
    fun defaultBlocksFromTheFirstDayLikeTheOldDeskRule() {
        assertEquals(0, DEFAULT_OVERDUE_BLOCK_DAYS)
        assertNotNull(loanRefusal(book, 1, ana, listOf(lateBy(0, extraMs = 1)), now))
        assertNull(loanRefusal(book, 1, ana, listOf(lateBy(0)), now)) // vence agora: ainda não atrasou
    }

    @Test
    fun limitCountsDaysPastDue() {
        val loans = listOf(lateBy(3))
        assertNull(loanRefusal(book, 1, ana, loans, now, overdueBlockDays = 3))
        assertNull(loanRefusal(book, 1, ana, loans, now, overdueBlockDays = 5))
        assertNotNull(loanRefusal(book, 1, ana, listOf(lateBy(3, extraMs = 1)), now, overdueBlockDays = 3))
        assertNotNull(loanRefusal(book, 1, ana, loans, now, overdueBlockDays = 2))
    }

    @Test
    fun offLetsLateReadersBorrowButPenaltyStillHolds() {
        assertNull(loanRefusal(book, 1, ana, listOf(lateBy(30)), now, overdueBlockDays = OVERDUE_BLOCK_OFF))
        assertNotNull(loanRefusal(book, 1, ana.copy(blockedUntil = now + DAY_MS), emptyList(), now, overdueBlockDays = OVERDUE_BLOCK_OFF))
    }

    @Test
    fun returnedOrOtherReadersLoansDoNotBlock() {
        assertNull(loanRefusal(book, 1, ana, listOf(lateBy(10, returned = now - DAY_MS)), now))
        assertNull(loanRefusal(book, 1, bia, listOf(lateBy(10)), now))
    }

    @Test
    fun reasonNamesTheBookTheDelayAndTheLimit() {
        assertEquals(
            "Ana está bloqueado(a) por atraso: “Dom Casmurro” está atrasado há 5 dias (o limite em Ajustes é de 3 dias). Registre a devolução antes de um novo empréstimo.",
            overdueBlockReason(ana, listOf(lateBy(5)), now, 3)
        )
        assertEquals(
            "Ana está bloqueado(a) por atraso: “Dom Casmurro” está atrasado há 1 dia. Registre a devolução antes de um novo empréstimo.",
            overdueBlockReason(ana, listOf(lateBy(0, extraMs = 60_000)), now, 0)
        )
        val two = listOf(lateBy(2, title = "Iracema").copy(id = 10), lateBy(8))
        assertTrue(overdueBlockReason(ana, two, now, 0)!!.startsWith("Ana está bloqueado(a) por atraso: “Dom Casmurro” está atrasado há 8 dias, e mais 1 livro também"))
    }

    @Test
    fun deskAndReaderListUseTheSameLimit() {
        val loans = listOf(lateBy(2))
        assertNull(deskRefusal(listOf(DeskItem(1)), ana, listOf(book), loans, now, overdueBlockDays = 7))
        assertNotNull(deskRefusal(listOf(DeskItem(1)), ana, listOf(book), loans, now, overdueBlockDays = 1))
        assertEquals("Com atraso", readerOptions(listOf(ana), loans, now, 7).single().alert)
        assertEquals("Bloqueado", readerOptions(listOf(ana), loans, now, 1).single().alert)
    }

    @Test
    fun readerBlockReasonCoversPenaltyAndOverdue() {
        assertNull(readerBlockReason(ana, emptyList(), now, 0))
        assertTrue(readerBlockReason(ana.copy(blockedUntil = now + DAY_MS), emptyList(), now, 0)!!.startsWith("Ana está bloqueado(a) por atraso até "))
        assertNotNull(readerBlockReason(ana, listOf(lateBy(1)), now, 0))
    }

    @Test
    fun storedValueIsCheckedAndLabelled() {
        assertEquals(DEFAULT_OVERDUE_BLOCK_DAYS, sanitizeOverdueBlockDays(null))
        assertEquals(DEFAULT_OVERDUE_BLOCK_DAYS, sanitizeOverdueBlockDays(-7))
        assertEquals(DEFAULT_OVERDUE_BLOCK_DAYS, sanitizeOverdueBlockDays(MAX_OVERDUE_BLOCK_DAYS + 1))
        assertEquals(OVERDUE_BLOCK_OFF, sanitizeOverdueBlockDays(OVERDUE_BLOCK_OFF))
        assertEquals(15, sanitizeOverdueBlockDays(15))
        assertEquals("Desligado", overdueBlockLabel(OVERDUE_BLOCK_OFF))
        assertEquals("Já no primeiro dia de atraso", overdueBlockLabel(0))
        assertEquals("Depois de 1 dia de atraso", overdueBlockLabel(1))
        assertEquals("Depois de 7 dias de atraso", overdueBlockLabel(7))
    }

    @Test
    fun blockedReaderCannotQueueAndReservationDoesNotBecomeALoan() {
        val loans = listOf(lateBy(4))
        val queued = ReservationEntity(id = 1, bookId = 1, bookTitle = "Iracema", borrowerName = "Ana", borrowerClass = "Aluno - 7º A", requestDate = 1, borrowerId = 1)
        assertEquals(overdueBlockReason(ana, loans, now, 2), reservationRefusal(book, ana, emptyList(), loans, now, 2))
        assertNull(reservationRefusal(book, ana, emptyList(), loans, now, 10))
        assertEquals(overdueBlockReason(ana, loans, now, 2), promotionRefusal(queued, book, ana, now, listOf(queued), loans, 2))
        assertNull(promotionRefusal(queued, book, ana, now, listOf(queued), loans, OVERDUE_BLOCK_OFF))
    }
}
