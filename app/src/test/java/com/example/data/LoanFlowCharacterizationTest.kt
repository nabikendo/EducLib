package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Testes de caracterização (plano, item A1 — pré-requisito): fixam o comportamento atual de
 * empréstimo, renovação, devolução parcial, reserva e backup antes de qualquer refatoração
 * do LibraryViewModel. Não definem o comportamento desejado; quando um teste falhar após uma
 * mudança, a mudança precisa ser justificada e o teste atualizado de propósito.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LoanFlowCharacterizationTest {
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

    private suspend fun seedBook(id: Int = 1, total: Int = 3): Int {
        repository.insertBook(
            BookEntity(
                id = id, title = "Livro $id", author = "Autoria", genre = "Ficção", year = 2024,
                location = "", photoPath = null, totalQuantity = total, availableQuantity = total,
                posicaoEstanteId = null
            )
        )
        return id
    }

    private suspend fun book(id: Int) = database.bookDao().getBookById(id)!!

    @Test
    fun studentLoanSetsDueDateFromConfiguredDaysAndUpdatesStatistics() = runBlocking {
        val bookId = seedBook()
        val days = repository.getStudentLoanDays()
        val before = System.currentTimeMillis()

        assertTrue(repository.createLoan(bookId, "Ana", "Aluno - 5º A", quantity = 2))

        val loan = database.loanDao().getAllLoansSnapshot().single()
        assertTrue(loan.loanDate >= before)
        assertEquals(loan.loanDate + days * DAY_MS, loan.dueDate)
        assertEquals(2, loan.quantity)
        assertNull(loan.returnDate)

        val after = book(bookId)
        assertEquals(1, after.availableQuantity)
        assertEquals(2, after.totalLoans)
        assertEquals(2, after.useFrequency)
    }

    @Test
    fun createLoanRefusesZeroAndOverAvailableQuantities() = runBlocking {
        val bookId = seedBook(total = 1)

        assertFalse(repository.createLoan(bookId, "Ana", "Aluno", quantity = 0))
        assertFalse(repository.createLoan(bookId, "Ana", "Aluno", quantity = 2))
        assertFalse(repository.createLoan(999, "Ana", "Aluno"))

        assertTrue(database.loanDao().getAllLoansSnapshot().isEmpty())
        assertEquals(1, book(bookId).availableQuantity)
    }

    @Test
    fun renewalAddsOneWeekOnlyToOpenLoans() = runBlocking {
        val bookId = seedBook()
        repository.createLoan(bookId, "Ana", "Aluno")
        val loan = database.loanDao().getAllLoansSnapshot().single()

        // Devolve o motivo da recusa, ou null se renovou. O atraso e a fila estão em RenewalRepositoryTest.
        assertNull(repository.renewLoan(loan.id))
        assertEquals(loan.dueDate + RENEWAL_DAYS * DAY_MS, database.loanDao().getLoanById(loan.id)!!.dueDate)

        assertTrue(repository.returnLoan(loan.id))
        assertNotNull(repository.renewLoan(loan.id))
        assertNotNull(repository.renewLoan(12345))
    }

    @Test
    fun partialReturnKeepsRemainderOpenAndRecordsReturnedCopies() = runBlocking {
        val bookId = seedBook(total = 3)
        repository.createLoan(bookId, "Ana", "Aluno", quantity = 3)
        val open = database.loanDao().getAllLoansSnapshot().single()

        assertTrue(repository.returnLoan(open.id, returnedQuantity = 1))

        val loans = database.loanDao().getAllLoansSnapshot().sortedBy { it.id }
        assertEquals(2, loans.size)
        val remainder = loans.first { it.id == open.id }
        assertEquals(2, remainder.quantity)
        assertNull(remainder.returnDate)
        val record = loans.first { it.id != open.id }
        assertEquals(1, record.quantity)
        assertNotNull(record.returnDate)
        assertEquals(1, book(bookId).availableQuantity)

        assertTrue(repository.returnLoan(open.id))
        assertEquals(3, book(bookId).availableQuantity)
        assertFalse(repository.returnLoan(open.id))
    }

    @Test
    fun lateReturnBlocksExistingBorrowerForOneDayPerOverdueDay() = runBlocking {
        val bookId = seedBook()
        database.borrowerDao().insertBorrower(
            BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1")
        )
        repository.createLoan(bookId, "Ana", "Aluno")
        val loan = database.loanDao().getAllLoansSnapshot().single()
        // Vencimento há 3 dias: a devolução feita agora (relógio do sistema) será 3 dias atrasada.
        val now = System.currentTimeMillis()
        database.loanDao().updateLoan(loan.copy(dueDate = now - 3 * DAY_MS))

        assertTrue(repository.returnLoan(loan.id))
        val blocked = database.borrowerDao().getBorrowerByName("Ana")!!.blockedUntil
        assertNotNull(blocked)
        assertTrue(blocked!! >= now + 3 * DAY_MS)
        assertTrue(blocked < now + 3 * DAY_MS + TOLERANCE_MS)
    }

    @Test
    fun reservationsRequireExistingBookAndCanBeDeleted() = runBlocking {
        val bookId = seedBook()

        assertFalse(repository.createReservation(999, "Ana", "Aluno"))
        assertTrue(repository.createReservation(bookId, "Ana", "Aluno"))

        val reservation = database.reservationDao().getAllReservationsSnapshot().single { it.bookId == bookId }
        assertEquals("Livro 1", reservation.bookTitle)

        repository.deleteReservationById(reservation.id)
        assertTrue(database.reservationDao().getAllReservationsSnapshot().none { it.bookId == bookId })
    }

    @Test
    fun backupRoundTripRestoresBooksLoansAndBorrowers() = runBlocking {
        val bookId = seedBook(total = 2)
        database.borrowerDao().insertBorrower(BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1"))
        repository.createLoan(bookId, "Ana", "Aluno")

        val json = BackupManager.toJson(repository.createBackupSnapshot())
        val payload = BackupManager.fromJson(json)!!
        assertNull(BackupManager.validate(payload))

        val otherDb = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            val other = LibraryRepository(otherDb)
            other.restoreBackup(payload)
            assertEquals(database.bookDao().getAllBooksSnapshot().map { it.title }, otherDb.bookDao().getAllBooksSnapshot().map { it.title })
            assertEquals(1, otherDb.loanDao().getAllLoansSnapshot().size)
            assertEquals(1, otherDb.borrowerDao().getAllBorrowersSnapshot().size)
        } finally {
            otherDb.close()
        }
    }

    private companion object {
        const val TOLERANCE_MS = 60_000L
    }
}
