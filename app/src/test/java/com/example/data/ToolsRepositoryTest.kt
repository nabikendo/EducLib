package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.desk.DeskItem
import com.example.tools.ClassMove
import com.example.tools.UndoStep
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Desfazer, limite e virada de ano no banco de verdade. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ToolsRepositoryTest {
    private var now = 1_000L * DAY_MS
    private val database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build()
    private val repository = LibraryRepository(database, clock = { now })
    @After fun close() = database.close()

    private suspend fun seed() {
        for (i in 1..2) repository.insertBook(BookEntity(id = i, title = "L$i", author = "A", genre = "", year = 2000, location = "", photoPath = null, totalQuantity = 3, availableQuantity = 3))
        repository.insertBorrower(BorrowerEntity(1, "Ana", "Aluno", "1", classRoom = "8º A"))
        repository.insertBorrower(BorrowerEntity(2, "Bia", "Aluno", "2", classRoom = "9º A"))
    }
    private suspend fun step(action: suspend () -> Unit): UndoStep { val b = repository.createBackupSnapshot(); action(); return UndoStep("", b, repository.createBackupSnapshot()) }

    @Test fun undoBringsBackLateReturn_deletedBookWithItsQueue_andReader() = runBlocking {
        seed()
        repository.lendAll(listOf(DeskItem(1)), 1); repository.createReservation(2, "Bia", "Aluno - 9º A", 2)
        now += 15 * DAY_MS
        val start = repository.createBackupSnapshot()
        val returned = step { repository.returnLoan(start.loans.single().id) }
        assertNotNull(database.borrowerDao().getAllBorrowersSnapshot().first { it.id == 1 }.blockedUntil)
        assertTrue(repository.undo(returned)); assertEquals(start, repository.createBackupSnapshot())
        val deleted = step { assertNull(repository.deleteBook(database.bookDao().getBookById(2)!!)) }
        assertTrue(repository.undo(deleted)); assertEquals(start, repository.createBackupSnapshot())
        val reader = step { repository.deleteBorrower(start.borrowers.first { it.id == 2 }) }
        repository.setStudentLimit(1)
        repository.insertBook(database.bookDao().getBookById(1)!!.copy(title = "Mudou"))
        assertFalse(repository.undo(reader))
        assertEquals(1, database.borrowerDao().getAllBorrowersSnapshot().size)
    }

    /** O resumo achado na internet não conta como edição, e a ficha que ficou aberta com a cópia antiga não o apaga. */
    @Test fun aFoundSummaryIsNotAnEdit_andAnOldCopyDoesNotEraseIt() = runBlocking {
        seed()
        val old = repository.createBackupSnapshot().books.first { it.id == 1 }
        suspend fun now() = database.bookDao().getBookById(1)!!
        now += 5_000; repository.fillSummary(old, "Uma história.")
        assertEquals(old.copy(summary = "Uma história.", summarySource = "Google Livros"), now())
        repository.updateBook(old.copy(genre = "Romance"))
        assertEquals(Triple("Romance", "Uma história.", "Google Livros"), now().let { Triple(it.genre, it.summary, it.summarySource) })
        // Outro título é outro livro: o resumo que veio da internet não serve mais, e o que ainda chegar para o antigo também não.
        repository.updateBook(now().copy(title = "Outro")); assertNull(now().summary)
        repository.fillSummary(old, "Atrasado."); assertNull(now().summary)
        repository.fillSummary(now().copy(id = 99), "Sem livro."); assertEquals(2, repository.createBackupSnapshot().books.size)

        val before = now().updatedAt; now += 5_000
        repository.writeSummary(1, "  Escrito aqui. ")
        assertEquals(Triple("Escrito aqui.", null, true), now().let { Triple(it.summary, it.summarySource, it.updatedAt > before) })
        repository.fillSummary(now(), "Da internet."); repository.updateBook(now().copy(title = "Terceiro"))
        assertEquals("o que a pessoa escreveu fica", "Escrito aqui.", now().summary)
    }

    @Test fun limitAndNewYear() = runBlocking {
        seed(); repository.setStudentLimit(1)
        assertNull(repository.lendAll(listOf(DeskItem(1)), 1))
        assertNotNull(repository.lendAll(listOf(DeskItem(2)), 1))
        val year = repository.turnYear(listOf(ClassMove("8º A", 1, "9º A"), ClassMove("9º A", 1, null)))
        assertEquals(listOf("Bia"), year.left.map { it.name })
        assertEquals(listOf("Ana" to "9º A"), database.borrowerDao().getAllBorrowersSnapshot().map { it.name to it.classRoom })
    }
}
