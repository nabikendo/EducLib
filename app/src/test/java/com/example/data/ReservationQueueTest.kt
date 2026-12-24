package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Fila de reservas com aprovação: reservar, respeitar a ordem e promover a empréstimo numa transação. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReservationQueueTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: LibraryRepository
    private var now = 1_000_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        repository = LibraryRepository(database) { now }
    }

    @After
    fun tearDown() = database.close()

    private suspend fun seed(total: Int = 1) {
        repository.insertBook(
            BookEntity(
                id = 1, title = "Dom Casmurro", author = "Machado", genre = "Romance", year = 1899,
                location = "", photoPath = null, totalQuantity = total, availableQuantity = total, posicaoEstanteId = null
            )
        )
        listOf("Ana", "Bruno", "Carla").forEachIndexed { i, name ->
            repository.insertBorrower(BorrowerEntity(id = i + 1, name = name, type = "Aluno", identifier = "${i + 1}", classRoom = "5º A"))
        }
    }

    private suspend fun reservations() = database.reservationDao().getAllReservationsSnapshot()

    @Test
    fun readerEntersQueueOnceAndNotWhileHoldingTheBook() = runBlocking {
        seed()
        assertNull(repository.lendAll(listOf(com.example.desk.DeskItem(1)), 3))

        assertNull(repository.reserve(1, 1))
        assertEquals("Ana já está na fila de “Dom Casmurro”.", repository.reserve(1, 1))
        assertEquals("Carla já está com “Dom Casmurro”.", repository.reserve(1, 3))
        assertEquals(1, reservations().single().borrowerId)
        assertEquals(ReservationEntity.STATUS_WAITING, reservations().single().status)
    }

    @Test
    fun promotionFollowsTheQueueAndIsAtomic() = runBlocking {
        seed(total = 1)
        assertNull(repository.lendAll(listOf(com.example.desk.DeskItem(1)), 3))
        repository.reserve(1, 1); now += 10
        repository.reserve(1, 2)
        val (ana, bruno) = reservations().sortedBy { it.requestDate }
        val loan = database.loanDao().getActiveLoansSnapshot().single()
        repository.returnLoan(loan.id)

        // Bruno chegou depois: o exemplar é da Ana.
        assertEquals(
            "Há 1 reserva antes desta na fila. Empreste primeiro para quem está na frente, ou aprove esta reserva para passá-la à frente.",
            repository.promoteReservation(bruno.id)
        )
        assertEquals(2, reservations().size)
        assertEquals(1, database.bookDao().getBookById(1)!!.availableQuantity)

        // Aprovar o Bruno passa a reserva dele à frente.
        assertEquals(true, repository.setReservationStatus(bruno.id, ReservationEntity.STATUS_APPROVED))
        assertNull(repository.promoteReservation(bruno.id))
        assertEquals(listOf(ana.id), reservations().map { it.id })
        assertEquals(0, database.bookDao().getBookById(1)!!.availableQuantity)
        assertEquals(2, database.loanDao().getActiveLoansSnapshot().single().borrowerId)
    }

    @Test
    fun rejectedReservationCannotBePromotedAndLeavesTheQueue() = runBlocking {
        seed(total = 1)
        repository.reserve(1, 1); now += 10
        repository.reserve(1, 2)
        val (ana, bruno) = reservations().sortedBy { it.requestDate }

        assertEquals(true, repository.setReservationStatus(ana.id, ReservationEntity.STATUS_REJECTED))
        assertEquals("A reserva foi rejeitada.", repository.promoteReservation(ana.id))
        assertNull(repository.promoteReservation(bruno.id))
        assertEquals(listOf(ana.id), reservations().map { it.id })
    }

    @Test
    fun blockedReaderKeepsReservationWhenPromotionIsRefused() = runBlocking {
        seed(total = 1)
        repository.reserve(1, 1)
        val ana = database.borrowerDao().getAllBorrowersSnapshot().first { it.id == 1 }
        repository.insertBorrower(ana.copy(blockedUntil = now + 1_000))

        assertEquals("Leitor bloqueado por atraso.", repository.promoteReservation(reservations().single().id))
        assertEquals(1, reservations().size)
        assertEquals(0, database.loanDao().getActiveLoansSnapshot().size)
        assertEquals(1, database.bookDao().getBookById(1)!!.availableQuantity)
    }

    @Test
    fun counterKeepsReservedCopyAndFirstInLineLeavesQueue() = runBlocking {
        seed(total = 1)
        repository.reserve(1, 1)

        assertEquals(
            "“Dom Casmurro” está reservado para Ana na fila. Empreste pela reserva, em Reservas, ou ponha Bruno na fila.",
            repository.lendAll(listOf(com.example.desk.DeskItem(1)), 2)
        )
        assertEquals(1, database.bookDao().getBookById(1)!!.availableQuantity)

        assertNull(repository.lendAll(listOf(com.example.desk.DeskItem(1)), 1))
        assertEquals(0, reservations().size)
    }
}
