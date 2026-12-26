package com.example.desktop

import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import com.example.data.RENEWAL_DAYS
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Renovar no computador: só o livro em dia e que ninguém está esperando. */
class LibraryStoreRenewalTest {
    private val dir: Path = Files.createTempDirectory("educlib-renovar")
    private var now = 1_000L * DAY_MS
    private fun store() = LibraryStore(dir.resolve("biblioteca.json")) { now }

    @AfterTest
    fun cleanUp() = dir.toFile().deleteRecursively().let { }

    private fun book(total: Int = 1) = BookEntity(title = "Dom Casmurro", author = "Machado de Assis", genre = "Romance", year = 1899, location = "", photoPath = null, totalQuantity = total, availableQuantity = total)
    private fun reader(name: String, id: String) = BorrowerEntity(name = name, type = "Aluno", identifier = id, classRoom = "7º A")

    @Test
    fun lateLoanIsNotRenewedAndTheReturnStillBlocksTheReader() {
        val s = store()
        val ana = s.saveBorrower(reader("Ana", "1"))
        s.lend(s.saveBook(book()), ana)
        val loan = s.data.value.loans.single()

        now = loan.dueDate // o dia do prazo ainda é do leitor
        s.renewLoan(loan.id)
        val renewed = s.data.value.loans.single()
        assertEquals(loan.dueDate + RENEWAL_DAYS * DAY_MS, renewed.dueDate)

        now = renewed.dueDate + 3 * DAY_MS
        assertEquals("Não dá para renovar um livro atrasado. Registre a devolução.", assertFailsWith<StoreException> { s.renewLoan(loan.id) }.message)
        assertEquals(renewed, s.data.value.loans.single())

        // Antes, renovar aqui apagava os três dias de atraso, e a devolução não bloqueava ninguém.
        s.returnLoan(loan.id)
        assertEquals(now + 3 * DAY_MS, s.data.value.borrowers.single().blockedUntil)
    }

    @Test
    fun bookSomeoneWaitsForIsNotRenewedUntilThereIsACopyForThem() {
        val s = store()
        val bookId = s.saveBook(book(total = 2))
        val ana = s.saveBorrower(reader("Ana", "1"))
        val bruno = s.saveBorrower(reader("Bruno", "2"))
        val carla = s.saveBorrower(reader("Carla", "3"))
        s.lend(bookId, ana)
        s.lend(bookId, bruno)
        s.reserve(bookId, carla)
        val loan = s.data.value.loans.single { it.borrowerId == ana }

        assertEquals("Não dá para renovar: Carla está na fila deste livro. Veja em Reservas.", assertFailsWith<StoreException> { s.renewLoan(loan.id) }.message)
        assertEquals(loan, s.data.value.loans.single { it.id == loan.id })

        // O exemplar que o Bruno devolveu fica para a Carla, e a Ana já pode renovar.
        s.returnLoan(s.data.value.loans.single { it.borrowerId == bruno }.id)
        s.renewLoan(loan.id)
        assertEquals(loan.dueDate + RENEWAL_DAYS * DAY_MS, s.data.value.loans.single { it.id == loan.id }.dueDate)
    }

    @Test
    fun cancellingTheReservationAllowsTheRenewal() {
        val s = store()
        val bookId = s.saveBook(book())
        val ana = s.saveBorrower(reader("Ana", "1"))
        s.lend(bookId, ana)
        val reservation = s.reserve(bookId, s.saveBorrower(reader("Bruno", "2")))
        val loan = s.data.value.loans.single()
        assertFailsWith<StoreException> { s.renewLoan(loan.id) }

        s.cancelReservation(reservation)
        s.renewLoan(loan.id)
        assertEquals(loan.dueDate + RENEWAL_DAYS * DAY_MS, s.data.value.loans.single().dueDate)
    }
}
