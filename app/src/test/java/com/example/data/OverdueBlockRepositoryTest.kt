package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.desk.DeskItem
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Bloqueio por atraso no celular: o limite fica em Ajustes e vale no balcão e na fila de reservas. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OverdueBlockRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: LibraryRepository
    private var now = 1_000L * DAY_MS

    @Before fun setUp() = runBlocking {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build()
        repository = LibraryRepository(database, clock = { now })
        for ((id, title) in listOf(1 to "Dom Casmurro", 2 to "Iracema", 3 to "O Cortiço"))
            repository.insertBook(BookEntity(id = id, title = title, author = "A", genre = "", year = 2000, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1))
        repository.insertBorrower(BorrowerEntity(id = 7, name = "Ana", type = "Aluno", identifier = "1", classRoom = "7º A"))
        repository.insertBorrower(BorrowerEntity(id = 8, name = "Bia", type = "Aluno", identifier = "2", classRoom = "7º A"))
        Unit
    }
    @After fun tearDown() = database.close()

    @Test fun defaultBlocksAtOnceAndTheSettingIsKept() = runBlocking {
        assertEquals(DEFAULT_OVERDUE_BLOCK_DAYS, repository.getOverdueBlockDays())
        assertNull(repository.lendAll(listOf(DeskItem(1)), 7))
        now += 9 * DAY_MS // dois dias de atraso
        assertTrue(repository.lendAll(listOf(DeskItem(2)), 7)!!.contains("“Dom Casmurro” está atrasado há 2 dias"))

        repository.setOverdueBlockDays(5)
        assertEquals(5, repository.getOverdueBlockDays())
        assertNull("dentro do limite ainda leva", repository.lendAll(listOf(DeskItem(2)), 7))

        now += 4 * DAY_MS // seis dias de atraso
        assertTrue(repository.lendAll(listOf(DeskItem(3)), 7)!!.contains("(o limite em Ajustes é de 5 dias)"))

        repository.setOverdueBlockDays(OVERDUE_BLOCK_OFF)
        assertEquals(OVERDUE_BLOCK_OFF, repository.getOverdueBlockDays())
        assertNull(repository.lendAll(listOf(DeskItem(3)), 7))

        repository.setOverdueBlockDays(999) // valor fora da faixa volta ao padrão
        assertEquals(DEFAULT_OVERDUE_BLOCK_DAYS, repository.getOverdueBlockDays())
    }

    @Test fun singleLoanApiRefusesWithTheReason() = runBlocking {
        assertNull(repository.lendAll(listOf(DeskItem(1)), 7))
        now += 8 * DAY_MS
        val outcome = repository.createLoanOutcome(2, "Ana", "Aluno - 7º A", borrowerId = 7)
        assertTrue(outcome is LoanOutcome.BlockedByOverdue)
        assertEquals(1, database.bookDao().getBookById(2)!!.availableQuantity)
    }

    @Test fun reservationOfABlockedReaderDoesNotBecomeALoan() = runBlocking {
        assertNull(repository.lendAll(listOf(DeskItem(2)), 8)) // Bia está com Iracema
        assertNull(repository.reserve(2, 7)) // Ana entra na fila
        assertNull(repository.lendAll(listOf(DeskItem(1)), 7)) // e leva Dom Casmurro
        now += 10 * DAY_MS
        assertTrue(repository.returnLoan(database.loanDao().getActiveLoansSnapshot().first { it.bookId == 2 }.id))

        val reservation = database.reservationDao().getAllReservationsSnapshot().single()
        val refusal = repository.promoteReservation(reservation.id)
        assertNotNull(refusal)
        assertTrue(refusal!!, refusal.startsWith("Ana está bloqueado(a) por atraso"))
        assertEquals(1, database.reservationDao().getAllReservationsSnapshot().size)
        assertEquals(1, database.bookDao().getBookById(2)!!.availableQuantity)
        assertNotNull("bloqueada não entra em fila nova", repository.reserve(3, 7))

        repository.setOverdueBlockDays(OVERDUE_BLOCK_OFF)
        assertNull(repository.promoteReservation(reservation.id))
        assertTrue(database.reservationDao().getAllReservationsSnapshot().isEmpty())
    }
}
