package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.desk.DeskItem
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Renovar no celular: só o livro em dia e que ninguém está esperando. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RenewalRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: LibraryRepository
    private var now = 1_000L * DAY_MS

    @Before fun setUp() = runBlocking {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build()
        repository = LibraryRepository(database, clock = { now })
        listOf("Ana", "Bruno", "Carla").forEachIndexed { i, name ->
            repository.insertBorrower(BorrowerEntity(id = i + 1, name = name, type = "Aluno", identifier = "${i + 1}", classRoom = "7º A"))
        }
    }
    @After fun tearDown() = database.close()

    private suspend fun seedBook(total: Int = 1) = repository.insertBook(
        BookEntity(id = 1, title = "Dom Casmurro", author = "Machado", genre = "", year = 1899, location = "", photoPath = null, totalQuantity = total, availableQuantity = total)
    )
    private suspend fun loanOf(borrowerId: Int) = database.loanDao().getAllLoansSnapshot().single { it.borrowerId == borrowerId }

    @Test fun lateLoanIsNotRenewedAndTheReturnStillBlocksTheReader() = runBlocking {
        seedBook()
        assertNull(repository.lendAll(listOf(DeskItem(1)), 1))
        val loan = loanOf(1)

        now = loan.dueDate // o dia do prazo ainda é do leitor
        assertNull(repository.renewLoan(loan.id))
        val renewed = loanOf(1)
        assertEquals(loan.dueDate + RENEWAL_DAYS * DAY_MS, renewed.dueDate)

        now = renewed.dueDate + 3 * DAY_MS
        assertEquals("Não dá para renovar um livro atrasado. Registre a devolução.", repository.renewLoan(loan.id))
        assertEquals(renewed, loanOf(1))

        // Antes, renovar aqui apagava os três dias de atraso, e a devolução não bloqueava ninguém.
        assertTrue(repository.returnLoan(loan.id))
        assertEquals(now + 3 * DAY_MS, database.borrowerDao().getAllBorrowersSnapshot().single { it.id == 1 }.blockedUntil)
    }

    @Test fun bookSomeoneWaitsForIsNotRenewedUntilThereIsACopyForThem() = runBlocking {
        seedBook(total = 2)
        assertNull(repository.lendAll(listOf(DeskItem(1)), 1))
        assertNull(repository.lendAll(listOf(DeskItem(1)), 2))
        assertNull(repository.reserve(1, 3))
        val loan = loanOf(1)

        assertEquals("Não dá para renovar: Carla está na fila deste livro. Veja em Reservas.", repository.renewLoan(loan.id))
        assertEquals(loan, loanOf(1))

        // O exemplar que o Bruno devolveu fica para a Carla, e a Ana já pode renovar.
        assertTrue(repository.returnLoan(loanOf(2).id))
        assertNull(repository.renewLoan(loan.id))
        assertEquals(loan.dueDate + RENEWAL_DAYS * DAY_MS, loanOf(1).dueDate)
    }

    @Test fun cancellingTheReservationAllowsTheRenewal() = runBlocking {
        seedBook()
        assertNull(repository.lendAll(listOf(DeskItem(1)), 1))
        assertNull(repository.reserve(1, 2))
        val loan = loanOf(1)
        assertEquals("Não dá para renovar: Bruno está na fila deste livro. Veja em Reservas.", repository.renewLoan(loan.id))

        repository.deleteReservationById(database.reservationDao().getAllReservationsSnapshot().single().id)
        assertNull(repository.renewLoan(loan.id))
        assertEquals(loan.dueDate + RENEWAL_DAYS * DAY_MS, loanOf(1).dueDate)
    }
}
