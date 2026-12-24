package com.example.notice

import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import com.example.data.LoanEntity
import com.example.data.ReservationEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReservationNoticeTest {
    private val now = 100 * DAY_MS
    private val ana = BorrowerEntity(id = 1, name = "Ana Souza", type = "Aluno", identifier = "123", classRoom = "7º A", phone = "(63) 98888-7777")
    private val bruno = BorrowerEntity(id = 2, name = "Bruno Reis", type = "Aluno", identifier = "456", classRoom = "8º B")
    private val rui = BorrowerEntity(id = 3, name = "Rui Costa", type = "Professor", identifier = "História")
    private val readers = listOf(ana, bruno, rui)

    private fun book(id: Int, title: String, available: Int, total: Int = 3) =
        BookEntity(id = id, title = title, author = "Autoria", genre = "", year = 1900, location = "", photoPath = null, totalQuantity = total, availableQuantity = available)

    private fun reserve(id: Int, reader: BorrowerEntity, bookId: Int = 1, title: String = "Dom Casmurro", status: String = ReservationEntity.STATUS_WAITING) =
        ReservationEntity(id = id, bookId = bookId, bookTitle = title, borrowerName = reader.name, borrowerClass = if (reader.type == "Aluno") "Aluno - ${reader.classRoom}" else "Prof - Sem Turma", requestDate = id.toLong(), status = status, borrowerId = reader.id)

    private fun loan(id: Int, bookId: Int, quantity: Int = 1, reader: BorrowerEntity = rui, due: Long = now + DAY_MS) =
        LoanEntity(id = id, bookId = bookId, bookTitle = "Dom Casmurro", bookAuthor = "Autoria", borrowerName = reader.name, borrowerClass = "Prof - Sem Turma", loanDate = 0, dueDate = due, quantity = quantity, borrowerId = reader.id)

    private fun ready(books: List<BookEntity>, queue: List<ReservationEntity>, loans: List<LoanEntity> = emptyList(), borrowers: List<BorrowerEntity> = readers) =
        readyReservations(books, queue, borrowers, loans, now, 0)

    @Test
    fun theReturnedCopyGoesToTheNextInTheQueue() {
        val queue = listOf(reserve(1, ana), reserve(2, bruno))
        val gone = listOf(book(1, "Dom Casmurro", 0))
        assertTrue(ready(gone, queue).isEmpty())
        assertEquals(listOf(1), reachedReservations(gone, listOf(book(1, "Dom Casmurro", 1)), queue).map { it.id })
        // Ana já tinha o exemplar dela guardado: a segunda devolução chama só o Bruno.
        assertEquals(listOf(2), reachedReservations(listOf(book(1, "Dom Casmurro", 1)), listOf(book(1, "Dom Casmurro", 2)), queue).map { it.id })
        assertEquals(listOf(1, 2), ready(listOf(book(1, "Dom Casmurro", 3)), queue).map { it.id })
    }

    @Test
    fun approvedGoesFirst_rejectedAndOtherBooksStayOut() {
        val queue = listOf(reserve(1, ana), reserve(2, bruno, status = ReservationEntity.STATUS_APPROVED), reserve(3, rui, status = ReservationEntity.STATUS_REJECTED), reserve(4, rui, bookId = 2, title = "Iracema"))
        assertEquals(listOf(2), ready(listOf(book(1, "Dom Casmurro", 1), book(2, "Iracema", 0)), queue).map { it.id })
        assertTrue("livro apagado do acervo não chama ninguém", ready(emptyList(), queue).isEmpty())
    }

    @Test
    fun aBlockedReaderKeepsTheCopy_butTheReasonIsShown() {
        val queue = listOf(reserve(1, ana), reserve(2, bruno))
        val late = loan(9, bookId = 5, reader = ana, due = now - 3 * DAY_MS)
        val first = ready(listOf(book(1, "Dom Casmurro", 1)), queue, listOf(late)).single()
        assertEquals(1, first.id)
        assertTrue(first.blockReason!!.contains("Ana Souza"))
        assertNull(ready(listOf(book(1, "Dom Casmurro", 1)), queue).single().blockReason)
    }

    @Test
    fun theDeskKnowsWhichTitlesToSetAside() {
        val books = listOf(book(1, "Dom Casmurro", 0), book(2, "Iracema", 0))
        val loans = listOf(loan(1, 1, quantity = 2), loan(2, 2), loan(3, 2).copy(returnDate = now))
        val queue = listOf(reserve(1, ana), reserve(2, bruno), reserve(3, bruno, bookId = 2, title = "Iracema"))
        assertEquals("dois exemplares do mesmo livro são um título só", listOf("Dom Casmurro"), titlesToSetAside(listOf(1), loans, books, queue))
        assertEquals(listOf("Dom Casmurro", "Iracema"), titlesToSetAside(listOf(1, 2), loans, books, queue))
        assertTrue("empréstimo já devolvido não conta", titlesToSetAside(listOf(3), loans, books, queue).isEmpty())
        assertTrue(titlesToSetAside(listOf(1), loans, books, emptyList()).isEmpty())
    }

    @Test
    fun aRenamedBookIsAnnouncedByItsCurrentTitle() {
        val queue = listOf(reserve(1, ana, title = "Dom Casmuro"))
        val item = ready(listOf(book(1, "Dom Casmurro", 1)), queue).single()
        assertEquals("Dom Casmurro", item.title)
        assertTrue(reservationNoticeText(item, NoticeRecipient.READER).contains("“Dom Casmurro”"))
        assertEquals(listOf("Dom Casmurro"), titlesToSetAside(listOf(1), listOf(loan(1, 1)), listOf(book(1, "Dom Casmurro", 0)), queue))
    }

    @Test
    fun messageForTheReader() = assertEquals(
        "Olá, Ana! Aqui é da biblioteca da escola. O livro “Dom Casmurro”, que você reservou, já está disponível e guardado para você.\n\n" +
            "Passe na biblioteca para retirar assim que puder. Obrigado!",
        reservationNoticeText(ReadyReservation(reserve(1, ana), ana), NoticeRecipient.READER)
    )

    @Test
    fun messageForTheGuardian_onlyWhenTheReaderIsAStudent() {
        assertEquals(
            "Olá! Aqui é da biblioteca da escola. O livro “Dom Casmurro”, reservado por Ana Souza (turma 7º A), já está disponível e guardado na biblioteca.\n\n" +
                "Você pode ajudar a lembrar de retirar? Obrigado!",
            reservationNoticeText(ReadyReservation(reserve(1, ana), ana), NoticeRecipient.GUARDIAN)
        )
        val teacher = ReadyReservation(reserve(2, rui), rui)
        assertFalse(teacher.isStudent)
        assertTrue(reservationNoticeText(teacher, NoticeRecipient.GUARDIAN).startsWith("Olá, Rui!"))
    }

    @Test
    fun theGuardiansNumberNeverReplacesTheStudents() {
        val student = ReadyReservation(reserve(1, ana), ana)
        assertEquals(ana.phone, student.phone)
        assertTrue(savesPhoneToCadastro(student, NoticeRecipient.READER))
        assertFalse(savesPhoneToCadastro(student, NoticeRecipient.GUARDIAN))
        val old = ReadyReservation(reserve(1, ana).copy(borrowerId = null), null)
        assertEquals("", old.phone)
        assertFalse(savesPhoneToCadastro(old, NoticeRecipient.READER))
    }
}
