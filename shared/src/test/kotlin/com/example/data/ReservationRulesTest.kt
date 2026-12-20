package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReservationRulesTest {
    private fun reservation(id: Int, bookId: Int, requestDate: Long, status: String = ReservationEntity.STATUS_WAITING) =
        ReservationEntity(id = id, bookId = bookId, bookTitle = "Livro $bookId", borrowerName = "Leitor $id",
            borrowerClass = "Aluno - 5º A", requestDate = requestDate, status = status)

    private fun book(available: Int) = BookEntity(
        id = 1, title = "Dom Casmurro", author = "Machado", genre = "Romance", year = 1899,
        location = "", photoPath = null, totalQuantity = 2, availableQuantity = available, posicaoEstanteId = null
    )

    @Test
    fun queueIsOnlyWaitingReservationsOfTheBookInArrivalOrder() {
        val all = listOf(
            reservation(id = 3, bookId = 1, requestDate = 300),
            reservation(id = 1, bookId = 1, requestDate = 100),
            reservation(id = 2, bookId = 1, requestDate = 100),
            reservation(id = 4, bookId = 1, requestDate = 50, status = ReservationEntity.STATUS_REJECTED),
            reservation(id = 5, bookId = 2, requestDate = 10)
        )

        assertEquals(listOf(1, 2, 3), waitingQueue(all, bookId = 1).map { it.id })
    }

    @Test
    fun onlyWaitingCanBeApprovedOrRejected() {
        assertTrue(canChangeStatus(ReservationEntity.STATUS_WAITING, ReservationEntity.STATUS_APPROVED))
        assertTrue(canChangeStatus(ReservationEntity.STATUS_WAITING, ReservationEntity.STATUS_REJECTED))
        assertFalse(canChangeStatus(ReservationEntity.STATUS_REJECTED, ReservationEntity.STATUS_APPROVED))
        assertFalse(canChangeStatus(ReservationEntity.STATUS_APPROVED, ReservationEntity.STATUS_REJECTED))
    }

    @Test
    fun promotionNeedsCopyAndUnblockedReader() {
        val now = 1_000L
        val waiting = reservation(id = 1, bookId = 1, requestDate = 1)
        val reader = BorrowerEntity(name = "Leitor 1", type = "Aluno", identifier = "1")

        assertNull(promotionRefusal(waiting, book(available = 1), reader, now))
        assertEquals("Não há exemplar disponível de “Dom Casmurro”.", promotionRefusal(waiting, book(available = 0), reader, now))
        assertEquals(
            "Leitor bloqueado por atraso.",
            promotionRefusal(waiting, book(available = 1), reader.copy(blockedUntil = 5_000), now)
        )
        assertEquals(
            "A reserva foi rejeitada.",
            promotionRefusal(waiting.copy(status = ReservationEntity.STATUS_REJECTED), book(available = 1), reader, now)
        )
    }
}
