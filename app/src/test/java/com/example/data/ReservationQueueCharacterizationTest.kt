package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Testes de caracterização da fila de reservas (plano em tasks/reservas-fila-plano.md, fatia 1).
 * Fixam o comportamento atual: fila implícita por requestDate, promoção por createLoan e
 * remoção da reserva. Não definem status novo; isso entra na fatia 2.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReservationQueueCharacterizationTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: LibraryRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = LibraryRepository(database)
    }

    @After
    fun tearDown() = database.close()

    private suspend fun seedBook(id: Int = 1, total: Int = 1) {
        repository.insertBook(
            BookEntity(
                id = id, title = "Livro $id", author = "Autoria", genre = "Ficção", year = 2024,
                location = "", photoPath = null, totalQuantity = total, availableQuantity = total,
                posicaoEstanteId = null
            )
        )
    }

    private suspend fun insertReservation(bookId: Int, name: String, requestDate: Long) {
        database.reservationDao().insertReservation(
            ReservationEntity(
                bookId = bookId, bookTitle = "Livro $bookId", borrowerName = name,
                borrowerClass = "Aluno - 5º A", requestDate = requestDate
            )
        )
    }

    @Test
    fun queueIsOrderedByRequestDateNotByInsertionOrder() = runBlocking {
        seedBook()
        insertReservation(1, "Carla", requestDate = 300L)
        insertReservation(1, "Ana", requestDate = 100L)
        insertReservation(1, "Bruno", requestDate = 200L)

        val names = database.reservationDao().getAllReservationsSnapshot()
            .filter { it.bookId == 1 }
            .map { it.borrowerName }

        assertEquals(listOf("Ana", "Bruno", "Carla"), names)
    }

    @Test
    fun queueOfOneBookDoesNotMixWithAnother() = runBlocking {
        seedBook(id = 1)
        seedBook(id = 2)
        insertReservation(1, "Ana", requestDate = 100L)
        insertReservation(2, "Bruno", requestDate = 50L)

        val forBook1 = database.reservationDao().getReservationsForBook(1)
        val first = forBook1.first()

        assertEquals(listOf("Ana"), first.map { it.borrowerName })
    }

    @Test
    fun createReservationStoresBookTitleAndRefusesUnknownBook() = runBlocking {
        seedBook()

        assertTrue(repository.createReservation(1, "Ana", "Aluno - 5º A"))
        assertFalse(repository.createReservation(999, "Ana", "Aluno - 5º A"))

        val stored = database.reservationDao().getAllReservationsSnapshot()
        assertEquals(1, stored.size)
        assertEquals("Livro 1", stored.single().bookTitle)
    }

    @Test
    fun promotionCreatesLoanAndRemovesOnlyThatReservation() = runBlocking {
        seedBook(total = 1)
        insertReservation(1, "Ana", requestDate = 100L)
        insertReservation(1, "Bruno", requestDate = 200L)
        val first = database.reservationDao().getAllReservationsSnapshot().minBy { it.requestDate }

        assertTrue(repository.createLoan(first.bookId, first.borrowerName, first.borrowerClass))
        repository.deleteReservationById(first.id)

        val remaining = database.reservationDao().getAllReservationsSnapshot()
        assertEquals(listOf("Bruno"), remaining.map { it.borrowerName })
        assertEquals(1, database.loanDao().getAllLoansSnapshot().size)
        assertEquals(0, database.bookDao().getBookById(1)!!.availableQuantity)
    }

    @Test
    fun promotionRefusedWhenNoCopyLeavesReservationInQueue() = runBlocking {
        seedBook(total = 1)
        repository.createLoan(1, "Carla", "Aluno - 5º B") // exemplar único já emprestado
        insertReservation(1, "Ana", requestDate = 100L)
        val reservation = database.reservationDao().getAllReservationsSnapshot().single()

        assertFalse(repository.createLoan(reservation.bookId, reservation.borrowerName, reservation.borrowerClass))

        // Sem sucesso, o chamador não apaga a reserva: ela continua na fila.
        assertEquals(1, database.reservationDao().getAllReservationsSnapshot().size)
    }
}
