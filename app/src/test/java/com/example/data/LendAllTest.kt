package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.desk.DeskItem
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

/** Vários livros de uma vez no banco de verdade: ou entram todos, ou nenhum. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LendAllTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: LibraryRepository
    private var now = 1_000L * DAY_MS

    @Before fun setUp() = runBlocking {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build()
        repository = LibraryRepository(database, clock = { now })
        for ((id, copies) in listOf(1 to 2, 2 to 1, 3 to 0)) repository.insertBook(BookEntity(id = id, title = "Livro $id", author = "A", genre = "", year = 2000, location = "", photoPath = null, totalQuantity = 2, availableQuantity = copies))
        repository.insertBorrower(BorrowerEntity(id = 7, name = "Ana", type = "Aluno", identifier = "1", classRoom = "7º A"))
        Unit
    }
    @After fun tearDown() = database.close()

    private suspend fun stock() = (1..3).map { database.bookDao().getBookById(it)!!.availableQuantity }

    @Test fun refusalLeavesNothingBehind() = runBlocking {
        assertNotNull(repository.lendAll(listOf(DeskItem(1), DeskItem(2), DeskItem(3)), 7))
        assertTrue(database.loanDao().getAllLoansSnapshot().isEmpty())
        assertEquals(listOf(2, 1, 0), stock())
    }

    @Test fun lendsAndReturnsTogether_andLateReturnBlocks() = runBlocking {
        assertNull(repository.lendAll(listOf(DeskItem(1), DeskItem(2)), 7))
        val loans = database.loanDao().getActiveLoansSnapshot()
        assertEquals(listOf(1, 0, 0), stock())
        assertTrue(loans.all { it.dueDate == now + 7 * DAY_MS && it.borrowerClass == "Aluno - 7º A" })
        now += 9 * DAY_MS
        assertNotNull("com atraso não leva mais", repository.lendAll(listOf(DeskItem(1)), 7))
        assertFalse(repository.returnAll(loans.map { it.id } + 999))
        assertEquals(2, database.loanDao().getActiveLoansSnapshot().size)
        assertTrue(repository.returnAll(loans.map { it.id }))
        assertEquals(listOf(2, 1, 0), stock())
        assertTrue(database.borrowerDao().getAllBorrowersSnapshot().single().blockedUntil!! > now)
        assertFalse(repository.returnAll(loans.map { it.id }))
    }
}
