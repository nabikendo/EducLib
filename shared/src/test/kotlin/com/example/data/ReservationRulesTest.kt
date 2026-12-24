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

    @Test
    fun approvedComeFirstAndRejectedLeaveTheQueue() {
        val all = listOf(
            reservation(id = 1, bookId = 1, requestDate = 100),
            reservation(id = 2, bookId = 1, requestDate = 200, status = ReservationEntity.STATUS_APPROVED),
            reservation(id = 3, bookId = 1, requestDate = 50, status = ReservationEntity.STATUS_REJECTED),
            reservation(id = 4, bookId = 1, requestDate = 300)
        )

        assertEquals(listOf(2, 1, 4), bookQueue(all, bookId = 1).map { it.id })
        assertEquals(2, queuePosition(all[0], all))
        assertNull(queuePosition(all[2], all))
    }

    @Test
    fun promotionRespectsTheQueue() {
        val now = 1_000L
        val first = reservation(id = 1, bookId = 1, requestDate = 100)
        val second = reservation(id = 2, bookId = 1, requestDate = 200)
        val all = listOf(first, second)

        assertNull(promotionRefusal(first, book(available = 1), null, now, all))
        assertEquals(
            "Há 1 reserva antes desta na fila. Empreste primeiro para quem está na frente, ou aprove esta reserva para passá-la à frente.",
            promotionRefusal(second, book(available = 1), null, now, all)
        )
        // Dois exemplares atendem as duas primeiras da fila.
        assertNull(promotionRefusal(second, book(available = 2), null, now, all))
        // Aprovar passa à frente.
        val approved = second.copy(status = ReservationEntity.STATUS_APPROVED)
        assertNull(promotionRefusal(approved, book(available = 1), null, now, listOf(first, approved)))
        // Rejeitada não ocupa lugar na fila.
        val rejected = first.copy(status = ReservationEntity.STATUS_REJECTED)
        assertNull(promotionRefusal(second, book(available = 1), null, now, listOf(rejected, second)))
    }

    @Test
    fun sameReaderCannotQueueTwiceNorReserveBookInHands() {
        val now = 1_000L
        val ana = BorrowerEntity(id = 7, name = "Ana", type = "Aluno", identifier = "7")
        val mine = reservation(id = 1, bookId = 1, requestDate = 1).copy(borrowerName = "Ana", borrowerId = 7)

        assertNull(reservationRefusal(book(available = 0), ana, emptyList(), emptyList(), now))
        assertEquals("Ana já está na fila de “Dom Casmurro”.", reservationRefusal(book(available = 0), ana, listOf(mine), emptyList(), now))
        assertNull(reservationRefusal(book(available = 0), ana, listOf(mine.copy(status = ReservationEntity.STATUS_REJECTED)), emptyList(), now))
        val loan = LoanEntity(bookId = 1, bookTitle = "Dom Casmurro", bookAuthor = "Machado", borrowerName = "Ana", borrowerClass = "Aluno", loanDate = 0, dueDate = 5_000, borrowerId = 7)
        assertEquals("Ana já está com “Dom Casmurro”.", reservationRefusal(book(available = 0), ana, emptyList(), listOf(loan), now))
        assertEquals("Este leitor está bloqueado por atraso.", reservationRefusal(book(available = 0), ana.copy(blockedUntil = 5_000), emptyList(), emptyList(), now))
        assertEquals("Leitor não encontrado.", reservationRefusal(book(available = 0), null, emptyList(), emptyList(), now))
    }

    @Test
    fun counterKeepsReservedCopiesForTheQueue() {
        val ana = BorrowerEntity(id = 7, name = "Ana", type = "Aluno", identifier = "7")
        val bia = BorrowerEntity(id = 8, name = "Bia", type = "Aluno", identifier = "8")
        val first = reservation(id = 1, bookId = 1, requestDate = 1).copy(borrowerName = "Carla", borrowerId = 9)
        val anas = reservation(id = 2, bookId = 1, requestDate = 2).copy(borrowerName = "Ana", borrowerId = 7)

        assertNull(queueLendRefusal(book(available = 1), 1, bia, emptyList()))
        assertEquals(
            "“Dom Casmurro” está reservado para Carla e mais 1 leitor na fila. Empreste pela reserva, em Reservas, ou ponha Bia na fila.",
            queueLendRefusal(book(available = 2), 1, bia, listOf(first, anas))
        )
        assertEquals(
            "Há 1 reserva antes de Ana na fila de “Dom Casmurro”. Empreste primeiro para quem está na frente, ou aprove a reserva de Ana em Reservas.",
            queueLendRefusal(book(available = 1), 1, ana, listOf(first, anas))
        )
        // Sobra exemplar depois de atender quem está na frente.
        assertNull(queueLendRefusal(book(available = 2), 1, ana, listOf(first, anas)))
        // Reserva rejeitada não guarda exemplar.
        assertNull(queueLendRefusal(book(available = 1), 1, bia, listOf(first.copy(status = ReservationEntity.STATUS_REJECTED))))
    }
}
