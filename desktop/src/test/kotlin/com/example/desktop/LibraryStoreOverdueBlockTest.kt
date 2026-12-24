package com.example.desktop

import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.DAY_MS
import com.example.data.DEFAULT_OVERDUE_BLOCK_DAYS
import com.example.data.OVERDUE_BLOCK_OFF
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Bloqueio por atraso no computador: o limite de Ajustes vale no balcão e na fila de reservas. */
class LibraryStoreOverdueBlockTest {
    private val dir: Path = Files.createTempDirectory("educlib-bloqueio")
    private var now = 1_000L * DAY_MS
    private fun store() = LibraryStore(dir.resolve("biblioteca.json")) { now }

    @AfterTest
    fun cleanUp() = dir.toFile().deleteRecursively().let { }

    private fun book(title: String) = BookEntity(title = title, author = "Autoria", genre = "", year = 2000, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1)
    private fun reader(name: String, id: String) = BorrowerEntity(name = name, type = "Aluno", identifier = id, classRoom = "7º A")

    @Test
    fun limitSurvivesRestartAndDecidesWhenTheLateReaderStops() {
        val s = store()
        assertEquals(DEFAULT_OVERDUE_BLOCK_DAYS, s.overdueBlockDays)
        val first = s.saveBook(book("Dom Casmurro"))
        val second = s.saveBook(book("Iracema"))
        val ana = s.saveBorrower(reader("Ana", "1"))
        s.lend(first, ana)
        now += 7 * DAY_MS + 2 * DAY_MS // dois dias de atraso

        s.setOverdueBlockDays(3)
        val again = store()
        assertEquals(3, again.overdueBlockDays)
        again.lend(second, ana) // dentro do limite: ainda leva
        again.returnLoan(again.data.value.loans.first { it.bookTitle == "Iracema" }.id)

        now += 2 * DAY_MS // quatro dias de atraso
        val refusal = assertFailsWith<StoreException> { again.lend(second, ana) }.message!!
        assertTrue(refusal.contains("“Dom Casmurro” está atrasado há 4 dias"), refusal)

        again.setOverdueBlockDays(OVERDUE_BLOCK_OFF)
        assertEquals(OVERDUE_BLOCK_OFF, store().overdueBlockDays)
        again.lend(second, ana)
    }

    @Test
    fun reservationOfABlockedReaderDoesNotBecomeALoan() {
        val s = store()
        val late = s.saveBook(book("Dom Casmurro"))
        val wanted = s.saveBook(book("Iracema"))
        val ana = s.saveBorrower(reader("Ana", "1"))
        val bia = s.saveBorrower(reader("Bia", "2"))
        s.lend(wanted, bia)
        val reservation = s.reserve(wanted, ana)
        s.lend(late, ana)
        now += 10 * DAY_MS
        s.returnLoan(s.data.value.loans.first { it.bookTitle == "Iracema" }.id)

        val refusal = assertFailsWith<StoreException> { s.promoteReservation(reservation) }.message!!
        assertTrue(refusal.startsWith("Ana está bloqueado(a) por atraso"), refusal)
        assertEquals(1, s.data.value.reservations.size)
        assertEquals(1, s.data.value.books.first { it.id == wanted }.availableQuantity)

        // Também não entra em fila nova enquanto estiver bloqueada.
        val other = s.saveBook(book("O Cortiço"))
        assertFailsWith<StoreException> { s.reserve(other, ana) }

        // Devolveu o atrasado: a reserva vira empréstimo.
        s.returnLoan(s.data.value.loans.first { it.bookTitle == "Dom Casmurro" && it.returnDate == null }.id)
        s.clearBlock(ana) // a devolução atrasada gera o bloqueio de penalidade, que é outro ajuste
        s.promoteReservation(reservation)
        assertTrue(s.data.value.reservations.isEmpty())
    }
}
