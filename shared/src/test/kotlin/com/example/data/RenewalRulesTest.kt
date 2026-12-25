package com.example.data

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Quando um empréstimo pode ganhar mais uma semana. A mesma regra vale no Android e no computador. */
class RenewalRulesTest {
    private val ana = BorrowerEntity(id = 1, name = "Ana", type = "Aluno", identifier = "1", classRoom = "7º A")

    private fun at(day: Int, hour: Int, minute: Int = 0) =
        Calendar.getInstance().apply { clear(); set(2026, Calendar.OCTOBER, day, hour, minute) }.timeInMillis

    private fun book(free: Int) = BookEntity(id = 1, title = "Dom Casmurro", author = "Machado", genre = "", year = 1899, location = "", photoPath = null, totalQuantity = 5, availableQuantity = free)

    /** Emprestado à Ana às 8h do dia 1 por 7 dias: vence no dia 8. */
    private fun loan(returned: Long? = null) = LoanEntity(
        id = 5, bookId = 1, bookTitle = "Dom Casmurro", bookAuthor = "Machado", borrowerName = "Ana", borrowerClass = "Aluno - 7º A",
        loanDate = at(1, 8), dueDate = at(8, 8), returnDate = returned, borrowerId = 1
    )

    private fun reservation(id: Int, name: String, status: String = ReservationEntity.STATUS_WAITING, bookId: Int = 1, borrowerId: Int = 10 + id) =
        ReservationEntity(id = id, bookId = bookId, bookTitle = "Dom Casmurro", borrowerName = name, borrowerClass = "Aluno - 7º A", requestDate = id * 100L, status = status, borrowerId = borrowerId)

    private fun refusal(now: Long = at(5, 10), free: Int = 0, queue: List<ReservationEntity> = emptyList(), loan: LoanEntity = loan()) =
        renewalRefusal(loan, book(free), ana, queue, now)

    @Test
    fun onTimeLoanIsRenewedUntilTheEndOfTheDueDay() {
        assertNull(refusal(now = at(5, 10)))
        assertNull(refusal(now = at(8, 23, 59)))
    }

    @Test
    fun lateLoanIsNeverRenewed() {
        for (now in listOf(at(9, 0), at(11, 10), at(15, 8), at(30, 8)))
            assertEquals("Não dá para renovar um livro atrasado. Registre a devolução.", refusal(now = now))
        // O atraso vem primeiro, mesmo com gente na fila.
        assertEquals("Não dá para renovar um livro atrasado. Registre a devolução.", refusal(now = at(9, 0), queue = listOf(reservation(1, "Bruno"))))
    }

    @Test
    fun returnedLoanIsNotRenewed() {
        assertEquals("Empréstimos devolvidos não podem ser renovados.", refusal(loan = loan(returned = at(4, 9))))
    }

    @Test
    fun whoeverIsWaitingWithoutACopyStopsTheRenewal() {
        val bruno = reservation(1, "Bruno")
        val carla = reservation(2, "Carla")
        val davi = reservation(3, "Davi")
        assertEquals("Não dá para renovar: Bruno está na fila deste livro. Veja em Reservas.", refusal(queue = listOf(bruno)))
        assertEquals("Não dá para renovar: Bruno e mais 1 leitor estão na fila deste livro. Veja em Reservas.", refusal(queue = listOf(carla, bruno)))
        assertEquals("Não dá para renovar: Bruno e mais 2 leitores estão na fila deste livro. Veja em Reservas.", refusal(queue = listOf(davi, carla, bruno)))
        // A reserva aprovada passa à frente e também espera.
        assertEquals(
            "Não dá para renovar: Carla e mais 1 leitor estão na fila deste livro. Veja em Reservas.",
            refusal(queue = listOf(bruno, carla.copy(status = ReservationEntity.STATUS_APPROVED)))
        )
    }

    @Test
    fun copiesOnTheShelfServeTheQueueFirst() {
        val queue = listOf(reservation(1, "Bruno"), reservation(2, "Carla"))
        assertNull(refusal(free = 2, queue = queue))
        assertNull(refusal(free = 3, queue = queue))
        // Um exemplar livre atende o Bruno; quem ainda espera é a Carla.
        assertEquals("Não dá para renovar: Carla está na fila deste livro. Veja em Reservas.", refusal(free = 1, queue = queue))
    }

    @Test
    fun rejectedOtherBooksAndTheReadersOwnReservationDoNotCount() {
        assertNull(refusal(queue = listOf(reservation(1, "Bruno", status = ReservationEntity.STATUS_REJECTED))))
        assertNull(refusal(queue = listOf(reservation(1, "Bruno", bookId = 2))))
        val own = reservation(1, "Ana", borrowerId = 1)
        assertNull(refusal(queue = listOf(own)))
        assertEquals("Não dá para renovar: Bruno está na fila deste livro. Veja em Reservas.", refusal(queue = listOf(own, reservation(2, "Bruno"))))
    }

    @Test
    fun withoutTheBookOnlyTheDueDateIsChecked() {
        // Na tela, os livros podem chegar do banco depois dos empréstimos: não acusar fila sem saber dos exemplares.
        assertNull(renewalRefusal(loan(), null, null, listOf(reservation(1, "Bruno")), at(5, 10)))
        assertNotNull(renewalRefusal(loan(), null, null, emptyList(), at(9, 0)))
    }
}
