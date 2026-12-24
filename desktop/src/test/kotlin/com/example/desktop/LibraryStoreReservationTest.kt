package com.example.desktop

import com.example.data.BackupFormat
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import com.example.data.ReservationEntity
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Fila de reservas no computador: mesmas regras do app Android, gravadas no backup v2. */
class LibraryStoreReservationTest {
    private val dir: Path = Files.createTempDirectory("educlib-fila")
    private var now = 1_000L * DAY_MS
    private fun store() = LibraryStore(dir.resolve("biblioteca.json")) { now }

    @AfterTest
    fun cleanUp() = dir.toFile().deleteRecursively().let { }

    private fun book(total: Int = 1) = BookEntity(title = "Dom Casmurro", author = "Machado de Assis", genre = "Romance", year = 1899, location = "", photoPath = null, totalQuantity = total, availableQuantity = total)
    private fun reader(name: String, id: String) = BorrowerEntity(name = name, type = "Aluno", identifier = id, classRoom = "7º A")

    @Test
    fun queueFollowsArrivalOrderAndApprovalPassesAhead() {
        val s = store()
        val bookId = s.saveBook(book())
        val ana = s.saveBorrower(reader("Ana", "1"))
        val bruno = s.saveBorrower(reader("Bruno", "2"))
        val carla = s.saveBorrower(reader("Carla", "3"))
        s.lend(bookId, carla)

        val first = s.reserve(bookId, ana)
        now += 1_000
        val second = s.reserve(bookId, bruno)
        assertEquals("Ana já está na fila de “Dom Casmurro”.", assertFailsWith<StoreException> { s.reserve(bookId, ana) }.message)
        assertEquals("Carla já está com “Dom Casmurro”.", assertFailsWith<StoreException> { s.reserve(bookId, carla) }.message)

        // Sem exemplar, ninguém leva.
        assertEquals("Não há exemplar disponível de “Dom Casmurro”.", assertFailsWith<StoreException> { s.promoteReservation(first) }.message)
        s.returnLoan(s.data.value.loans.single().id)

        // O exemplar devolvido é de quem chegou antes.
        assertTrue(assertFailsWith<StoreException> { s.promoteReservation(second) }.message!!.startsWith("Há 1 reserva antes desta na fila."))
        s.setReservationStatus(second, ReservationEntity.STATUS_APPROVED)
        s.promoteReservation(second)

        val d = s.data.value
        assertEquals(listOf(first), d.reservations.map { it.id })
        assertEquals(0, d.books.single().availableQuantity)
        assertEquals(bruno, d.loans.single { it.returnDate == null }.borrowerId)
        // Tudo gravado num backup válido, que reabre igual.
        assertNull(BackupFormat.validate(BackupFormat.fromJson(s.openLocalCopy(Files.readAllBytes(dir.resolve("biblioteca.json"))))!!))
        assertEquals(d, store().data.value)
    }

    @Test
    fun rejectedLeavesTheQueueAndOnlyWaitingChangesStatus() {
        val s = store()
        val bookId = s.saveBook(book())
        val ana = s.saveBorrower(reader("Ana", "1"))
        val bruno = s.saveBorrower(reader("Bruno", "2"))
        val first = s.reserve(bookId, ana)
        now += 1_000
        val second = s.reserve(bookId, bruno)

        s.setReservationStatus(first, ReservationEntity.STATUS_REJECTED)
        assertEquals("A reserva foi rejeitada.", assertFailsWith<StoreException> { s.promoteReservation(first) }.message)
        assertFailsWith<StoreException> { s.setReservationStatus(first, ReservationEntity.STATUS_APPROVED) }
        // A rejeitada não segura a vez de ninguém, e o leitor pode voltar para a fila.
        s.promoteReservation(second)
        s.reserve(bookId, ana).let { assertEquals(2, s.data.value.reservations.size) }
    }

    @Test
    fun blockedReaderKeepsReservationAndCancelUndoes() {
        val s = store()
        val bookId = s.saveBook(book())
        val ana = s.saveBorrower(reader("Ana", "1"))
        val id = s.reserve(bookId, ana)
        s.saveBorrower(s.data.value.borrowers.single().copy(blockedUntil = now + DAY_MS))

        assertEquals("Leitor bloqueado por atraso.", assertFailsWith<StoreException> { s.promoteReservation(id) }.message)
        assertEquals(1, s.data.value.reservations.size)
        assertEquals(1, s.data.value.books.single().availableQuantity)

        val step = s.undoable("Reserva cancelada.") { s.cancelReservation(id) }!!
        assertTrue(s.data.value.reservations.isEmpty())
        assertTrue(s.undo(step))
        assertEquals(listOf(id), s.data.value.reservations.map { it.id })
    }

    @Test
    fun counterCannotTakeReservedCopyAndFirstInLineLeavesQueue() {
        val s = store()
        val bookId = s.saveBook(book())
        val ana = s.saveBorrower(reader("Ana", "1"))
        val bruno = s.saveBorrower(reader("Bruno", "2"))
        val carla = s.saveBorrower(reader("Carla", "3"))
        s.lend(bookId, carla)
        s.reserve(bookId, ana)
        s.returnLoan(s.data.value.loans.single().id)

        // O exemplar devolvido está guardado para a Ana.
        assertEquals(
            "“Dom Casmurro” está reservado para Ana na fila. Empreste pela reserva, em Reservas, ou ponha Bruno na fila.",
            assertFailsWith<StoreException> { s.lend(bookId, bruno) }.message
        )
        // Pelo balcão, a própria Ana leva, e a reserva dela sai da fila.
        s.lend(bookId, ana)
        assertTrue(s.data.value.reservations.isEmpty())
        assertEquals(ana, s.data.value.loans.single { it.returnDate == null }.borrowerId)
    }
}
