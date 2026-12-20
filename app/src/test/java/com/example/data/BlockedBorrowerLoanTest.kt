package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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

/** Leitor com bloqueio ativo por atraso não pode pegar livro, como no desktop (loanRefusal). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BlockedBorrowerLoanTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: LibraryRepository
    private val day = 24L * 60 * 60 * 1000

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        repository = LibraryRepository(database)
    }

    @After
    fun tearDown() = database.close()

    private suspend fun seed(blockedUntil: Long?) {
        repository.insertBook(
            BookEntity(
                id = 1, title = "Livro", author = "Autoria", genre = "Ficção", year = 2024,
                location = "", photoPath = null, totalQuantity = 2, availableQuantity = 2, posicaoEstanteId = null
            )
        )
        repository.insertBorrower(
            BorrowerEntity(name = "Ana", type = "Aluno", identifier = "1", blockedUntil = blockedUntil)
        )
    }

    @Test
    fun activeBlockRefusesLoanAndLeavesStockUntouched() = runBlocking {
        seed(blockedUntil = System.currentTimeMillis() + 2 * day)

        assertFalse(repository.createLoan(1, "Ana", "Aluno - 5º A"))

        assertTrue(database.loanDao().getAllLoansSnapshot().isEmpty())
        assertEquals(2, database.bookDao().getBookById(1)!!.availableQuantity)
    }

    @Test
    fun activeBlockReportsItsEndSoTheUiCanExplainTheRefusal() = runBlocking {
        val until = 5_000_000L
        repository = LibraryRepository(database, clock = { 1_000L })
        seed(blockedUntil = until)

        val outcome = repository.createLoanOutcome(1, "Ana", "Aluno - 5º A")

        assertEquals(LoanOutcome.BlockedByPenalty(until), outcome)
    }

    @Test
    fun blockIsJudgedByInjectedClockNotWallClock() = runBlocking {
        repository = LibraryRepository(database, clock = { 10_000L })
        seed(blockedUntil = 9_000L) // já expirado segundo o relógio injetado

        assertEquals(LoanOutcome.Created, repository.createLoanOutcome(1, "Ana", "Aluno - 5º A"))
    }

    @Test
    fun expiredBlockAllowsLoan() = runBlocking {
        seed(blockedUntil = System.currentTimeMillis() - day)

        assertTrue(repository.createLoan(1, "Ana", "Aluno - 5º A"))
        assertEquals(1, database.loanDao().getAllLoansSnapshot().size)
    }

    @Test
    fun borrowerWithoutBlockCanBorrow() = runBlocking {
        seed(blockedUntil = null)

        assertTrue(repository.createLoan(1, "Ana", "Aluno - 5º A"))
    }
}
