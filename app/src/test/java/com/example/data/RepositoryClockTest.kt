package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regressão do item A3: empréstimo e devolução usam o relógio injetado,
 * não System.currentTimeMillis().
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RepositoryClockTest {
    private lateinit var database: AppDatabase
    private var now = FIXED_NOW

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = database.close()

    private suspend fun seedBook() {
        database.bookDao().insertBook(
            BookEntity(
                id = 1, title = "Livro", author = "Autoria", genre = "Ficção", year = 2024,
                location = "", photoPath = null, totalQuantity = 2, availableQuantity = 2,
                posicaoEstanteId = null
            )
        )
    }

    @Test
    fun loanAndReturnUseInjectedClockByDefault() = runBlocking {
        val repository = LibraryRepository(database) { now }
        seedBook()

        assertTrue(repository.createLoan(bookId = 1, borrowerName = "Ana", borrowerClass = "5A"))
        val loan = database.loanDao().getAllLoansSnapshot().single()
        assertEquals(FIXED_NOW, loan.loanDate)

        now = FIXED_NOW + DAY_MS
        assertTrue(repository.returnLoan(loan.id))
        val returned = database.loanDao().getLoanById(loan.id)
        assertNotNull(returned)
        assertEquals(FIXED_NOW + DAY_MS, returned!!.returnDate)
    }

    private companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
        const val FIXED_NOW = 1_800_000_000_000L
    }
}
